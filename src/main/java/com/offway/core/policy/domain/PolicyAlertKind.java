package com.offway.core.policy.domain;

/**
 * 정책 점검 알림의 종류(#627) — <b>아이콘과 제목을 한 몸으로</b> 든다.
 *
 * <h2>왜 종류마다 아이콘이 다른가</h2>
 *
 * <p>예전에는 무엇을 보내든 {@code ⚠️} 하나였다. 채널에서 한 줄만 보고 <b>지금 손을 써야 하는지</b>를 가를
 * 수 없었다 — "오늘부터 뱃지가 뜬다" 는 반가운 소식인데 "끝났는데 그대로다" 와 같은 모양으로 왔다.
 *
 * <h2>왜 도메인에 있나</h2>
 *
 * <p>어느 사유가 어느 알림에 담기는지는 {@link PolicyStaleness} 가 정한다. 제목을 서비스가 따로 들면
 * "종료 예고" 라는 제목 아래 미검증 정책이 담기는 조합도 컴파일된다 — 제목과 담을 것을 한 곳이 소유해야
 * 그 어긋남이 생기지 않는다.
 */
public enum PolicyAlertKind {

    /** 곧 끝나는 정책 — 날마다 보되 정해진 예고일에만 걸린다. */
    EXPIRY("⏰", "정책 종료 예고"),

    /** 오늘부터 뱃지가 뜨는 정책 — 미리 만들어 둔 다음 시즌이 실제로 켜졌는지 확인한다. */
    START("🟢", "오늘부터 노출되는 정책"),

    /** 끝났거나 미검증이거나 확인이 낡은 것 — 고칠 때까지 계속 걸리므로 주 1회로 묶는다. */
    NEGLECT("🧹", "손봐야 할 정책");

    private final String icon;
    private final String title;

    PolicyAlertKind(String icon, String title) {
        this.icon = icon;
        this.title = title;
    }

    /** 채널 첫 줄 — 아이콘과 제목. */
    public String heading() {
        return icon + " " + title;
    }

    public String title() {
        return title;
    }
}
