package com.example.springstarter.domain.item.api.dto;

import com.example.springstarter.domain.item.domain.Item;
import java.time.OffsetDateTime;
import java.util.UUID;

public record ItemResponse(
		UUID id,
		String title,
		String description,
		OffsetDateTime createdAt,
		OffsetDateTime updatedAt) {

	public static ItemResponse from(Item item) {
		return new ItemResponse(
				item.getId(), item.getTitle(), item.getDescription(), item.getCreatedAt(), item.getUpdatedAt());
	}
}
