package com.offway.core.policy.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 정책 한 건의 <b>그 순간의 값</b>(#627) — 수정 전후를 견주고, 지운 뒤에도 무엇이었는지 말하려고 둔다.
 *
 * <h2>왜 엔티티를 그대로 쓰지 않나</h2>
 *
 * <p>엔티티는 변경 감지 아래에서 <b>제자리에서 바뀐다.</b> 수정 전에 붙잡아 둔 참조도 수정 뒤에는 새 값을
 * 보여 주므로, 비교하려면 값을 따로 떠 둬야 한다. 지운 뒤 알림을 보낼 때도 마찬가지다 — 커밋 뒤에는
 * 엔티티가 없다.
 *
 * <h2>왜 긴 글은 값을 싣지 않나</h2>
 *
 * <p>상세·대상·기간 메모는 수백 자라 전후를 다 실으면 알림이 문단이 된다. <b>바뀌었다는 사실</b>만 싣고,
 * 무엇으로 바뀌었는지는 백오피스에서 본다. 기간·검증·분류·주소처럼 짧고 화면을 직접 가르는 값은 전후를
 * 그대로 싣는다 — 그게 이 알림을 받는 이유다.
 */
public record PolicySnapshot(
        PolicyType type,
        String name,
        String benefitDetail,
        String targetAudience,
        LocalDate periodStart,
        LocalDate periodEnd,
        String periodNote,
        String applyUrl,
        boolean verified,
        LocalDate checkedOn,
        Set<Long> regionIds) {

    /** 기간이 비었을 때 사람이 읽을 말 — {@link Policy#isActiveOn} 이 null 을 상시로 읽는 것과 맞춘다. */
    private static final String OPEN_ENDED = "상시";

    public PolicySnapshot {
        Objects.requireNonNull(type, "정책 분류는 null 일 수 없습니다.");
        Objects.requireNonNull(name, "정책명은 null 일 수 없습니다.");
        regionIds = regionIds == null ? Set.of() : Set.copyOf(regionIds);
    }

    public static PolicySnapshot of(Policy policy) {
        return new PolicySnapshot(
                policy.getType(),
                policy.getName(),
                policy.getBenefitDetail(),
                policy.getTargetAudience(),
                policy.getPeriodStart(),
                policy.getPeriodEnd(),
                policy.getPeriodNote(),
                policy.getApplyUrl(),
                policy.isVerified(),
                policy.getCheckedOn(),
                policy.getRegionIds());
    }

    /** 사용자에게 뜰 뱃지 문구 — 분류가 소유한다. */
    public String badgeText() {
        return type.badgeText();
    }

    /** {@code 2026-04-07~2026-11-30} · 비면 {@value #OPEN_ENDED}. */
    public String period() {
        if (periodStart == null && periodEnd == null) {
            return OPEN_ENDED;
        }
        return "%s~%s".formatted(orOpen(periodStart), orOpen(periodEnd));
    }

    /**
     * 이 값에서 {@code after} 로 무엇이 바뀌었나 — 사람이 읽을 한 줄씩.
     *
     * <p><b>바뀐 것이 없으면 빈 목록</b>이다. 그때는 알림을 보내지 않는다 — 저장 버튼을 그냥 눌렀을 뿐인데
     * 채널이 울리면 정작 봐야 할 수정이 묻힌다.
     */
    public List<String> changesTo(PolicySnapshot after) {
        List<String> changes = new ArrayList<>();
        if (type != after.type) {
            changes.add("분류 %s → %s".formatted(badgeText(), after.badgeText()));
        }
        if (!name.equals(after.name)) {
            changes.add("이름 %s → %s".formatted(name, after.name));
        }
        if (!period().equals(after.period())) {
            changes.add("기간 %s → %s".formatted(period(), after.period()));
        }
        if (verified != after.verified) {
            changes.add("검증 %s → %s".formatted(verifiedLabel(verified), verifiedLabel(after.verified)));
        }
        if (!Objects.equals(checkedOn, after.checkedOn)) {
            changes.add("확인일 %s → %s".formatted(orNone(checkedOn), orNone(after.checkedOn)));
        }
        // 주소 값은 싣지 않는다 — 추가·삭제 알림과 같은 판단이다. 디스코드가 미리보기를 펼치고, 바뀐 값은
        // 백오피스에서 본다.
        if (!Objects.equals(applyUrl, after.applyUrl)) {
            changes.add("신청 주소 수정");
        }
        // 지역 이름까지 싣지 않는다 — 수십 곳을 고를 수 있어 알림이 길어진다. 몇 곳인지와 바뀐 사실이면 된다(#631).
        if (!regionIds.equals(after.regionIds)) {
            changes.add(regionIds.size() == after.regionIds.size()
                    ? "대상 지역 수정(%d곳)".formatted(after.regionIds.size())
                    : "대상 지역 %d곳 → %d곳".formatted(regionIds.size(), after.regionIds.size()));
        }
        if (!Objects.equals(benefitDetail, after.benefitDetail)) {
            changes.add("혜택 상세 수정");
        }
        if (!Objects.equals(targetAudience, after.targetAudience)) {
            changes.add("대상 수정");
        }
        if (!Objects.equals(periodNote, after.periodNote)) {
            changes.add("기간 메모 수정");
        }
        return List.copyOf(changes);
    }

    private static String orOpen(LocalDate date) {
        return date == null ? "" : date.toString();
    }

    private static String orNone(Object value) {
        return value == null ? "없음" : value.toString();
    }

    private static String verifiedLabel(boolean verified) {
        return verified ? "검증" : "미검증";
    }
}
