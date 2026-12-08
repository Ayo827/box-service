package com.example.boxservice.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record LoadItemsRequest(@NotEmpty List<@NotNull @Valid ItemDto> items) {
}
