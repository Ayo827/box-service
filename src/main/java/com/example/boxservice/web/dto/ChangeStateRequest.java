package com.example.boxservice.web.dto;

import com.example.boxservice.domain.BoxState;
import jakarta.validation.constraints.NotNull;

public record ChangeStateRequest(@NotNull BoxState state) {
}
