package com.example.springstarter.domain.item.application;

import com.example.springstarter.domain.item.domain.Item;
import com.example.springstarter.domain.item.domain.ItemRepository;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ItemService {

	private final ItemRepository itemRepository;

	public ItemService(ItemRepository itemRepository) {
		this.itemRepository = itemRepository;
	}

	@Transactional
	public Item create(UUID userId, String title, String description) {
		return itemRepository.save(Item.create(userId, title, description));
	}

	public Page<Item> list(UUID userId, Pageable pageable) {
		return itemRepository.findAllByUserIdAndDeletedAtIsNull(userId, pageable);
	}

	public Item getOwned(UUID itemId, UUID userId) {
		return itemRepository.findByIdAndUserIdAndDeletedAtIsNull(itemId, userId)
				.orElseThrow(() -> new IllegalArgumentException("존재하지 않는 항목입니다."));
	}

	@Transactional
	public Item update(UUID itemId, UUID userId, String title, String description) {
		Item item = getOwned(itemId, userId);
		item.update(title, description);
		return item;
	}

	@Transactional
	public void delete(UUID itemId, UUID userId) {
		Item item = getOwned(itemId, userId);
		item.markDeleted();
	}
}
