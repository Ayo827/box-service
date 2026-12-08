package com.example.boxservice.web.dto;

import com.example.boxservice.domain.Item;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ItemDto(
        @NotNull
        @Size(min = 1, max = 100)
        @Pattern(regexp = "[A-Za-z0-9_-]*", message = "may only contain letters, numbers, '-' and '_'")
        String name,

        @NotNull @Positive
        Integer weight,

        @NotNull
        @Size(min = 1, max = 100)
        @Pattern(regexp = "[A-Z0-9_]*", message = "may only contain upper case letters, numbers and '_'")
        String code) {

    public static ItemDto from(Item item) {
        return new ItemDto(item.getName(), item.getWeight(), item.getCode());
    }
}
