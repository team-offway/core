package com.offway.core.curation.domain;

/**
 * 배너 점검 알림의 종류(#627) — 정책 알림({@code PolicyAlertKind})과 같은 아이콘 규칙을 쓴다.
 *
 * <p>채널에서 정책과 배너가 섞여 오므로 <b>아이콘은 뜻을, 제목은 대상을</b> 말하게 맞췄다. ⏰ 는 어느 쪽이든
 * 끝나 간다는 뜻이고, 무엇이 끝나는지는 제목이 말한다.
 */
public enum CuratedLinkAlertKind {

    ENDING("⏰", "배너 종료 예고"),
    START("🟢", "오늘부터 보이는 배너"),
    NEGLECT("🧹", "기간이 지났는데 게시 중인 배너");

    private final String icon;
    private final String title;

    CuratedLinkAlertKind(String icon, String title) {
        this.icon = icon;
        this.title = title;
    }

    public String heading() {
        return icon + " " + title;
    }

    public String title() {
        return title;
    }
}
