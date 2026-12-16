package com.offway.core.policy.event;

import com.offway.core.common.notification.Notifier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 백오피스에서 정책이 바뀌면 팀에게 알린다(#627).
 *
 * <h2>커밋 뒤에 보낸다</h2>
 *
 * <p>{@link TransactionPhase#AFTER_COMMIT} 이다. 롤백된 저장을 알리면 없는 변경을 보라는 말이 되고 — 중복
 * 기간 409 가 실제로 롤백을 일으킨다 — 트랜잭션 안에서 외부를 부르면 read-timeout 동안 DB 커넥션을 잡는다
 * (`persistence-convention`). 가입 알림(#610)·큐레이션 추가 알림(#613)과 같은 방식이다.
 *
 * <h2>실패해도 저장을 막지 않는다</h2>
 *
 * <p>{@code Notifier} 가 예외를 안 던지는 것이 계약이지만 한 번 더 받는다 — 왜 못 보냈는지가 로그에 남아야
 * 한다. 알림은 관측이지 기능이 아니다.
 */
@Slf4j
@Component
public class PolicyChangeAlertOnPolicyChanged {

    private final Notifier notifier;

    /** 백오피스 주소 — 큐레이션 알림과 같은 설정을 읽는다. 기본값이 운영 주소인 이유도 같다. */
    private final String consoleUrl;

    public PolicyChangeAlertOnPolicyChanged(
            Notifier notifier,
            @Value("${offway.admin.console-url:https://api.offway.cloud/admin/}") String consoleUrl) {
        this.notifier = notifier;
        this.consoleUrl = consoleUrl;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(PolicyChanged event) {
        try {
            notifier.send(event.message(consoleUrl));
        } catch (RuntimeException e) {
            log.warn("정책 변경 알림 실패 종류={} cause={}",
                    event.getClass().getSimpleName(), e.getClass().getSimpleName());
        }
    }
}
