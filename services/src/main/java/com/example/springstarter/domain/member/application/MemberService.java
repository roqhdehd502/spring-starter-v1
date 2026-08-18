package com.example.springstarter.domain.member.application;

import com.example.springstarter.domain.member.domain.Member;
import com.example.springstarter.domain.member.domain.MemberRepository;
import com.example.springstarter.global.security.RefreshTokenStore;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@Transactional(readOnly = true)
public class MemberService {

	private final MemberRepository memberRepository;
	private final RefreshTokenStore refreshTokenStore;

	public MemberService(MemberRepository memberRepository, RefreshTokenStore refreshTokenStore) {
		this.memberRepository = memberRepository;
		this.refreshTokenStore = refreshTokenStore;
	}

	public Member getById(UUID memberId) {
		return memberRepository.findById(memberId)
				.orElseThrow(() -> new IllegalArgumentException("존재하지 않는 회원입니다."));
	}

	/**
	 * 회원 탈퇴. items 등 다른 테이블이 FK로 참조해 하드 삭제는 불가능하므로 {@link Member#withdraw()}로
	 * 개인정보만 익명화한다.
	 */
	@Transactional
	public void withdraw(UUID memberId) {
		Member member = getById(memberId);
		member.withdraw();
		refreshTokenStore.invalidate(memberId);
	}

	/** 표시 이름 변경(옵셔널). 빈 값 전달은 {@link Member#changeName}이 "이름 지우기"로 처리한다. */
	@Transactional
	public Member updateName(UUID memberId, String name) {
		Member member = getById(memberId);
		member.changeName(name);
		return member;
	}

	/** 쿠폰/관리자 지급으로 남은 Pro 보장 기간까지 포함해 무조건 Free로 되돌린다. */
	@Transactional
	public Member clearProGrant(UUID memberId) {
		Member member = getById(memberId);
		member.clearProGrant();
		return member;
	}

	/** Admin의 CS 대응용 사용자 조회 — 이메일 부분 일치 검색. */
	public Page<Member> search(String keyword, Pageable pageable) {
		return StringUtils.hasText(keyword)
				? memberRepository.findByEmailContainingIgnoreCase(keyword, pageable)
				: memberRepository.findAll(pageable);
	}
}
