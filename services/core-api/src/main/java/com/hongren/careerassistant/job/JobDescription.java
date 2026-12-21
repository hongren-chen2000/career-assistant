package com.hongren.careerassistant.job;

import java.time.Instant;
import java.util.UUID;

public record JobDescription(
        UUID id,
        String company,
        String title,
        String description,
        String sourceUrl,
        Instant createdAt) {
}
