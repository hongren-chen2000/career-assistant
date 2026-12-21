package com.hongren.careerassistant.job;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;

import com.hongren.careerassistant.job.dto.CreateJobRequest;

@Service
public class JobService {

    private final Map<UUID, JobDescription> jobs = new ConcurrentHashMap<>();

    public JobDescription createJob(CreateJobRequest request) {
        JobDescription job = new JobDescription(
                UUID.randomUUID(),
                request.company(),
                request.title(),
                request.description(),
                request.sourceUrl(),
                Instant.now());

        jobs.put(job.id(), job);
        return job;
    }

    public JobDescription getJobById(UUID id) {
        JobDescription job = jobs.get(id);

        if (job == null) {
            throw new JobNotFoundException(id);
        }

        return job;
    }
}
