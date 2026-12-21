package com.hongren.careerassistant.job.dto;

import java.net.URI;
import java.net.URISyntaxException;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;

public record CreateJobRequest(
        @NotBlank(message = "company must not be blank")
        String company,

        @NotBlank(message = "title must not be blank")
        String title,

        @NotBlank(message = "description must not be blank")
        String description,
        String sourceUrl) {

    @AssertTrue(message = "sourceUrl must be an absolute HTTP or HTTPS URL")
    public boolean isSourceUrlValid() {
        if (sourceUrl == null) {
            return true;
        }

        try {
            URI uri = new URI(sourceUrl);
            return ("http".equalsIgnoreCase(uri.getScheme())
                    || "https".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null;
        } catch (URISyntaxException exception) {
            return false;
        }
    }
}
