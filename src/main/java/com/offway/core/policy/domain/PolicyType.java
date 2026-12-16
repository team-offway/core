package com.offway.core.policy.domain;

import com.offway.core.region.domain.RegionTagType;
import java.util.Optional;

/**
 * 여행 지원 혜택 분류 — <b>이 enum 이 분류의 정본이다</b>. 각 상수가 <b>뱃지 문구</b>와 <b>매칭 대상 지역
 * 태그</b>를 보유한다(다형성으로 분기 제거).
 *
 * <p><b>개수를 이름에 박지 않는다.</b> 예전 문구는 "7대 여행 지원 혜택" 이었는데, 그 숫자는 상수를 하나
 * 더하거나 빼는 순간 거짓이 된다. 실제 정책 건수는 백오피스에서 계속 늘고 줄어 더 그렇다 — 지금 몇
 * 개인지 알고 싶으면 문서가 아니라 이 enum 을 본다.
 *
 * <p><b>대상 태그는 프로그램마다 다르다.</b> 예전에는 전부 {@link RegionTagType#POPULATION_DECLINE}(89) 을 봤는데,
 * 실제 모수가 프로그램마다 달라 안 되는 지역에 뱃지가 나갔다 — 반값여행은 16곳뿐인데 89곳에 붙어 73곳이 거짓이었다.
 * 참여 지자체를 확보한 정책부터 전용 태그로 좁힌다(#217).
 *
 * <p>확인된 모수: 반값여행 3 · 숙박세일페스타 85 · 디지털관광주민증 52 · 지역사랑 철도여행 47 · 근로자휴가지원 전국.
 * <b>89 에서 빼고 더해 추정하지 않는다</b> — 프로그램마다 기준이 다르다.
 */
public enum PolicyType {

    /**
     * 디지털관광주민증 — 참여 지자체 가맹점 할인. 발급·이용 무료.
     *
     * <p><b>대상은 52곳이다</b>(#498). 89곳 전부가 아니라, 참여하지 않는 37곳에서는 발급받아도 쓸 데가
     * 없다. 공식 페이지가 참여 지역을 지도로만 보여줘 명단 확보가 늦었고 그동안 {@code verified=FALSE}
     * 로 눌러 두었다 — 거짓 뱃지 대신 아무것도 안 내보내는 쪽을 골랐다(#217).
     */
    DIGITAL_TOURIST_CARD("디지털관광주민증", RegionTagType.DIGITAL_TOURIST_CARD, null),

    /** 지역사랑 휴가지원(반값여행) — 여행경비 50% 환급. 2026 상반기 시범사업 16곳. */
    REGIONAL_VOUCHER("여행경비 50% 환급", RegionTagType.REGIONAL_VOUCHER, null),

    /** 숙박세일페스타 — 숙박 할인. 비수도권 인구감소지역 85곳. */
    STAY_FESTA("숙박 할인", RegionTagType.STAY_FESTA, BenefitScope.LODGING),

    /** 근로자 휴가지원 — 휴가비 지원. */
    WORKER_VACATION("근로자 휴가비 지원", RegionTagType.POPULATION_DECLINE, null),

    /**
     * 코레일 지역사랑 철도여행 — 협약 인구감소지역으로 가는 열차 운임 50%(#627).
     *
     * <p>전용 자유여행상품을 코레일톡에서 사고, 지정 관광지에서 QR 로 방문 인증하면 운임 절반을 할인쿠폰으로
     * 돌려받는다. 대상은 협약 지자체뿐이라 89곳이 아니라 전용 태그를 본다.
     */
    RAIL_DISCOUNT("열차 운임 50%", RegionTagType.REGIONAL_RAIL_TRAVEL, null),

    /** 로컬100·관광두레 — 로컬 여행 콘텐츠. */
    LOCAL_TOURISM("로컬100·관광두레", RegionTagType.POPULATION_DECLINE, null),

    /** 농촌체험·치유관광. */
    RURAL("농촌체험·치유관광", RegionTagType.POPULATION_DECLINE, null),

    /** 동해선 관광패스 — 숙박·카페·체험을 묶은 자유여행 패키지 할인(경북·강원 동해안). */
    DONGHAE_RAIL_PASS("여행패키지 최대 50%", RegionTagType.DONGHAE_RAIL_PASS, null),

    /** 강원 해양치유·요트체험 할인 — 레저 상품에만 붙는다. */
    GANGWON_MARINE_HEALING("해양치유·요트 50%", RegionTagType.GANGWON_MARINE_HEALING, null),

    /** 충남 트래블 페스타 — 숙박 추가 할인. 다른 쿠폰과 중복된다. */
    CHUNGNAM_TRAVEL_FESTA("숙박 추가할인", RegionTagType.CHUNGNAM_TRAVEL_FESTA, BenefitScope.LODGING),

    /** 반하다! 경북 — 열차운임과 역사매장이용권을 묶은 상품의 결제액 환급. */
    GYEONGBUK_RAIL_REFUND("경북여행 50% 환급", RegionTagType.GYEONGBUK_RAIL_REFUND, null),

    /**
     * 지자체 혜택·행사 — <b>대상 지역을 정책마다 백오피스에서 고른다</b>(#631).
     *
     * <p>다른 분류는 대상 지역을 분류가 정해, 지자체 하나가 여는 혜택(화천산천어축제 상품권 환원, 태백 체류
     * 지원 등)을 넣으려면 매번 분류·태그·시드를 더하는 PR 이 필요했다. 그런 행사는 몇 주 열렸다 닫혀 PR 속도로는
     * 못 따라간다. 이 분류는 저장할 때 지역을 함께 받는다.
     *
     * <p>여기 적힌 태그는 대상이 아니라 <b>고를 수 있는 후보</b>다 — 인구감소지역 89곳 밖은 고를 수 없다.
     */
    LOCAL_EVENT("지자체 혜택", RegionTagType.POPULATION_DECLINE, null, RegionSelection.PER_POLICY);

    private final String badgeText;
    private final RegionTagType targetTag;
    private final BenefitScope targetScope;
    private final RegionSelection regionSelection;

    PolicyType(String badgeText, RegionTagType targetTag, BenefitScope targetScope) {
        this(badgeText, targetTag, targetScope, RegionSelection.BY_TYPE);
    }

    PolicyType(String badgeText, RegionTagType targetTag, BenefitScope targetScope, RegionSelection regionSelection) {
        this.badgeText = badgeText;
        this.targetTag = targetTag;
        this.targetScope = targetScope;
        this.regionSelection = regionSelection;
    }

    /** 대상 지역을 누가 정하는가. */
    public enum RegionSelection {
        /** 분류의 태그가 정한다 — 그 태그가 붙은 지역 전부. */
        BY_TYPE,
        /** 정책마다 백오피스에서 고른다 — 분류의 태그는 고를 수 있는 후보다. */
        PER_POLICY
    }

    /** 대상 지역을 정책마다 고르는 분류인가(#631). */
    public boolean picksRegions() {
        return regionSelection == RegionSelection.PER_POLICY;
    }

    /** 지역 카드·코스에 노출하는 짧은 뱃지 문구. */
    public String badgeText() {
        return badgeText;
    }

    /**
     * 이 혜택이 적용되는 지역을 가려내는 태그. {@link #picksRegions()} 인 분류에서는 대상이 아니라
     * <b>고를 수 있는 후보</b>를 가려낸다.
     */
    public RegionTagType targetTag() {
        return targetTag;
    }

    /**
     * 이 혜택을 쓸 수 있는 자리 — <b>단정할 수 있을 때만</b> 있다(#140).
     *
     * <p>대부분은 비어 있다. 프로그램 약관을 봐야 "이 장소에서 쓸 수 있나" 를 알 수 있는데, 우리에겐 그
     * 데이터가 없다. 예를 들어 지자체 바우처는 <b>가맹점 목록</b>이 있어야 하고, 디지털관광주민증은
     * 제휴처마다 다르다. 근거 없이 배지를 붙이면 <b>사용자가 못 받는 할인을 기대하고 간다</b> —
     * 안 붙이는 것보다 나쁘다.
     *
     * <p>지역 단위 혜택은 그대로 코스 {@code benefits} 로 나간다. 여기서 비어 있다고 혜택이 없는 게 아니다.
     */
    public Optional<BenefitScope> targetScope() {
        return Optional.ofNullable(targetScope);
    }
}
