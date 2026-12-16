package com.offway.core.policy.controller;

import static com.offway.core.user.config.TestLogins.loginAsAdmin;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.offway.core.policy.domain.PolicyType;
import com.offway.core.policy.service.PolicyService;
import com.offway.core.region.domain.Region;
import com.offway.core.region.repository.RegionRepository;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/**
 * 백오피스에서 지역을 직접 골라 넣는 혜택(#631).
 *
 * <p>잠그는 것은 셋이다 — <b>고른 지역에만 뜨는 것</b>(89곳 후보 전부에 뜨면 이 기능의 뜻이 없다),
 * <b>안 고르거나 못 고를 지역을 고르면 400 인 것</b>, 그리고 <b>지역이 다르면 같은 분류여도 함께 켜지는 것</b>.
 * 판정 규칙의 분기는 {@code PolicyTest} 가 망라한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LocalEventPolicyIntegrationTest {

    private static final String URL = "/api/v1/admin/policies";

    /** 두 정책의 기간이 모두 유효한 날. */
    private static final LocalDate DURING = LocalDate.of(2030, 1, 15);

    /** 시드에 없는 지역 id — 인구감소지역 89곳 밖이다. */
    private static final long UNKNOWN_REGION_ID = 999_999L;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RegionRepository regionRepository;

    @Autowired
    private PolicyService policyService;

    private long regionId(String sigungu) {
        return regionRepository.findAll().stream()
                .filter(region -> sigungu.equals(region.getSigungu()))
                .map(Region::getId)
                .findFirst()
                .orElseThrow(() -> new AssertionError("지역 시드에 없습니다: " + sigungu));
    }

    private static String body(String name, String regionIds) {
        return """
                { "type": "LOCAL_EVENT", "name": "%s",
                  "periodStart": "2030-01-01", "periodEnd": "2030-01-31",
                  "verified": true, "regionIds": %s }""".formatted(name, regionIds);
    }

    private ResultActions create(String body) throws Exception {
        return mockMvc.perform(post(URL)
                .with(loginAsAdmin(UUID.randomUUID()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private boolean matched(long regionId, String name) {
        return policyService.matchForRegion(regionId, DURING).stream()
                .anyMatch(policy -> policy.getType() == PolicyType.LOCAL_EVENT && name.equals(policy.getName()));
    }

    @Test
    void 고른_지역에만_뜬다() throws Exception {
        long hwacheon = regionId("화천군");
        long gangjin = regionId("강진군");

        create(body("화천산천어축제 상품권 환원", "[%d]".formatted(hwacheon)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.data.badgeText").value(PolicyType.LOCAL_EVENT.badgeText()))
                .andExpect(jsonPath("$.data.regionIds[0]").value(hwacheon));

        assertTrue(matched(hwacheon, "화천산천어축제 상품권 환원"), "고른 화천에 안 떴다");
        // 강진도 인구감소지역 태그가 있다. 후보 전부에 뜨면 지역을 고르는 뜻이 없다.
        assertFalse(matched(gangjin, "화천산천어축제 상품권 환원"), "고르지 않은 강진에 떴다");
    }

    @Test
    void 지역을_안_고르면_400() throws Exception {
        create(body("지역 없음", "[]"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("POLICY-006"))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void 인구감소지역_밖을_고르면_400() throws Exception {
        create(body("없는 지역", "[%d, %d]".formatted(regionId("화천군"), UNKNOWN_REGION_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("POLICY-007"));
    }

    /** 빈 칸(null)이 섞인 요청도 서버 오류가 아니라 같은 400 이다 — 비교 중에 NPE 로 500 이 나던 자리다. */
    @Test
    void 지역에_빈_값이_섞이면_400() throws Exception {
        create(body("빈 값", "[%d, null]".formatted(regionId("화천군"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("POLICY-007"));
    }

    /** 뱃지가 둘 뜨는 것은 같은 지역일 때뿐이다 — 화천 축제와 태백 지원은 함께 켜져도 된다. */
    @Test
    void 지역이_다르면_같은_분류여도_함께_켜진다() throws Exception {
        create(body("화천 행사", "[%d]".formatted(regionId("화천군")))).andExpect(status().isCreated());

        create(body("태백 행사", "[%d]".formatted(regionId("태백시")))).andExpect(status().isCreated());
    }

    @Test
    void 지역이_겹치면_같은_기간에_둘은_못_켠다() throws Exception {
        long hwacheon = regionId("화천군");
        create(body("화천 행사", "[%d]".formatted(hwacheon))).andExpect(status().isCreated());

        create(body("화천·태백 행사", "[%d, %d]".formatted(hwacheon, regionId("태백시"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("POLICY-004"));
    }

    /** 지역을 바꿔 저장하면 매칭도 따라간다 — 고른 값이 응답에만 남고 매칭에 안 닿으면 화면이 거짓말을 한다. */
    @Test
    void 지역을_바꾸면_뜨는_곳도_바뀐다() throws Exception {
        long hwacheon = regionId("화천군");
        long taebaek = regionId("태백시");
        String created = create(body("옮기는 행사", "[%d]".formatted(hwacheon)))
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(created, "$.data.id")).longValue();

        mockMvc.perform(patch(URL + "/{id}", id)
                        .with(loginAsAdmin(UUID.randomUUID()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("옮기는 행사", "[%d]".formatted(taebaek))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.regionIds[0]").value(taebaek));

        assertTrue(matched(taebaek, "옮기는 행사"));
        assertFalse(matched(hwacheon, "옮기는 행사"));
    }
}
