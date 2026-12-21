package com.hongren.careerassistant.job;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.hongren.careerassistant.job.dto.CreateJobRequest;
import com.hongren.careerassistant.job.dto.JobResponse;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/jobs")
public class JobController {

    private final JobService jobService;

    public JobController(JobService jobService) {
        this.jobService = jobService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public JobResponse createJob(@Valid @RequestBody CreateJobRequest request) {
        return JobResponse.from(jobService.createJob(request));
    }

    @GetMapping("/{id}")
    public JobResponse getJob(@PathVariable("id") UUID id) {
        return JobResponse.from(jobService.getJobById(id));
    }
}
