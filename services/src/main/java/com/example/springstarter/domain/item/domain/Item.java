package com.example.springstarter.domain.item.domain;

import com.example.springstarter.global.jpa.SoftDeleteBaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UuidGenerator;

/** CRUD 예시 도메인. {@code items} 테이블 — 소유자(user)별로 격리되어 조회/수정/삭제된다. */
@Getter
@Entity
@Table(name = "items")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Item extends SoftDeleteBaseEntity {

	@Id
	@GeneratedValue
	@UuidGenerator
	private UUID id;

	@Column(name = "user_id", nullable = false)
	private UUID userId;

	@Column(nullable = false)
	private String title;

	private String description;

	private Item(UUID userId, String title, String description) {
		this.userId = userId;
		this.title = title;
		this.description = description;
	}

	public static Item create(UUID userId, String title, String description) {
		return new Item(userId, title, description);
	}

	public void update(String title, String description) {
		this.title = title;
		this.description = description;
	}
}
