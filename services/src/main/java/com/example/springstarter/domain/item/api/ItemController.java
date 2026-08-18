package com.example.springstarter.domain.item.api;

import com.example.springstarter.domain.item.api.dto.CreateItemRequest;
import com.example.springstarter.domain.item.api.dto.ItemResponse;
import com.example.springstarter.domain.item.api.dto.UpdateItemRequest;
import com.example.springstarter.domain.item.application.ItemService;
import com.example.springstarter.global.error.ErrorResponse;
import com.example.springstarter.global.security.MemberPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PagedModel;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 인증된 회원 소유의 리소스를 생성/조회/수정/삭제하는 CRUD 예시 API. */
@Tag(name = "Item", description = "CRUD 예시 API")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/items")
public class ItemController {

	private final ItemService itemService;

	public ItemController(ItemService itemService) {
		this.itemService = itemService;
	}

	@Operation(summary = "항목 생성")
	@ApiResponse(responseCode = "200", description = "생성 성공")
	@ApiResponse(responseCode = "400", description = "요청 형식 오류",
			content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
	@PostMapping
	public ResponseEntity<ItemResponse> create(
			@AuthenticationPrincipal MemberPrincipal principal, @Valid @RequestBody CreateItemRequest request) {
		return ResponseEntity.ok(ItemResponse.from(
				itemService.create(principal.memberId(), request.title(), request.description())));
	}

	@Operation(summary = "항목 목록 조회", description = "현재 회원 소유의 항목 목록을 페이지 단위로 조회한다 (소프트 삭제된 항목 제외).")
	@ApiResponse(responseCode = "200", description = "조회 성공")
	@GetMapping
	public ResponseEntity<PagedModel<ItemResponse>> list(
			@AuthenticationPrincipal MemberPrincipal principal,
			@ParameterObject
			@PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
		Page<ItemResponse> page = itemService.list(principal.memberId(), pageable).map(ItemResponse::from);
		return ResponseEntity.ok(new PagedModel<>(page));
	}

	@Operation(summary = "항목 상세 조회")
	@ApiResponse(responseCode = "200", description = "조회 성공")
	@ApiResponse(responseCode = "400", description = "존재하지 않거나 소유하지 않은 항목",
			content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
	@GetMapping("/{itemId}")
	public ResponseEntity<ItemResponse> get(
			@AuthenticationPrincipal MemberPrincipal principal, @PathVariable UUID itemId) {
		return ResponseEntity.ok(ItemResponse.from(itemService.getOwned(itemId, principal.memberId())));
	}

	@Operation(summary = "항목 수정")
	@ApiResponse(responseCode = "200", description = "수정 성공")
	@ApiResponse(responseCode = "400", description = "요청 형식 오류 또는 존재하지 않거나 소유하지 않은 항목",
			content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
	@PatchMapping("/{itemId}")
	public ResponseEntity<ItemResponse> update(
			@AuthenticationPrincipal MemberPrincipal principal,
			@PathVariable UUID itemId,
			@Valid @RequestBody UpdateItemRequest request) {
		return ResponseEntity.ok(ItemResponse.from(
				itemService.update(itemId, principal.memberId(), request.title(), request.description())));
	}

	@Operation(summary = "항목 삭제", description = "소프트 삭제 처리한다.")
	@ApiResponse(responseCode = "204", description = "삭제 성공")
	@ApiResponse(responseCode = "400", description = "존재하지 않거나 소유하지 않은 항목",
			content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
	@DeleteMapping("/{itemId}")
	public ResponseEntity<Void> delete(
			@AuthenticationPrincipal MemberPrincipal principal, @PathVariable UUID itemId) {
		itemService.delete(itemId, principal.memberId());
		return ResponseEntity.noContent().build();
	}
}
