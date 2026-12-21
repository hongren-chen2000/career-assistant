package com.hongren.careerassistant.fact;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.hongren.careerassistant.ai.AiServiceClient;
import com.hongren.careerassistant.ai.AiServiceClientException;
import com.hongren.careerassistant.ai.dto.EvidenceSpanResponse;
import com.hongren.careerassistant.ai.dto.ExtractFactsResponse;
import com.hongren.careerassistant.document.CandidateDocument;
import com.hongren.careerassistant.document.DocumentService;

@Service
public class CandidateFactService {

    private final DocumentService documentService;
    private final AiServiceClient aiServiceClient;

    private final Map<UUID, List<CandidateFact>> factsByDocument
            = new ConcurrentHashMap<>();

    public CandidateFactService(
            DocumentService documentService,
            AiServiceClient aiServiceClient) {
        this.documentService = documentService;
        this.aiServiceClient = aiServiceClient;
    }

    public List<CandidateFact> extractFacts(UUID documentId) {
        CandidateDocument document
                = documentService.getDocumentById(documentId);

        requireNoReviewedFacts(factsByDocument.get(documentId));

        ExtractFactsResponse response
                = aiServiceClient.extractFacts(document.content());

        List<CandidateFact> facts = response.facts().stream()
                .map(aiFact -> {
                    validateEvidence(document.content(), aiFact.evidence());

                    return new CandidateFact(
                            UUID.randomUUID(),
                            document.id(),
                            FactType.valueOf(
                                    aiFact.factType().toUpperCase(Locale.ROOT)),
                            aiFact.value(),
                            new EvidenceSpan(
                                    aiFact.evidence().sourceText(),
                                    aiFact.evidence().start(),
                                    aiFact.evidence().end()),
                            aiFact.confidence(),
                            ReviewStatus.PENDING_REVIEW,
                            Instant.now());
                })
                .toList();

        // 所有事实都转换、校验成功后，才更新存储。
        return factsByDocument.compute(documentId, (key, currentFacts) -> {
            requireNoReviewedFacts(currentFacts);
            return facts;
        });
    }

    private void requireNoReviewedFacts(List<CandidateFact> facts) {
        if (facts != null && facts.stream()
                .anyMatch(fact -> fact.status() != ReviewStatus.PENDING_REVIEW)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Cannot extract facts again after a fact has been reviewed");
        }
    }

    public List<CandidateFact> getFactsByDocumentId(UUID documentId) {
        documentService.getDocumentById(documentId);

        return factsByDocument.getOrDefault(documentId, List.of());
    }

    private void validateEvidence(
            String originalText,
            EvidenceSpanResponse evidence) {

        if (evidence == null || evidence.sourceText() == null) {
            throw new AiServiceClientException(
                    "AI service returned invalid evidence");
        }

        int start = evidence.start();
        int end = evidence.end();

        // Python 字符串索引按 Unicode 码点计算，Java String 索引按 UTF-16 计算。
        int textLength = originalText.codePointCount(
                0, originalText.length());

        if (start < 0 || end <= start || end > textLength) {
            throw new AiServiceClientException(
                    "AI service returned invalid evidence");
        }

        int javaStart = originalText.offsetByCodePoints(0, start);
        int javaEnd = originalText.offsetByCodePoints(0, end);

        String sourceSlice = originalText.substring(javaStart, javaEnd);

        if (!sourceSlice.equals(evidence.sourceText())) {
            throw new AiServiceClientException(
                    "AI service returned invalid evidence");
        }
    }

    public CandidateFact confirmFact(UUID factId) {
        return updateReviewStatus(
                factId, ReviewStatus.CONFIRMED, null);
    }

    public CandidateFact rejectFact(UUID factId) {
        return updateReviewStatus(
                factId, ReviewStatus.REJECTED, null);
    }

    public CandidateFact correctFact(UUID factId, String correctedValue) {

        if (correctedValue == null || correctedValue.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Corrected value must not be blank");
        }

        return updateReviewStatus(
                factId,
                ReviewStatus.CONFIRMED,
                correctedValue.strip());
    }

    private CandidateFact updateReviewStatus(
            UUID factId,
            ReviewStatus targetStatus,
            String correctedValue) {

        UUID documentId = factsByDocument.entrySet().stream()
                .filter(entry -> entry.getValue().stream()
                        .anyMatch(fact -> fact.id().equals(factId)))
                .map(Map.Entry::getKey)
                .findFirst()
                .orElseThrow(() -> factNotFound(factId));

        List<CandidateFact> updatedFacts = factsByDocument.computeIfPresent(
                documentId, (key, currentFacts) -> {

                    for (int i = 0; i < currentFacts.size(); i++) {
                        CandidateFact current = currentFacts.get(i);

                        if (!current.id().equals(factId)) {
                            continue;
                        }

                        String newValue = correctedValue == null
                                ? current.value()
                                : correctedValue;

                        // 相同状态和内容的重复操作直接返回。
                        if (current.status() == targetStatus
                        && current.value().equals(newValue)) {
                            return currentFacts;
                        }

                        if (current.status() != ReviewStatus.PENDING_REVIEW) {
                            throw new ResponseStatusException(
                                    HttpStatus.CONFLICT,
                                    "Fact has already been reviewed");
                        }

                        CandidateFact reviewed = new CandidateFact(
                                current.id(),
                                current.documentId(),
                                current.factType(),
                                newValue,
                                current.evidence(),
                                current.confidence(),
                                targetStatus,
                                current.createdAt());

                        List<CandidateFact> replacement
                        = new ArrayList<>(currentFacts);

                        replacement.set(i, reviewed);
                        return List.copyOf(replacement);
                    }

                    throw factNotFound(factId);
                });

        if (updatedFacts == null) {
            throw factNotFound(factId);
        }

        return updatedFacts.stream()
                .filter(fact -> fact.id().equals(factId))
                .findFirst()
                .orElseThrow(() -> factNotFound(factId));
    }

    private ResponseStatusException factNotFound(UUID factId) {
        return new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Fact not found: " + factId);
    }
}
