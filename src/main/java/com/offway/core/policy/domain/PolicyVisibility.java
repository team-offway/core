package com.offway.core.policy.domain;

import java.time.LocalDate;

/**
 * 정책이 <b>오늘 사용자 화면에 뜨는가</b>(#627) — 어드민이 저장한 직후 알림에 함께 싣는다.
 *
 * <h2>왜 따로 알려 주나</h2>
 *
 * <p>저장에 성공했다고 뱃지가 뜨는 것은 아니다. 검증을 안 켰거나, 기간을 다음 달로 적었거나, 이미 지난
 * 날짜를 넣었으면 <b>조용히 아무것도 안 나간다.</b> 어드민은 "넣었다" 로 기억하고, 사용자는 못 본다.
 * 저장한 그 자리에서 이 한 줄이 그 차이를 말해 준다.
 */
public enum PolicyVisibility {

    SHOWING("지금 노출 중"),
    SCHEDULED("시작일부터 노출"),
    ENDED("기간이 지나 노출 안 됨"),
    UNVERIFIED("미검증이라 노출 안 됨");

    private final String label;

    PolicyVisibility(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /**
     * 오늘 기준으로 판정한다.
     *
     * <p><b>검증을 먼저 본다.</b> 미검증이면 기간이 맞아도 안 나가므로, 기간 사정보다 그쪽이 먼저 고칠 것이다.
     */
    static PolicyVisibility of(Policy policy, LocalDate today) {
        if (!policy.isVerified()) {
            return UNVERIFIED;
        }
        if (policy.isActiveOn(today)) {
            return SHOWING;
        }
        if (policy.getPeriodStart() != null && today.isBefore(policy.getPeriodStart())) {
            return SCHEDULED;
        }
        return ENDED;
    }
}
