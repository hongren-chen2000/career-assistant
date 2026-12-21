package com.hongren.careerassistant.fact.dto;

import jakarta.validation.constraints.NotNull;

public record ReviewFactRequest(
        @NotNull Action action,
        String correctedValue) {

    public enum Action {
        CONFIRM,
        REJECT,
        CORRECT
    }
}