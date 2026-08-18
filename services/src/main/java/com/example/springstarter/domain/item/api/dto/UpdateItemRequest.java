package com.example.springstarter.domain.item.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateItemRequest(
		@Schema(description = "제목", example = "수정된 제목") @NotBlank @Size(max = 255) String title,
		@Schema(description = "설명", example = "수정된 설명입니다.") String description) {
}
