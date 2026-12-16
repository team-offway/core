package com.offway.core.curation.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.offway.core.common.notification.Notifier;
import com.offway.core.curation.domain.CuratedLink;
import com.offway.core.curation.domain.CuratedLinkAlertKind;
import com.offway.core.curation.domain.CuratedLinkNotice;
import com.offway.core.curation.domain.Surface;
import com.offway.core.curation.repository.CuratedLinkJpaRepository;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * 저장소부터 발송까지의 배선(#627). 언제 알릴지는 {@code CuratedLinkNoticeTest} 가 망라하고, 여기서는 <b>실제
 * 배너를 읽어 알림까지 이어지는가</b>만 본다.
 *
 * <p>시드 배너는 전부 상시라 알릴 것이 없다 — 그래서 이 테스트가 <b>걸리는 배너를 직접 만든다.</b> 시드 상태에
 * 기대면 언젠가 그게 바뀌어 단언이 무너진다(정책 쪽 #612 에서 실제로 그랬다). {@code @Transactional} 이 아니라
 * 본문에서 지운다.
 */
@SpringBootTest
class CurationAlertIntegrationTest {

    private static final ZoneId SERVICE_ZONE = ZoneId.of("Asia/Seoul");

    @Autowired
    private CurationAlertService curationAlertService;

    @Autowired
    private CuratedLinkJpaRepository curatedLinkJpaRepository;

    @Autowired
    private CapturingNotifier notifier;

    @Test
    void 일주일_뒤에_끝나는_게시_배너가_있으면_예고가_한_통_나간다() {
        LocalDate today = LocalDate.now(SERVICE_ZONE);
        CuratedLink ending = curatedLinkJpaRepository.save(CuratedLink.builder()
                .title("알림 테스트용 배너")
                .chipText("곧 끝남")
                .linkUrl("https://ilovegohyang.go.kr")
                .endsOn(today.plusDays(CuratedLinkNotice.NOTICE_DAYS_BEFORE))
                .surfaces(Set.of(Surface.HOME))
                .published(true)
                .build());
        try {
            notifier.drain();

            curationAlertService.send(CuratedLinkAlertKind.ENDING);

            List<String> sent = notifier.drain();
            assertEquals(1, sent.size(), "걸리는 배너가 있으면 한 통은 나가야 한다: " + sent);
            assertTrue(sent.get(0).startsWith("⏰ 배너 종료 예고"), sent.get(0));
            assertTrue(sent.get(0).contains("알림 테스트용 배너"), sent.get(0));
        } finally {
            curatedLinkJpaRepository.deleteById(ending.getId());
        }
    }

    /** 외부(디스코드) 경계 stub — 무엇을 보냈는지 기억한다. */
    static class CapturingNotifier implements Notifier {

        private final List<String> sent = new CopyOnWriteArrayList<>();

        @Override
        public void send(String message) {
            sent.add(message);
        }

        List<String> drain() {
            List<String> copy = new ArrayList<>(sent);
            sent.clear();
            return copy;
        }
    }

    @TestConfiguration
    static class StubConfig {

        @Bean
        @Primary
        CapturingNotifier capturingNotifier() {
            return new CapturingNotifier();
        }
    }
}
