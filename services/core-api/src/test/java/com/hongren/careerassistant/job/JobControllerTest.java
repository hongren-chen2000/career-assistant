package com.hongren.careerassistant.job;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class JobControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void createsJobWithOriginalDescriptionAndSource() throws Exception {
        String description = "  Required: Java and Spring Boot\nPreferred: SQL\n";
        String sourceUrl = "https://example.com/jobs/backend-123";

        String responseBody = mockMvc.perform(post("/api/jobs")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                        "company", "Example Company",
                        "title", "Backend Developer",
                        "description", description,
                        "sourceUrl", sourceUrl))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.company").value("Example Company"))
                .andExpect(jsonPath("$.title").value("Backend Developer"))
                .andExpect(jsonPath("$.description").value(description))
                .andExpect(jsonPath("$.sourceUrl").value(sourceUrl))
                .andReturn().getResponse().getContentAsString();

        JsonNode createdJob = objectMapper.readTree(responseBody);
        assertThat(UUID.fromString(createdJob.get("id").asText())).isNotNull();
        assertThat(Instant.parse(createdJob.get("createdAt").asText())).isNotNull();
    }

    @Test
    void returnsPreviouslyCreatedJob() throws Exception {
        String request = """
                {
                  "company": "Example Company",
                  "title": "Backend Developer",
                  "description": "Work with Java and PostgreSQL",
                  "sourceUrl": "https://example.com/jobs/backend-123"
                }
                """;

        String createdBody = mockMvc.perform(post("/api/jobs")
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        JsonNode createdJob = objectMapper.readTree(createdBody);
        String jobId = createdJob.get("id").asText();

        String fetchedBody = mockMvc.perform(get("/api/jobs/{id}", jobId))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(objectMapper.readTree(fetchedBody)).isEqualTo(createdJob);
    }

    @Test
    void returnsNotFoundForMissingJob() throws Exception {
        mockMvc.perform(get("/api/jobs/{id}", UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(status().reason("Job not found"));
    }

    @Test
    void rejectsInvalidJobId() throws Exception {
        mockMvc.perform(get("/api/jobs/{id}", "invalid-uuid"))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {"company", "title", "description"})
    void rejectsMissingRequiredField(String field) throws Exception {
        ObjectNode request = validJobRequest();
        request.remove(field);

        mockMvc.perform(post("/api/jobs")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {"company", "title", "description"})
    void rejectsBlankRequiredField(String field) throws Exception {
        ObjectNode request = validJobRequest();
        request.put(field, "   ");

        mockMvc.perform(post("/api/jobs")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createsJobWithoutSourceUrl() throws Exception {
        String body = mockMvc.perform(post("/api/jobs")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(validJobRequest())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        JsonNode created = objectMapper.readTree(body);
        assertThat(created.get("sourceUrl").isNull()).isTrue();

        String retrievedBody = mockMvc.perform(get("/api/jobs/{id}",
                created.get("id").asText()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(objectMapper.readTree(retrievedBody)).isEqualTo(created);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://example.com/jobs/123",
            "https://example.com/jobs/123?ref=careers"
    })
    void acceptsHttpAndHttpsSourceUrls(String sourceUrl) throws Exception {
        ObjectNode request = validJobRequest();
        request.put("sourceUrl", sourceUrl);

        mockMvc.perform(post("/api/jobs")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sourceUrl").value(sourceUrl));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "", "   ", "/jobs/123", "//example.com/jobs/123",
            "ftp://example.com/jobs/123", "javascript:alert(1)",
            "https:///jobs/123", "https://exa mple.com/jobs/123"
    })
    void rejectsInvalidSourceUrl(String sourceUrl) throws Exception {
        ObjectNode request = validJobRequest();
        request.put("sourceUrl", sourceUrl);

        mockMvc.perform(post("/api/jobs")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void storesDistinctJobsWithSameCompanyAndTitle() throws Exception {
        ObjectNode firstRequest = validJobRequest();
        firstRequest.put("description", "First job description");
        ObjectNode secondRequest = validJobRequest();
        secondRequest.put("description", "Second job description");

        JsonNode first = objectMapper.readTree(mockMvc.perform(post("/api/jobs")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(firstRequest)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        JsonNode second = objectMapper.readTree(mockMvc.perform(post("/api/jobs")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(secondRequest)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());

        assertThat(first.get("id")).isNotEqualTo(second.get("id"));

        mockMvc.perform(get("/api/jobs/{id}", first.get("id").asText()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("First job description"));
        mockMvc.perform(get("/api/jobs/{id}", second.get("id").asText()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("Second job description"));
    }

    private ObjectNode validJobRequest() {
        return objectMapper.createObjectNode()
                .put("company", "Example Company")
                .put("title", "Backend Developer")
                .put("description", "Java and SQL experience required");
    }
}
