package com.offway.core.policy.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/**
 * 저장한 정책이 오늘 화면에 뜨는가(#627).
 *
 * <p>저장에 성공했다고 뜨는 것은 아니다 — 검증을 안 켰거나 날짜가 어긋나면 조용히 안 나간다. 그 네 갈래가
 * 정확히 갈리는지를 잠근다.
 */
class PolicyVisibilityTest {

    private static final LocalDate 오늘 = LocalDate.of(2026, 12, 16);

    private static Policy 정책(LocalDate start, LocalDate end, boolean verified) {
        return Policy.builder()
                .type(PolicyType.DIGITAL_TOURIST_CARD)
                .name("디지털관광주민증")
                .periodStart(start)
                .periodEnd(end)
                .verified(verified)
                .build();
    }

    @Test
    void 기간_안이고_검증됐으면_노출_중이다() {
        assertEquals(PolicyVisibility.SHOWING, 정책(오늘.minusDays(1), 오늘.plusDays(1), true).visibilityOn(오늘));
    }

    @Test
    void 기간이_없으면_상시라_노출_중이다() {
        assertEquals(PolicyVisibility.SHOWING, 정책(null, null, true).visibilityOn(오늘));
    }

    @Test
    void 시작_전이면_시작일부터_뜬다() {
        assertEquals(PolicyVisibility.SCHEDULED, 정책(오늘.plusDays(3), 오늘.plusDays(30), true).visibilityOn(오늘));
    }

    @Test
    void 끝났으면_안_뜬다() {
        assertEquals(PolicyVisibility.ENDED, 정책(오늘.minusDays(30), 오늘.minusDays(1), true).visibilityOn(오늘));
    }

    /** 미검증이면 기간이 맞아도 안 나간다 — 그쪽이 먼저 고칠 것이라 기간보다 앞서 판정한다. */
    @Test
    void 미검증이면_기간과_무관하게_안_뜬다() {
        assertEquals(PolicyVisibility.UNVERIFIED, 정책(오늘.minusDays(1), 오늘.plusDays(1), false).visibilityOn(오늘));
    }
}
