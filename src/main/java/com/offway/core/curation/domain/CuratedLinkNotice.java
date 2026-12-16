package com.offway.core.curation.domain;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * 게시 중인 배너 하나가 <b>오늘 알릴 상태인가</b>(#627).
 *
 * <h2>왜 필요한가</h2>
 *
 * <p>기간이 있는 배너는 끝나는 날 조용히 사라진다({@link CuratedLink#activeOn}). 고향사랑기부제처럼 연말까지만
 * 의미 있는 배너를 걸면, 끝나기 전에 후속을 준비할 계기가 없고 끝난 뒤에도 백오피스에는 게시가 켜진 채로
 * 남는다. 정책 점검 알림(#220)이 정책에 하던 일을 배너에도 한다.
 *
 * <h2>무엇을 보지 않나</h2>
 *
 * <ul>
 *   <li><b>게시가 꺼진 배너</b> — 사용자에게 안 나가므로 끝나든 말든 알릴 이유가 없다
 *   <li><b>상시 배너</b> — 날짜를 보지 않는 것이 그 배너의 뜻이다
 * </ul>
 */
public enum CuratedLinkNotice {

    ENDING_SOON("종료 임박", CuratedLinkAlertKind.ENDING),
    ENDS_TODAY("오늘 종료", CuratedLinkAlertKind.ENDING),
    STARTS_TODAY("오늘부터 노출", CuratedLinkAlertKind.START),
    /** 기간은 지났는데 게시가 켜져 있다 — 사용자에게는 이미 안 보이지만 끄거나 연장할지 정해야 한다. */
    ENDED_STILL_PUBLISHED("기간 지남", CuratedLinkAlertKind.NEGLECT);

    /**
     * 종료 예고를 보내는 날. 배너는 정책보다 짧게 돌고 후속도 가볍게 준비하므로 일주일 전 한 번이면 된다.
     * 그날이 아니면 안 보낸다 — 매일 보내면 며칠 만에 아무도 안 본다.
     */
    public static final int NOTICE_DAYS_BEFORE = 7;

    private final String label;
    private final CuratedLinkAlertKind kind;

    CuratedLinkNotice(String label, CuratedLinkAlertKind kind) {
        this.label = label;
        this.kind = kind;
    }

    public String label() {
        return label;
    }

    public CuratedLinkAlertKind kind() {
        return kind;
    }

    /**
     * 오늘 알릴 사유 전부 — 알림 종류마다 많아야 하나다.
     *
     * <p>끝나는 쪽({@link #of})과 시작하는 쪽({@link #startOf})을 <b>따로 판정한다.</b> 한 줄로 우선순위를
     * 매기면 12/16 시작·12/23 종료 배너처럼 시작일이 종료 예고일과 겹칠 때 시작 알림이 빠지고, 다음 날에는
     * 시작일이 지나 영영 안 온다.
     */
    public static List<CuratedLinkNotice> noticesOn(CuratedLink link, LocalDate today) {
        return Stream.concat(of(link, today).stream(), startOf(link, today).stream()).toList();
    }

    /**
     * 오늘부터 보이는가.
     *
     * <p>시작과 끝이 같은 날인 하루짜리 배너는 "오늘 종료" 가 더 급해 그쪽만 알린다.
     */
    public static Optional<CuratedLinkNotice> startOf(CuratedLink link, LocalDate today) {
        if (!isWatched(link) || !today.equals(link.getStartsOn()) || today.equals(link.getEndsOn())) {
            return Optional.empty();
        }
        return Optional.of(STARTS_TODAY);
    }

    /** 끝나는 쪽으로 오늘 알릴 상태면 그 사유, 아니면 빈 값. 시작은 {@link #startOf} 가 따로 본다. */
    public static Optional<CuratedLinkNotice> of(CuratedLink link, LocalDate today) {
        if (!isWatched(link)) {
            return Optional.empty();
        }
        LocalDate end = link.getEndsOn();
        if (end != null) {
            if (end.isEqual(today)) {
                return Optional.of(ENDS_TODAY);
            }
            if (end.isBefore(today)) {
                return Optional.of(ENDED_STILL_PUBLISHED);
            }
            if (ChronoUnit.DAYS.between(today, end) == NOTICE_DAYS_BEFORE) {
                return Optional.of(ENDING_SOON);
            }
        }
        return Optional.empty();
    }

    /** 게시 중이고 날짜를 보는 배너만 — 꺼졌거나 상시면 알릴 이유가 없다. */
    private static boolean isWatched(CuratedLink link) {
        return link.isPublished() && !link.isAlwaysOn();
    }
}
