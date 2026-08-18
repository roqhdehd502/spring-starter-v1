package com.example.springstarter.domain.item.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateItemRequest(
		@Schema(description = "제목", example = "첫 번째 항목") @NotBlank @Size(max = 255) String title,
		@Schema(description = "설명", example = "예시로 만든 항목입니다.") String description) {
}
