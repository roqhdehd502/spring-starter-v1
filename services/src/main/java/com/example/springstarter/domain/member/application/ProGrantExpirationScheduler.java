package com.example.springstarter.domain.member.application;

import com.example.springstarter.domain.member.domain.Member;
import com.example.springstarter.domain.member.domain.MemberPlan;
import com.example.springstarter.domain.member.domain.MemberRepository;
import java.time.OffsetDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 쿠폰/관리자 지급으로 Pro가 된 사용자의 {@code proExpiresAt}이 지나면 FREE로 되돌린다.
 * {@code @Scheduled} 잡을 쓰려면 {@link com.example.springstarter.BackendApplication}에 {@code @EnableScheduling}이 켜져 있어야 한다.
 */
@Component
public class ProGrantExpirationScheduler {

	private static final Logger log = LoggerFactory.getLogger(ProGrantExpirationScheduler.class);

	private final MemberRepository memberRepository;

	public ProGrantExpirationScheduler(MemberRepository memberRepository) {
		this.memberRepository = memberRepository;
	}

	@Scheduled(cron = "0 0 * * * *")
	@Transactional
	public void expireProGrants() {
		OffsetDateTime now = OffsetDateTime.now();
		List<Member> candidates = memberRepository.findAllByPlanAndProExpiresAtBefore(MemberPlan.PRO, now);
		candidates.forEach(Member::clearProGrant);
		if (!candidates.isEmpty()) {
			log.info("쿠폰/관리자 지급 Pro 만료 처리: {}건", candidates.size());
		}
	}
}
