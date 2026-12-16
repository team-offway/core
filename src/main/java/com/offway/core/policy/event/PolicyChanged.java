package com.offway.core.policy.event;

import com.offway.core.policy.domain.PolicySnapshot;
import com.offway.core.policy.domain.PolicyVisibility;
import java.util.List;
import java.util.Objects;

/**
 * 백오피스에서 정책이 바뀌었다(#627) — <b>추가·수정·삭제</b> 셋이 닫힌 집합이다.
 *
 * <h2>왜 알리나</h2>
 *
 * <p>정책은 뱃지로 사용자에게 바로 나간다. 그런데 누가 무엇을 바꿨는지는 백오피스를 열어 봐야만 안다 —
 * 기간을 잘못 적거나 검증을 깜빡해도 채널에는 아무 흔적이 없다. 큐레이션 링크 추가 알림(#613)과 같은
 * 자리지만, 정책은 <b>수정과 삭제도</b> 화면을 직접 바꾸므로 셋 다 알린다.
 *
 * <h2>왜 문구를 여기 두나</h2>
 *
 * <p>무엇을 실을지는 사건마다 다르다 — 추가는 지금 보이는지, 수정은 무엇이 바뀌었는지, 삭제는 무엇이었는지.
 * 그 판단을 사건이 들고 있어야 리스너가 종류별로 분기하지 않는다.
 *
 * <h2>무엇을 싣지 않나</h2>
 *
 * <p>고친 사람의 이름을 싣지 않는다 — 감사 컬럼({@code updated_by})에 이미 있고, 채널에 사람 이름이 쌓일
 * 이유가 없다(#613 과 같은 판단). 신청 주소도 추가 알림에는 싣지 않는다 — 디스코드가 미리보기를 펼쳐
 * 채널이 지저분해진다. 수정에서 주소가 바뀐 경우만 바뀐 값으로 싣는다.
 */
public sealed interface PolicyChanged {

    /**
     * 디스코드로 나갈 문구.
     *
     * @param consoleUrl 백오피스 주소 — 받은 사람이 바로 열 자리
     */
    String message(String consoleUrl);

    /**
     * 새 정책.
     *
     * @param policy 저장된 값
     * @param visibility 저장한 날 기준으로 사용자 화면에 뜨는가
     */
    record Added(PolicySnapshot policy, PolicyVisibility visibility) implements PolicyChanged {

        public Added {
            Objects.requireNonNull(policy, "정책은 null 일 수 없습니다.");
            Objects.requireNonNull(visibility, "노출 상태는 null 일 수 없습니다.");
        }

        @Override
        public String message(String consoleUrl) {
            return """
                    🆕 혜택 추가됨 — %s [%s]
                    기간 %s · %s
                    백오피스 → %s"""
                    .formatted(policy.name(), policy.badgeText(), policy.period(), visibility.label(), consoleUrl);
        }
    }

    /**
     * 고친 정책. <b>바뀐 것이 있을 때만</b> 만든다 — 저장만 다시 눌렀는데 채널이 울리면 정작 봐야 할 수정이
     * 묻힌다.
     *
     * @param name 고친 뒤의 이름 — 목록에서 찾을 단서다
     * @param changes 바뀐 항목, 한 줄씩
     * @param visibility 고친 뒤 사용자 화면에 뜨는가
     */
    record Updated(String name, List<String> changes, PolicyVisibility visibility) implements PolicyChanged {

        public Updated {
            Objects.requireNonNull(name, "정책명은 null 일 수 없습니다.");
            Objects.requireNonNull(visibility, "노출 상태는 null 일 수 없습니다.");
            changes = List.copyOf(changes);
            if (changes.isEmpty()) {
                throw new IllegalArgumentException("바뀐 것이 없으면 수정 알림을 만들지 않습니다.");
            }
        }

        @Override
        public String message(String consoleUrl) {
            return """
                    ✏️ 혜택 수정됨 — %s
                    %s
                    지금 상태: %s · 백오피스 → %s"""
                    .formatted(name, String.join("\n", changes.stream().map(change -> "· " + change).toList()),
                            visibility.label(), consoleUrl);
        }
    }

    /**
     * 지운 정책. 커밋 뒤에는 엔티티가 없으므로 지우기 전 값을 실어 둔다.
     *
     * @param policy 지우기 직전의 값
     */
    record Deleted(PolicySnapshot policy) implements PolicyChanged {

        public Deleted {
            Objects.requireNonNull(policy, "정책은 null 일 수 없습니다.");
        }

        @Override
        public String message(String consoleUrl) {
            return """
                    🗑️ 혜택 삭제됨 — %s [%s]
                    마지막 기간 %s · 백오피스 → %s"""
                    .formatted(policy.name(), policy.badgeText(), policy.period(), consoleUrl);
        }
    }
}
