package com.offway.core.curation.domain;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * 팀에게 보낼 배너 점검 한 통(#627) — 정책 점검({@code PolicyAlert})처럼 <b>여러 건을 한 메시지로</b> 묶고,
 * 보낼 것이 없으면 만들지 않는다.
 *
 * <p>줄에는 <b>제목·사유·날짜·칩 문구</b>를 싣는다. 링크 주소는 싣지 않는다 — 디스코드가 미리보기를 펼쳐
 * 채널이 지저분해지고, 판단은 백오피스에서 한다(#613 과 같은 판단).
 */
public record CuratedLinkAlert(CuratedLinkAlertKind kind, List<String> lines) {

    public CuratedLinkAlert {
        Objects.requireNonNull(kind, "알림 종류는 null 일 수 없습니다.");
        lines = List.copyOf(lines);
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("보낼 것이 없으면 알림을 만들지 않습니다.");
        }
    }

    /** 그 종류에 걸리는 배너로 한 통을 만든다 — 없으면 빈 값. */
    public static Optional<CuratedLinkAlert> of(CuratedLinkAlertKind kind, List<CuratedLink> links, LocalDate today) {
        List<String> lines = links.stream()
                .flatMap(link -> CuratedLinkNotice.noticesOn(link, today).stream()
                        .filter(notice -> notice.kind() == kind)
                        .map(notice -> describe(link, notice, today)))
                .toList();
        return lines.isEmpty() ? Optional.empty() : Optional.of(new CuratedLinkAlert(kind, lines));
    }

    public String message() {
        return "%s %d건\n%s".formatted(kind.heading(), lines.size(), String.join("\n", lines));
    }

    private static String describe(CuratedLink link, CuratedLinkNotice notice, LocalDate today) {
        return "· %s — %s · 칩 \"%s\"".formatted(link.getTitle(), detail(link, notice, today), link.getChipText());
    }

    private static String detail(CuratedLink link, CuratedLinkNotice notice, LocalDate today) {
        LocalDate end = link.getEndsOn();
        return switch (notice) {
            case ENDING_SOON -> "%s(%s, %d일 남음)".formatted(notice.label(), end, ChronoUnit.DAYS.between(today, end));
            case ENDS_TODAY -> "%s(%s) — 내일부터 안 보입니다".formatted(notice.label(), end);
            case STARTS_TODAY -> "%s(%s까지)".formatted(notice.label(), end == null ? "종료일 없음" : end);
            case ENDED_STILL_PUBLISHED -> "%s(%s, %d일 지남) — 끄거나 기간을 늘려 주세요"
                    .formatted(notice.label(), end, ChronoUnit.DAYS.between(end, today));
        };
    }
}
