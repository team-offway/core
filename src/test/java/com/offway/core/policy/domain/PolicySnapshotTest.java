package com.offway.core.policy.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 수정 알림에 무엇이 바뀌었다고 적을지(#627).
 *
 * <p>여기서 잠그는 것은 둘이다 — <b>바뀐 것만 적는다</b>, 그리고 <b>안 바뀌었으면 아무것도 안 적는다</b>.
 * 뒤쪽이 깨지면 저장 버튼을 다시 누를 때마다 채널이 울린다.
 */
class PolicySnapshotTest {

    private static Policy.PolicyBuilder 반값여행() {
        return Policy.builder()
                .type(PolicyType.REGIONAL_VOUCHER)
                .name("지역사랑 휴가지원(반값여행)")
                .benefitDetail("여행경비의 50%를 지역화폐로 환급")
                .periodStart(LocalDate.of(2026, 4, 7))
                .periodEnd(LocalDate.of(2026, 11, 30))
                .applyUrl("https://korean.visitkorea.or.kr/dgtourcard/tour50.do")
                .verified(true)
                .checkedOn(LocalDate.of(2026, 8, 28));
    }

    @Test
    void 아무것도_안_바꾸면_바뀐_것이_없다() {
        PolicySnapshot before = PolicySnapshot.of(반값여행().build());

        assertTrue(before.changesTo(PolicySnapshot.of(반값여행().build())).isEmpty());
    }

    @Test
    void 기간이_바뀌면_전후를_그대로_싣는다() {
        PolicySnapshot before = PolicySnapshot.of(반값여행().build());
        PolicySnapshot after = PolicySnapshot.of(반값여행().periodEnd(LocalDate.of(2027, 1, 3)).build());

        assertEquals(List.of("기간 2026-04-07~2026-11-30 → 2026-04-07~2027-01-03"), before.changesTo(after));
    }

    @Test
    void 검증과_확인일은_짧아서_값을_함께_싣는다() {
        PolicySnapshot before = PolicySnapshot.of(반값여행().verified(false).build());
        PolicySnapshot after = PolicySnapshot.of(반값여행().checkedOn(LocalDate.of(2026, 12, 16)).build());

        List<String> changes = before.changesTo(after);

        assertTrue(changes.contains("검증 미검증 → 검증"), changes.toString());
        assertTrue(changes.contains("확인일 2026-08-28 → 2026-12-16"), changes.toString());
    }

    /** 수백 자 상세를 전후로 실으면 알림이 문단이 된다 — 바뀌었다는 사실만 싣는다. */
    @Test
    void 긴_글은_바뀌었다는_사실만_싣는다() {
        PolicySnapshot before = PolicySnapshot.of(반값여행().build());
        PolicySnapshot after = PolicySnapshot.of(반값여행().benefitDetail("청년 70% 환급 추가").build());

        assertEquals(List.of("혜택 상세 수정"), before.changesTo(after));
    }

    /** 주소 값을 실으면 디스코드가 미리보기를 펼친다 — 추가·삭제 알림처럼 바뀐 사실만 싣는다. */
    @Test
    void 신청_주소는_값_없이_바뀐_사실만_싣는다() {
        PolicySnapshot before = PolicySnapshot.of(반값여행().build());
        PolicySnapshot after = PolicySnapshot.of(반값여행().applyUrl("https://www.gangjin.go.kr").build());

        assertEquals(List.of("신청 주소 수정"), before.changesTo(after));
    }

    /** 지역 이름까지 실으면 수십 곳이라 알림이 길어진다 — 몇 곳인지만 싣는다(#631). */
    @Test
    void 대상_지역은_곳_수만_싣는다() {
        Policy.PolicyBuilder 화천행사 = Policy.builder().type(PolicyType.LOCAL_EVENT).name("화천 행사");
        PolicySnapshot before = PolicySnapshot.of(화천행사.regionIds(List.of(7L)).build());

        assertEquals(List.of("대상 지역 1곳 → 2곳"),
                before.changesTo(PolicySnapshot.of(화천행사.regionIds(List.of(7L, 8L)).build())));
        assertEquals(List.of("대상 지역 수정(1곳)"),
                before.changesTo(PolicySnapshot.of(화천행사.regionIds(List.of(9L)).build())));
    }

    @Test
    void 기간이_비면_상시로_읽는다() {
        PolicySnapshot open = PolicySnapshot.of(반값여행().periodStart(null).periodEnd(null).build());

        assertEquals("상시", open.period());
    }

    @Test
    void 뱃지_문구는_분류에서_온다() {
        assertEquals(PolicyType.REGIONAL_VOUCHER.badgeText(), PolicySnapshot.of(반값여행().build()).badgeText());
    }
}
