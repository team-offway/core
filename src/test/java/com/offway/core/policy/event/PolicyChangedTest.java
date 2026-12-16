package com.offway.core.policy.event;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.offway.core.policy.domain.Policy;
import com.offway.core.policy.domain.PolicySnapshot;
import com.offway.core.policy.domain.PolicyType;
import com.offway.core.policy.domain.PolicyVisibility;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 정책 변경 알림 문구(#627) — 받는 사람이 이 한 통만 보고 무엇이 바뀌었는지 알 수 있어야 한다. */
class PolicyChangedTest {

    private static final String CONSOLE = "https://api.offway.cloud/admin/";

    private static PolicySnapshot 디지털관광주민증() {
        return PolicySnapshot.of(Policy.builder()
                .type(PolicyType.DIGITAL_TOURIST_CARD)
                .name("디지털관광주민증")
                .applyUrl("https://korean.visitkorea.or.kr/dgtourcard")
                .verified(true)
                .build());
    }

    @Test
    void 추가_알림은_이름과_뱃지와_기간과_노출_상태를_싣는다() {
        String message = new PolicyChanged.Added(디지털관광주민증(), PolicyVisibility.SHOWING).message(CONSOLE);

        assertTrue(message.startsWith("🆕 혜택 추가됨 — 디지털관광주민증"), message);
        assertTrue(message.contains(PolicyType.DIGITAL_TOURIST_CARD.badgeText()), message);
        assertTrue(message.contains("상시"), message);
        assertTrue(message.contains("지금 노출 중"), message);
        assertTrue(message.contains(CONSOLE), message);
    }

    /** 신청 주소를 실으면 디스코드가 미리보기를 펼친다 — 판단은 백오피스에서 한다(#613 과 같은 판단). */
    @Test
    void 추가_알림에는_신청_주소를_싣지_않는다() {
        String message = new PolicyChanged.Added(디지털관광주민증(), PolicyVisibility.SHOWING).message(CONSOLE);

        assertFalse(message.contains("dgtourcard"), message);
    }

    @Test
    void 수정_알림은_바뀐_항목을_한_줄씩_싣는다() {
        String message = new PolicyChanged.Updated(
                        "반값여행",
                        List.of("기간 2026-04-07~2026-11-30 → 2026-04-07~2027-01-03", "혜택 상세 수정"),
                        PolicyVisibility.SHOWING)
                .message(CONSOLE);

        assertTrue(message.startsWith("✏️ 혜택 수정됨 — 반값여행"), message);
        assertTrue(message.contains("· 기간 2026-04-07~2026-11-30 → 2026-04-07~2027-01-03"), message);
        assertTrue(message.contains("· 혜택 상세 수정"), message);
        assertTrue(message.contains("지금 상태: 지금 노출 중"), message);
    }

    /** 바뀐 것 없이 만들 수 있으면, 저장만 다시 눌러도 채널이 울리는 길이 열린다. */
    @Test
    void 바뀐_것이_없는_수정_알림은_만들_수_없다() {
        assertThrows(IllegalArgumentException.class,
                () -> new PolicyChanged.Updated("반값여행", List.of(), PolicyVisibility.SHOWING));
    }

    @Test
    void 삭제_알림은_무엇이었는지를_싣는다() {
        PolicySnapshot ended = PolicySnapshot.of(Policy.builder()
                .type(PolicyType.STAY_FESTA)
                .name("2026 대한민국 숙박세일 페스타")
                .periodStart(LocalDate.of(2026, 9, 22))
                .periodEnd(LocalDate.of(2026, 11, 8))
                .verified(true)
                .build());

        String message = new PolicyChanged.Deleted(ended).message(CONSOLE);

        assertTrue(message.startsWith("🗑️ 혜택 삭제됨 — 2026 대한민국 숙박세일 페스타"), message);
        assertTrue(message.contains("마지막 기간 2026-09-22~2026-11-08"), message);
    }
}
