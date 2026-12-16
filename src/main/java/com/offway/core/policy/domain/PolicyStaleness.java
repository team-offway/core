package com.offway.core.policy.domain;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * 정책 하나가 <b>사람 손을 필요로 하는 상태인가</b>(#220).
 *
 * <p>정책은 수동 seed 라 낡는 것이 유일한 실패 모드인데, 낡으면 {@link Policy#isActiveOn} 이 막아 뱃지가
 * <b>조용히 사라진다.</b> 사용자에게 거짓말은 안 하지만 우리도 모른다 — 후속 캠페인이 열려도 시드를 안
 * 고치면 서비스는 계속 비어 있다.
 *
 * <p>판정을 여기 두는 이유는 <b>날짜를 고정해 검증하기 위해서</b>다. 스케줄러 안에 두면 "D-14 에만
 * 보낸다" 를 확인하려고 시계를 돌려야 한다.
 */
public enum PolicyStaleness {

    /**
     * 곧 끝난다 — 예고.
     *
     * <p><b>이쪽이 본체다.</b> 만료 후에 알리면 이미 뱃지가 사라진 뒤라, 그 사이 사용자는 받을 수 있는
     * 혜택을 못 본다.
     */
    EXPIRING_SOON("종료 임박", PolicyAlertKind.EXPIRY),

    /** 오늘 끝난다 — 내일부터 뱃지가 사라진다. */
    EXPIRES_TODAY("오늘 종료", PolicyAlertKind.EXPIRY),

    /** 이미 끝났는데 아직 그대로다 — 후속 캠페인이 열렸는지 확인해야 한다. */
    EXPIRED("종료됨", PolicyAlertKind.NEGLECT),

    /**
     * 오늘부터 뱃지가 뜬다(#627) — 손볼 것이 아니라 <b>켜졌다는 소식</b>이다.
     *
     * <p>다음 시즌 정책은 미리 만들어 두는 것이 정상 작업이다. 그런데 시작일이 되어 실제로 켜졌는지는
     * 아무도 안 본다 — 날짜를 잘못 넣었어도 아무 일도 안 일어난 것처럼 보인다. 이 줄이 그 날을 알린다.
     */
    STARTS_TODAY("오늘부터 노출", PolicyAlertKind.START),

    /** 존재는 확인됐으나 상세·기간이 미확정이라 화면에 안 나간다. */
    UNVERIFIED("미검증", PolicyAlertKind.NEGLECT),

    /** 기간은 멀쩡한데 확인한 지 오래됐다 — 기관 페이지는 개편이 잦다. */
    STALE_CHECK("확인 오래됨", PolicyAlertKind.NEGLECT);

    /** 종료 예고를 보내는 날. 이 날이 아니면 안 보낸다 — 매일 보내면 며칠 만에 아무도 안 본다. */
    private static final int[] NOTICE_DAYS_BEFORE = {14, 7};

    /** 확인일자가 이만큼 지나면 다시 보라고 한다. 기관 페이지 개편 주기를 넉넉히 잡은 값이다. */
    public static final int STALE_CHECK_DAYS = 90;

    private final String label;

    /** 이 사유가 담길 알림. 사유와 알림 종류를 한 곳이 이어 둬야 제목과 내용이 어긋나지 않는다. */
    private final PolicyAlertKind kind;

    PolicyStaleness(String label, PolicyAlertKind kind) {
        this.label = label;
        this.kind = kind;
    }

    /** 화면·알림에 그대로 쓸 한글 사유. */
    public String label() {
        return label;
    }

    /**
     * 오늘 알릴 사유 전부 — <b>알림 종류마다 많아야 하나</b>다.
     *
     * <p>손볼 것({@link #of})과 켜졌다는 소식({@link #startOf})은 <b>따로 판정한다.</b> 한 줄로 우선순위를
     * 매기면 시작일이 종료 예고일과 겹치는 정책(9/1 시작·9/8 종료 등)의 시작 알림이 빠지고, 다음 날에는
     * 시작일 조건이 지나 영영 안 온다. 둘은 다른 통으로 나가므로 한 정책이 양쪽에 실려도 목록이 흐려지지
     * 않는다.
     */
    public static List<PolicyStaleness> reasonsOn(Policy policy, LocalDate today) {
        return Stream.concat(of(policy, today).stream(), startOf(policy, today).stream()).toList();
    }

    /**
     * 오늘 켜지는가 — 검증된 정책의 시작일 하루만.
     *
     * <p>미검증이면 시작일이 와도 안 뜨므로 "오늘부터" 라고 하면 거짓말이다. <b>오늘 시작해 오늘 끝나는
     * 하루짜리</b>는 "오늘 종료" 가 더 급해 그쪽만 알린다 — 같은 날 "켜졌다" 와 "끝난다" 를 둘 다 보내면
     * 읽는 사람이 어느 쪽인지 다시 따져야 한다.
     */
    public static Optional<PolicyStaleness> startOf(Policy policy, LocalDate today) {
        if (!policy.isVerified() || !today.equals(policy.getPeriodStart()) || today.equals(policy.getPeriodEnd())) {
            return Optional.empty();
        }
        return Optional.of(STARTS_TODAY);
    }

    /**
     * 이 정책이 <b>오늘 손볼</b> 상태인가 — 아니면 빈 값이다. 켜졌다는 소식은 {@link #startOf} 가 따로 본다.
     *
     * <p>사유가 겹칠 수 있어 순서가 곧 우선순위다. 끝나가는 것이 확인일자보다 급하고, 화면에 아예 안
     * 나가는 미검증이 그다음이다. 하나만 고르는 이유는 한 정책이 여러 줄로 뜨면 목록이 사람 눈에서
     * 흐려지기 때문이다.
     */
    public static Optional<PolicyStaleness> of(Policy policy, LocalDate today) {
        LocalDate end = policy.getPeriodEnd();
        if (end != null) {
            if (end.isEqual(today)) {
                return Optional.of(EXPIRES_TODAY);
            }
            if (end.isBefore(today)) {
                return Optional.of(EXPIRED);
            }
            if (isNoticeDay(end, today)) {
                return Optional.of(EXPIRING_SOON);
            }
        }
        if (!policy.isVerified()) {
            return Optional.of(UNVERIFIED);
        }
        if (isCheckStale(policy.getCheckedOn(), today)) {
            return Optional.of(STALE_CHECK);
        }
        return Optional.empty();
    }

    /**
     * 남은 날이 정해진 예고일과 <b>정확히</b> 같은가.
     *
     * <p>"14일 이하" 로 두면 만료까지 매일 울린다. 안 고치면 계속 오고, 며칠이면 아무도 안 본다 —
     * 그러면 알림이 없는 것과 같다. 정책 기간은 몇 달 단위로 움직이므로 매일 볼 이유도 없다.
     */
    private static boolean isNoticeDay(LocalDate end, LocalDate today) {
        long remaining = ChronoUnit.DAYS.between(today, end);
        for (int notice : NOTICE_DAYS_BEFORE) {
            if (remaining == notice) {
                return true;
            }
        }
        return false;
    }

    /**
     * 확인한 지 오래됐는가.
     *
     * <p><b>확인일자를 모르면 낡았다고 하지 않는다.</b> 이 컬럼이 생기기 전 행은 null 인데, 그건 "확인한
     * 적 없음" 이 아니라 "모른다" 다 — 모르는 것을 낡음으로 단정하면 첫 실행에서 전부 울린다.
     */
    private static boolean isCheckStale(LocalDate checkedOn, LocalDate today) {
        return checkedOn != null && ChronoUnit.DAYS.between(checkedOn, today) > STALE_CHECK_DAYS;
    }

    /** 이 사유가 어느 알림에 담기는가 — 날마다 보내는 예고·노출 소식과, 주 1회 묶는 방치 요약을 가른다. */
    public PolicyAlertKind kind() {
        return kind;
    }
}
