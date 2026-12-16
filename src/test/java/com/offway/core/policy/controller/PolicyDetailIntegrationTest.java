package com.offway.core.policy.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.offway.core.policy.domain.Policy;
import com.offway.core.policy.domain.PolicyType;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@WithMockUser
// 정책을 직접 심으므로 롤백이 필요하다.
@org.springframework.transaction.annotation.Transactional
class PolicyDetailIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private com.offway.core.policy.repository.PolicyRepository policyRepository;

    @Test
    void 반값여행_상세는_지금_신청_가능한_지역만_반환한다() throws Exception {
        // 예전에는 89곳을 돌려줬다. 실제 대상만 돌려줘야 그 목록을 보고 계획한 사용자가 사전 신청
        // 단계에서 대상이 아님을 알게 되는 일이 없다(#217).
        //
        // 16곳으로 시작해 25곳이 됐고(#345), 연말에는 신청을 받는 3곳만 남았다(#627). 마감된 곳을 남기면
        // 거짓 뱃지, 새 곳을 못 따라가면 거짓 음성이다. 이 숫자가 틀어지면 시드가 공고와 어긋난 것이다.
        mockMvc.perform(get("/api/v1/policies/{id}", 1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.data.id").value(1))
                .andExpect(jsonPath("$.data.type").value("REGIONAL_VOUCHER"))
                .andExpect(jsonPath("$.data.badgeText").value("여행경비 50% 환급"))
                .andExpect(jsonPath("$.data.period.start").value("2026-04-07"))
                .andExpect(jsonPath("$.data.period.end").value("2026-11-30"))
                .andExpect(jsonPath("$.data.regions.length()").value(3))
                .andExpect(jsonPath("$.data.regions[?(@.name == '강진군 · 전남광주통합특별시')]", hasSize(1)))
                // 마감된 지역은 빠졌다 — 남아 있으면 마감된 곳에 환급 뱃지가 뜬다.
                .andExpect(jsonPath("$.data.regions[?(@.name == '완도군 · 전남광주통합특별시')]", hasSize(0)))
                .andExpect(jsonPath("$.data.regions[?(@.name == '가평군 · 경기도')]", hasSize(0)));
    }

    @Test
    void 지자체별로_기간이_다르면_문구로_알린다() throws Exception {
        // 날짜만으로 다 말할 수 없는 정책이다. 그렇다고 날짜를 비우면 만료가 안 걸리므로(isActiveOn 에서
        // null 은 "상시"), 바깥 경계는 날짜로 두고 사정은 문구로 내린다(#217).
        mockMvc.perform(get("/api/v1/policies/{id}", 1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.periodNote").value(containsString("지자체별")));
    }

    @Test
    void 못_쓰는_숙소_유형은_혜택_설명에_실린다() throws Exception {
        // 기간 문구가 아니라 혜택 설명에 둔다 — 제외 유형은 언제 쓰느냐와 무관하다.
        // 이걸 안 알려주면 사용자가 캠핑장·외국인도시민박을 예약하고 쿠폰이 안 먹는 것을 그때 안다.
        mockMvc.perform(get("/api/v1/policies/{id}", 2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.benefitDetail").value(containsString("외국인도시민박업 제외")))
                .andExpect(jsonPath("$.data.periodNote").value(containsString("선착순")));
    }

    @Test
    void 숙박세일페스타_상세는_비수도권_85곳을_반환한다() throws Exception {
        mockMvc.perform(get("/api/v1/policies/{id}", 2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.type").value("STAY_FESTA"))
                .andExpect(jsonPath("$.data.regions.length()").value(85))
                .andExpect(jsonPath("$.data.regions[?(@.name == '가평군 · 경기도')]", hasSize(0)));
    }

    /**
     * 미검증 정책은 상세로도 안 열린다.
     *
     * <p><b>정책을 이 테스트가 직접 심는다.</b> 예전에는 시드 3번(디지털관광주민증)이 미검증이라 그
     * id 를 박아 썼는데, 대상 명단을 확보해 검증으로 올라가면서(#498) 그 전제가 사라졌다. 시드가
     * 무엇을 담고 있는지에 기대면 시드가 바뀔 때마다 여기가 깨진다.
     */
    @Test
    void 미검증_정책은_숨겨져_404() throws Exception {
        Long id = policyRepository.save(Policy.builder()
                .type(PolicyType.WORKER_VACATION)
                .name("아직 확인 못 한 혜택")
                .benefitDetail("상세 미확정")
                .targetAudience("전 국민")
                .verified(false)
                .checkedOn(LocalDate.of(2026, 9, 7))
                .build()).getId();

        mockMvc.perform(get("/api/v1/policies/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("POLICY-001"))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void 없는_정책은_404() throws Exception {
        mockMvc.perform(get("/api/v1/policies/{id}", 999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("POLICY-001"));
    }
}
