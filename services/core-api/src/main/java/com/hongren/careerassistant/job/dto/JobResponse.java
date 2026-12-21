package com.hongren.careerassistant.job.dto;

import java.time.Instant;
import java.util.UUID;

import com.hongren.careerassistant.job.JobDescription;

public record JobResponse(
        UUID id,
        String company,
        String title,
        String description,
        String sourceUrl,
        Instant createdAt) {

    public static JobResponse from(JobDescription job) {
        return new JobResponse(
                job.id(),
                job.company(),
                job.title(),
                job.description(),
                job.sourceUrl(),
                job.createdAt());
    }
}
