package com.offway.core.curation.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 배너를 언제 알릴지(#627).
 *
 * <p>잠그는 것은 <b>"그날에만"</b> 이다 — 보내는 것만 확인하면 매일 보내는 구현도 통과하고, 그러면 며칠 만에
 * 아무도 안 본다. 날짜를 고정해 시계에 안 묶이게 한다.
 */
class CuratedLinkNoticeTest {

    private static final LocalDate 오늘 = LocalDate.of(2026, 12, 16);

    private static CuratedLink.CuratedLinkBuilder 고향사랑기부제() {
        return CuratedLink.builder()
                .title("고향사랑기부제")
                .chipText("기부하고 세액공제")
                .linkUrl("https://ilovegohyang.go.kr")
                .surfaces(Set.of(Surface.HOME))
                .published(true);
    }

    private static CuratedLink 끝나는_배너(LocalDate endsOn) {
        return 고향사랑기부제().endsOn(endsOn).build();
    }

    @Test
    void 일주일_전에_종료를_예고한다() {
        assertEquals(Optional.of(CuratedLinkNotice.ENDING_SOON),
                CuratedLinkNotice.of(끝나는_배너(오늘.plusDays(CuratedLinkNotice.NOTICE_DAYS_BEFORE)), 오늘));
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 6, 8, 30})
    void 예고일이_아닌_날에는_조용하다(int daysBefore) {
        assertEquals(Optional.empty(), CuratedLinkNotice.of(끝나는_배너(오늘.plusDays(daysBefore)), 오늘));
    }

    @Test
    void 종료_당일은_따로_알린다() {
        assertEquals(Optional.of(CuratedLinkNotice.ENDS_TODAY), CuratedLinkNotice.of(끝나는_배너(오늘), 오늘));
    }

    @Test
    void 끝났는데_게시가_켜져_있으면_방치로_본다() {
        assertEquals(Optional.of(CuratedLinkNotice.ENDED_STILL_PUBLISHED),
                CuratedLinkNotice.of(끝나는_배너(오늘.minusDays(3)), 오늘));
    }

    @Test
    void 시작일_당일에_오늘부터_보인다고_알린다() {
        CuratedLink starting = 고향사랑기부제().startsOn(오늘).endsOn(오늘.plusDays(30)).build();

        assertEquals(Optional.of(CuratedLinkNotice.STARTS_TODAY), CuratedLinkNotice.startOf(starting, 오늘));
    }

    /** 오늘 시작해 일주일 뒤 끝나는 배너 — 시작 알림이 종료 예고에 가려지면 다음 날엔 영영 안 온다. */
    @Test
    void 시작일이_종료_예고일과_겹쳐도_둘_다_알린다() {
        CuratedLink week = 고향사랑기부제().startsOn(오늘).endsOn(오늘.plusDays(CuratedLinkNotice.NOTICE_DAYS_BEFORE)).build();

        assertEquals(List.of(CuratedLinkNotice.ENDING_SOON, CuratedLinkNotice.STARTS_TODAY),
                CuratedLinkNotice.noticesOn(week, 오늘));
    }

    @Test
    void 하루짜리_배너는_종료만_알린다() {
        CuratedLink oneDay = 고향사랑기부제().startsOn(오늘).endsOn(오늘).build();

        assertEquals(List.of(CuratedLinkNotice.ENDS_TODAY), CuratedLinkNotice.noticesOn(oneDay, 오늘));
    }

    /** 사용자에게 안 나가는 배너는 끝나든 말든 알릴 이유가 없다. */
    @Test
    void 게시가_꺼진_배너는_보지_않는다() {
        CuratedLink draft = 고향사랑기부제().published(false).endsOn(오늘).build();

        assertEquals(List.of(), CuratedLinkNotice.noticesOn(draft, 오늘));
    }

    /** 날짜를 보지 않는 것이 상시 배너의 뜻이다. */
    @Test
    void 상시_배너는_보지_않는다() {
        CuratedLink always = 고향사랑기부제().alwaysOn(true).build();

        assertEquals(List.of(), CuratedLinkNotice.noticesOn(always, 오늘));
    }

    @Test
    void 사유마다_담길_알림이_정해져_있다() {
        assertEquals(CuratedLinkAlertKind.ENDING, CuratedLinkNotice.ENDING_SOON.kind());
        assertEquals(CuratedLinkAlertKind.ENDING, CuratedLinkNotice.ENDS_TODAY.kind());
        assertEquals(CuratedLinkAlertKind.START, CuratedLinkNotice.STARTS_TODAY.kind());
        assertEquals(CuratedLinkAlertKind.NEGLECT, CuratedLinkNotice.ENDED_STILL_PUBLISHED.kind());
    }

    @Test
    void 걸린_배너를_한_통으로_묶고_칩_문구까지_싣는다() {
        List<CuratedLink> links = List.of(
                끝나는_배너(오늘.plusDays(CuratedLinkNotice.NOTICE_DAYS_BEFORE)),
                끝나는_배너(오늘),
                끝나는_배너(오늘.plusDays(20)));

        CuratedLinkAlert alert = CuratedLinkAlert.of(CuratedLinkAlertKind.ENDING, links, 오늘).orElseThrow();

        assertEquals(2, alert.lines().size(), "예고일과 당일만 담긴다");
        assertTrue(alert.message().startsWith("⏰ 배너 종료 예고 2건"), alert.message());
        assertTrue(alert.message().contains("7일 남음"), alert.message());
        assertTrue(alert.message().contains("내일부터 안 보입니다"), alert.message());
        assertTrue(alert.message().contains("칩 \"기부하고 세액공제\""), alert.message());
    }

    @Test
    void 보낼_것이_없으면_알림을_만들지_않는다() {
        assertEquals(Optional.empty(),
                CuratedLinkAlert.of(CuratedLinkAlertKind.ENDING, List.of(끝나는_배너(오늘.plusDays(20))), 오늘));
    }
}
