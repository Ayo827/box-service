package com.example.boxservice.web.dto;

import com.example.boxservice.domain.Box;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateBoxRequest(
        @NotNull
        @Size(min = 1, max = 20)
        @Pattern(regexp = "[A-Za-z0-9_-]*", message = "may only contain letters, numbers, '-' and '_'")
        String txref,

        @NotNull @Min(1) @Max(Box.MAX_WEIGHT_LIMIT)
        Integer weightLimit,

        @NotNull @Min(0) @Max(100)
        Integer batteryCapacity) {
}
