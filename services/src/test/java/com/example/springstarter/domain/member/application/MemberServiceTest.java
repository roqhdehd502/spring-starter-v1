package com.example.springstarter.domain.member.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.springstarter.domain.member.domain.Member;
import com.example.springstarter.domain.member.domain.MemberPlan;
import com.example.springstarter.domain.member.domain.MemberRepository;
import com.example.springstarter.global.security.RefreshTokenStore;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class MemberServiceTest {

	@Mock
	private MemberRepository memberRepository;
	@Mock
	private RefreshTokenStore refreshTokenStore;

	private MemberService memberService;
	private UUID memberId;
	private Member member;

	@BeforeEach
	void setUp() {
		memberService = new MemberService(memberRepository, refreshTokenStore);
		member = Member.createLocal("user@example.com", "hashed");
		memberId = UUID.randomUUID();
		ReflectionTestUtils.setField(member, "id", memberId);
	}

	@Test
	void withdraw_탈퇴_처리되고_리프레시_토큰이_무효화된다() {
		when(memberRepository.findById(memberId)).thenReturn(Optional.of(member));

		memberService.withdraw(memberId);

		assertThat(member.isWithdrawn()).isTrue();
		verify(refreshTokenStore).invalidate(memberId);
	}

	@Test
	void updateName_이름을_변경() {
		when(memberRepository.findById(memberId)).thenReturn(Optional.of(member));

		Member result = memberService.updateName(memberId, "홍길동");

		assertThat(result.getName()).isEqualTo("홍길동");
	}

	@Test
	void clearProGrant_Pro_보장_기간이_있어도_무조건_Free로() {
		member.extendProUntil(30);
		when(memberRepository.findById(memberId)).thenReturn(Optional.of(member));

		Member result = memberService.clearProGrant(memberId);

		assertThat(result.getPlan()).isEqualTo(MemberPlan.FREE);
		assertThat(result.getProExpiresAt()).isNull();
	}
}
