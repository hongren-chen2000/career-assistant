package com.hongren.careerassistant.fact;

import java.util.UUID;

import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.hongren.careerassistant.fact.dto.FactResponse;
import com.hongren.careerassistant.fact.dto.ReviewFactRequest;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/facts")
public class FactReviewController {

    private final CandidateFactService factService;

    public FactReviewController(CandidateFactService factService) {
        this.factService = factService;
    }

    @PatchMapping("/{id}/review")
    public FactResponse reviewFact(
            @PathVariable("id") UUID factId,
            @Valid @RequestBody ReviewFactRequest request) {

        CandidateFact reviewed = switch (request.action()) {
            case CONFIRM ->
                factService.confirmFact(factId);
            case REJECT ->
                factService.rejectFact(factId);
            case CORRECT ->
                factService.correctFact(
                factId, request.correctedValue());
        };

        return FactResponse.from(reviewed);
    }
}
