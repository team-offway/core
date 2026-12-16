package com.offway.core.policy.event;

import static com.offway.core.user.config.TestLogins.loginAsAdmin;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.offway.core.common.notification.Notifier;
import com.offway.core.policy.repository.PolicyJpaRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 백오피스에서 정책을 바꾸면 알림이 나가는가(#627).
 *
 * <h2>왜 통합으로 보나</h2>
 *
 * <p>값어치는 "이벤트가 발행된다" 가 아니라 <b>"어드민 API 를 부르면 알림이 나간다"</b> 다. 그 사이에 트랜잭션
 * 경계와 {@code AFTER_COMMIT} 이 있어, 409 로 롤백된 저장이 알림을 내지 않는다는 것은 여기서만 보인다.
 *
 * <p><b>{@code @Transactional} 을 일부러 안 붙인다</b> — 붙이면 커밋이 없어 리스너가 아예 안 돌고, 이 테스트가
 * 통째로 헛돈다. 그래서 만든 행은 본문에서 지운다.
 */
@SpringBootTest
@AutoConfigureMockMvc
class PolicyChangeAlertIntegrationTest {

    private static final String URL = "/api/v1/admin/policies";
    private static final String ONE_URL = URL + "/{id}";

    /**
     * 미검증으로 만든다 — 검증된 같은 분류가 기간이 겹치면 409 라, 다른 테스트가 남긴 데이터에 걸리지 않게 한다.
     * 분류도 시드에 없는 것을 고른다.
     */
    private static final String DRAFT_BODY =
            """
            { "type": "RURAL", "name": "알림 테스트용 농촌체험",
              "benefitDetail": "이 테스트가 만들고 지운다",
              "periodStart": "2027-01-01", "periodEnd": "2027-03-31",
              "verified": false }""";

    /** 위와 같되 기간만 바꾼 것 — 수정 알림이 그 한 줄만 싣는지 본다. */
    private static final String DRAFT_BODY_EXTENDED = DRAFT_BODY.replace("2027-03-31", "2027-06-30");

    /** 검증된 정책 — 같은 분류로 두 번 넣으면 기간이 겹쳐 409 다. */
    private static final String VERIFIED_BODY =
            """
            { "type": "LOCAL_TOURISM", "name": "알림 테스트용 로컬100",
              "periodStart": "2030-01-01", "periodEnd": "2030-12-31",
              "verified": true }""";

    /** 보낸 문구를 모으는 대체 구현 — 디스코드는 외부 경계라 실제로 부르지 않는다. */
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

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CapturingNotifier notifier;

    @Autowired
    private PolicyJpaRepository policyJpaRepository;

    private long create(String body) throws Exception {
        String response = mockMvc.perform(post(URL)
                        .with(loginAsAdmin(UUID.randomUUID()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return ((Number) JsonPath.read(response, "$.data.id")).longValue();
    }

    private void update(long id, String body) throws Exception {
        mockMvc.perform(patch(ONE_URL, id)
                        .with(loginAsAdmin(UUID.randomUUID()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());
    }

    @Test
    void 만들면_추가_알림이_한_통_나간다() throws Exception {
        notifier.drain();
        long id = create(DRAFT_BODY);
        try {
            List<String> sent = notifier.drain();

            assertEquals(1, sent.size(), "추가인데 알림이 안 나갔다: " + sent);
            assertTrue(sent.get(0).startsWith("🆕 혜택 추가됨 — 알림 테스트용 농촌체험"), sent.get(0));
            // 미검증으로 만들면 화면에 안 나간다 — 그 사실을 저장한 자리에서 알려 준다.
            assertTrue(sent.get(0).contains("미검증이라 노출 안 됨"), sent.get(0));
        } finally {
            policyJpaRepository.deleteById(id);
        }
    }

    @Test
    void 고치면_바뀐_항목만_싣는다() throws Exception {
        long id = create(DRAFT_BODY);
        try {
            notifier.drain();

            update(id, DRAFT_BODY_EXTENDED);

            List<String> sent = notifier.drain();
            assertEquals(1, sent.size(), sent.toString());
            assertTrue(sent.get(0).startsWith("✏️ 혜택 수정됨"), sent.get(0));
            assertTrue(sent.get(0).contains("· 기간 2027-01-01~2027-03-31 → 2027-01-01~2027-06-30"), sent.get(0));
            assertEquals(1, sent.get(0).lines().filter(line -> line.startsWith("· ")).count(),
                    "기간만 바꿨는데 다른 항목도 바뀌었다고 한다: " + sent.get(0));
        } finally {
            policyJpaRepository.deleteById(id);
        }
    }

    /** 저장만 다시 누른 것으로 채널이 울리면 정작 봐야 할 수정이 묻힌다. */
    @Test
    void 아무것도_안_바꾸고_저장하면_알리지_않는다() throws Exception {
        long id = create(DRAFT_BODY);
        try {
            notifier.drain();

            update(id, DRAFT_BODY);

            assertTrue(notifier.drain().isEmpty(), "바뀐 것이 없는데 수정 알림이 나갔다");
        } finally {
            policyJpaRepository.deleteById(id);
        }
    }

    @Test
    void 지우면_무엇이었는지_삭제_알림이_나간다() throws Exception {
        long id = create(DRAFT_BODY);
        notifier.drain();

        mockMvc.perform(delete(ONE_URL, id).with(loginAsAdmin(UUID.randomUUID()))).andExpect(status().isOk());

        List<String> sent = notifier.drain();
        assertEquals(1, sent.size(), sent.toString());
        assertTrue(sent.get(0).startsWith("🗑️ 혜택 삭제됨 — 알림 테스트용 농촌체험"), sent.get(0));
        assertTrue(sent.get(0).contains("마지막 기간 2027-01-01~2027-03-31"), sent.get(0));
    }

    /**
     * <b>롤백된 저장은 알리지 않는다.</b> 같은 분류가 같은 기간에 이미 노출되면 409 로 롤백되는데, 알림이
     * 커밋 전에 나가면 없는 정책을 "추가됨" 이라고 말하게 된다. {@code AFTER_COMMIT} 이 그것을 막는지 본다.
     */
    @Test
    void 겹쳐서_거절된_저장은_알리지_않는다() throws Exception {
        long first = create(VERIFIED_BODY);
        try {
            notifier.drain();

            mockMvc.perform(post(URL)
                            .with(loginAsAdmin(UUID.randomUUID()))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(VERIFIED_BODY))
                    .andExpect(status().isConflict());

            assertTrue(notifier.drain().isEmpty(), "거절된 저장인데 추가 알림이 나갔다");
        } finally {
            policyJpaRepository.deleteById(first);
        }
    }
}
