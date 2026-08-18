package com.example.springstarter.domain.item.domain;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ItemRepository extends JpaRepository<Item, UUID> {

	Optional<Item> findByIdAndUserIdAndDeletedAtIsNull(UUID id, UUID userId);

	Page<Item> findAllByUserIdAndDeletedAtIsNull(UUID userId, Pageable pageable);
}
