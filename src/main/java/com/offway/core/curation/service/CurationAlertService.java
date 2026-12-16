package com.offway.core.curation.service;

import com.offway.core.common.notification.Notifier;
import com.offway.core.curation.domain.CuratedLinkAlert;
import com.offway.core.curation.domain.CuratedLinkAlertKind;
import com.offway.core.curation.repository.CuratedLinkRepository;
import java.time.LocalDate;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * 기간이 있는 배너를 팀에게 알린다(#627) — 정책 점검({@code PolicyAlertService})과 같은 박자다.
 *
 * <ul>
 *   <li><b>매일</b>: 일주일 뒤·오늘 끝나는 배너, 오늘부터 보이는 배너. 정해진 날 하루에만 걸린다
 *   <li><b>주 1회</b>: 기간이 지났는데 게시가 켜진 배너. 끌 때까지 계속 걸리므로 묶는다
 * </ul>
 *
 * <p><b>보낼 것이 없는 날은 보내지 않는다.</b> 지금 배너는 대부분 상시라 대개 조용하다 — 그것이 정상이다.
 *
 * <p>정책 알림보다 몇 분 늦게 돈다. 같은 시각에 두 통이 겹치면 채널에서 어느 쪽 이야기인지 섞여 읽힌다.
 * 외부 API 는 부르지 않는다 — 날짜 비교 뒤 웹훅 하나다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CurationAlertService {

    private static final ZoneId SERVICE_ZONE = ZoneId.of("Asia/Seoul");

    /** 매일 9시 10분 — 정책 예고(9시 5분) 뒤. */
    private static final String DAILY_CRON = "0 10 9 * * *";

    /** 월요일 9시 20분 — 정책 방치 요약(9시 15분) 뒤. */
    private static final String WEEKLY_CRON = "0 20 9 * * MON";

    private final CuratedLinkRepository curatedLinkRepository;
    private final Notifier notifier;

    @Scheduled(cron = DAILY_CRON, zone = "Asia/Seoul")
    public void notifyDaily() {
        send(CuratedLinkAlertKind.ENDING);
        send(CuratedLinkAlertKind.START);
    }

    @Scheduled(cron = WEEKLY_CRON, zone = "Asia/Seoul")
    public void notifyNeglected() {
        send(CuratedLinkAlertKind.NEGLECT);
    }

    /**
     * 오늘 걸리는 배너를 모아 한 통으로 보낸다.
     *
     * <p><b>게시된 것만 읽는다.</b> 꺼진 배너는 사용자에게 안 나가므로 끝나든 말든 알릴 이유가 없다.
     * {@code @Transactional} 을 붙이지 않는 이유는 정책 쪽과 같다 — 같은 빈 안에서 불러 프록시를 안 타고,
     * 조회 한 번이라 Spring Data 의 트랜잭션으로 충분하다.
     */
    void send(CuratedLinkAlertKind kind) {
        LocalDate today = LocalDate.now(SERVICE_ZONE);
        CuratedLinkAlert.of(kind, curatedLinkRepository.findAllPublished(), today)
                .ifPresentOrElse(
                        alert -> {
                            notifier.send(alert.message());
                            log.info("배너 점검 알림 — {} {}건", kind.title(), alert.lines().size());
                        },
                        () -> log.debug("배너 점검 — {} 없음", kind.title()));
    }
}
