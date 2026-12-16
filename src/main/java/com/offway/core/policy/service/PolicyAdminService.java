package com.offway.core.policy.service;

import com.offway.core.policy.domain.Policy;
import com.offway.core.policy.domain.PolicyException;
import com.offway.core.policy.domain.PolicySnapshot;
import com.offway.core.policy.domain.PolicyType;
import com.offway.core.policy.event.PolicyChanged;
import com.offway.core.policy.repository.PolicyRepository;
import com.offway.core.policy.service.dto.PolicyCommand;
import com.offway.core.policy.service.dto.PolicyScope;
import com.offway.core.region.domain.Region;
import com.offway.core.region.domain.RegionTagType;
import com.offway.core.region.service.RegionQuery;
import com.offway.core.user.service.AdminAccountService;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 백오피스의 정책 CRUD(#344).
 *
 * <p>앱 조회({@link PolicyService})와 나눠 둔다. {@code CurationAdminService} 와 같은 이유다 — 두 경로는
 * <b>보는 대상이 다르다.</b> 앱은 검증되고 기간 안인 것만, 어드민은 미검증과 지난 것까지 전부다. 한
 * 서비스에 두면 "거르는가" 를 인자로 받게 되고, 그 인자를 잘못 넘긴 하루만큼 미검증 정책이 앱에 나간다.
 *
 * <h2>여기가 seed SQL 을 대신한다</h2>
 *
 * <p>{@code R__seed_policies.sql} 이 하던 일이 이 클래스로 옮겨 왔다. 그 파일은 <b>전량 삭제 후
 * 재적재</b>였는데, 어드민이 값을 고칠 수 있게 된 순간 그것이 편집분을 통째로 날리는 폭탄이 된다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PolicyAdminService {

    /**
     * 지운 행이 없다 — <b>없던 것을 지우라는 요청</b>이다.
     *
     * <p>숫자 {@code 0} 자체는 자명하지만, 이 비교가 답하는 질문("있었나")은 자명하지 않다. 이름을 붙여
     * 삭제 계약이 코드에 남게 한다.
     */
    private static final int NO_ROWS_DELETED = 0;

    /** 정책 기간도, "오늘 보이는가" 의 오늘도 한국 기준이다. */
    private static final ZoneId SERVICE_ZONE = ZoneId.of("Asia/Seoul");

    private final PolicyRepository policyRepository;
    private final AdminAccountService adminAccountService;
    private final RegionQuery regionQuery;

    /**
     * 변경 사실을 알리는 통로(#627) — <b>이 서비스가 알림을 직접 보내지 않는다.</b>
     *
     * <p>{@code Notifier} 를 들면 어드민 서비스가 통보 책임을 떠안고 알림이 트랜잭션 안에서 나간다. 이벤트로
     * 던지면 리스너가 커밋 뒤에 받아, 409 로 롤백된 저장은 알리지 않는다 — 큐레이션(#613)과 같은 방식이다.
     */
    private final ApplicationEventPublisher eventPublisher;

    /**
     * 분류마다 <b>어느 지역에 뜨는지</b>(#393).
     *
     * <p>분류가 일곱인데 대상 태그는 셋뿐이라, <b>태그 단위로 한 번씩만 조회한다.</b> 분류마다 부르면
     * 같은 질문을 일곱 번 한다.
     */
    @Transactional(readOnly = true)
    public List<PolicyScope> scopes() {
        Map<RegionTagType, List<Region>> byTag = Arrays.stream(PolicyType.values())
                .map(PolicyType::targetTag)
                .distinct()
                .collect(Collectors.toMap(
                        tag -> tag,
                        tag -> regionQuery.byIds(regionQuery.idsWithTag(tag))));
        return Arrays.stream(PolicyType.values())
                .map(type -> new PolicyScope(type, byTag.getOrDefault(type.targetTag(), List.of())))
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<Policy> list(Pageable pageable) {
        return policyRepository.findAll(pageable);
    }

    @Transactional(readOnly = true)
    public Policy get(long id) {
        return policyRepository.findById(id).orElseThrow(PolicyException::notFound);
    }

    @Transactional
    public Policy create(PolicyCommand command, UUID adminUserId) {
        return withoutLockNoise(command, () -> {
            requirePickableRegions(command);
            requireNoOverlappingBadge(command, null);
            String label = labelOf(adminUserId);
            Policy saved = policyRepository.save(command.toPolicy(label));
            log.info("정책 생성 id={} 분류={} 검증={} by={}", saved.getId(), saved.getType(), saved.isVerified(), label);
            eventPublisher.publishEvent(new PolicyChanged.Added(PolicySnapshot.of(saved), saved.visibilityOn(today())));
            return saved;
        });
    }

    /**
     * 잠금 대기 실패를 <b>정직한 409</b> 로 바꾼다(#391).
     *
     * <p>중복을 막으려고 잠그고 읽는데, 동시에 여럿이 들어오면 대기가 한도를 넘어 실패한다(실측:
     * 여덟이 동시에 저장할 때 한 명). 그대로 두면 어드민이 <b>500</b> 을 받는다 — 정상적인 동시
     * 저장이지 서버 버그가 아닌데 서버 오류로 보인다.
     *
     * <p><b>읽기와 저장을 함께 감싼다.</b> 잠금 대기는 잠금 조회에서도 나지만, 기존 행이 없어 잠글
     * 행이 없을 때는 <b>INSERT 의 gap 대기</b>에서 난다 — 정작 이 이슈가 막으려는 "그 분류의 첫
     * 정책" 경합이 그쪽이다. 한쪽만 감싸면 그 경우가 그대로 샌다.
     *
     * <p>{@code DUPLICATE_ACTIVE_TYPE} 로 뭉뚱그리지 않는 이유는 {@code PolicyErrorCode} 에 적었다.
     */
    private <T> T withoutLockNoise(PolicyCommand command, Supplier<T> body) {
        try {
            return body.get();
        } catch (PessimisticLockingFailureException e) {
            log.info("같은 분류를 동시에 저장 중이라 잠금을 못 잡았다 분류={}", command.type());
            throw PolicyException.concurrentSave();
        }
    }

    /**
     * 전체 교체. 불러온 엔티티를 고치고 끝낸다 — 트랜잭션 안이라 변경 감지가 반영한다.
     */
    @Transactional
    public Policy update(long id, PolicyCommand command, UUID adminUserId) {
        return withoutLockNoise(command, () -> {
            Policy policy = policyRepository.findById(id).orElseThrow(PolicyException::notFound);
            requirePickableRegions(command);
            requireNoOverlappingBadge(command, id);
            String label = labelOf(adminUserId);
            // 엔티티는 제자리에서 바뀌므로 고치기 전 값을 따로 떠 둬야 견줄 수 있다.
            PolicySnapshot before = PolicySnapshot.of(policy);
            command.applyTo(policy, label);
            log.info("정책 수정 id={} 분류={} 검증={} by={}", id, policy.getType(), policy.isVerified(), label);
            List<String> changes = before.changesTo(PolicySnapshot.of(policy));
            // 바뀐 것이 없으면 알리지 않는다 — 저장만 다시 누른 것으로 채널이 울리면 봐야 할 수정이 묻힌다.
            if (!changes.isEmpty()) {
                eventPublisher.publishEvent(
                        new PolicyChanged.Updated(policy.getName(), changes, policy.visibilityOn(today())));
            }
            return policy;
        });
    }

    /**
     * 삭제 — 없으면 404 다. 확인과 삭제를 한 문장으로 해서, 어드민 둘이 같은 항목을 지울 때
     * 404 여야 할 요청이 200 으로 나가지 않게 한다.
     */
    @Transactional
    public void delete(long id, UUID adminUserId) {
        // 알림에 실을 값만 먼저 떠 둔다(#627) — 커밋 뒤에는 엔티티가 없다. 있는지의 판정은 여전히 아래의
        // 삭제 행 수가 한다. 여기서 찾았어도 그 사이 다른 어드민이 지웠으면 404 이고, 그때는 알리지 않는다.
        Optional<PolicySnapshot> before = policyRepository.findById(id).map(PolicySnapshot::of);
        if (policyRepository.deleteById(id) == NO_ROWS_DELETED) {
            throw PolicyException.notFound();
        }
        log.info("정책 삭제 id={} by={}", id, labelOf(adminUserId));
        before.ifPresent(snapshot -> eventPublisher.publishEvent(new PolicyChanged.Deleted(snapshot)));
    }

    private static LocalDate today() {
        return LocalDate.now(SERVICE_ZONE);
    }

    /**
     * 고른 지역이 <b>그 분류의 후보 안</b>에 있는가(#631) — 인구감소지역 89곳 밖이나 없는 id 면 400 이다.
     *
     * <p>도메인은 "하나 이상" 만 본다. 후보가 어디까지인지는 지역 태그를 읽어야 알 수 있어 서비스가 본다.
     * 지역을 분류가 정하는 분류는 받은 값을 도메인이 버리므로 여기서 보지 않는다.
     */
    private void requirePickableRegions(PolicyCommand command) {
        if (command.type() == null || !command.type().picksRegions() || command.regionIds() == null) {
            return;
        }
        Set<Long> pickable = Set.copyOf(regionQuery.idsWithTag(command.type().targetTag()));
        // null 이 섞이면 아래 containsAll 이 NPE 로 500 을 낸다 — 고를 수 없는 지역과 같은 400 으로 돌린다.
        if (command.regionIds().stream().anyMatch(Objects::isNull) || !pickable.containsAll(command.regionIds())) {
            log.info("고를 수 없는 지역이 섞였다 분류={} 고른 수={}", command.type(), command.regionIds().size());
            throw PolicyException.regionNotPickable();
        }
    }

    /**
     * 같은 분류의 뱃지가 같은 기간에 둘 뜨는 것을 막는다(#344).
     *
     * <h2>왜 서버가 막나</h2>
     *
     * <p><b>뱃지 문구를 분류가 소유한다.</b> 같은 분류의 정책 둘이 함께 유효하면 앱에 <b>글자까지 같은
     * 뱃지가 두 개</b> 뜬다 — 어느 쪽이 맞는지 사용자가 가릴 방법이 없다.
     *
     * <p>seed SQL 시절에는 이 실수가 리뷰에서 걸렸다. 배포 없이 만들 수 있게 되면서 <b>새로 열린
     * 실패 경로</b>라, 그 자리를 서버가 대신 막는다.
     *
     * <h2>검증 안 된 것은 보지 않는다</h2>
     *
     * <p>{@code verified=false} 는 앱에 안 나가므로 겹칠 수 없다. 다음 시즌 정책을 <b>미리 만들어 두는
     * 것</b>이 정상 작업이라, 그것까지 막으면 준비를 못 하게 된다 — 켜는 순간에 걸리면 충분하다.
     *
     * @param excludedId 수정 중인 자기 자신. 생성이면 {@code null}
     */
    private void requireNoOverlappingBadge(PolicyCommand command, Long excludedId) {
        if (!command.verified()) {
            return;
        }
        // **잠그고 읽는다**(#391). 안 잠그면 읽기와 쓰기 사이에 창이 남아, 어드민 둘이
        // 동시에 저장할 때 둘 다 "중복 없음" 을 읽고 둘 다 저장한다.
        boolean overlaps = policyRepository.findVerifiedByTypeForUpdate(command.type()).stream()
                .filter(other -> !other.getId().equals(excludedId))
                .filter(other -> other.sharesRegionWith(command.regionIds()))
                .anyMatch(other -> other.periodOverlaps(command.periodStart(), command.periodEnd()));
        if (overlaps) {
            log.info("같은 분류가 같은 기간에 이미 노출된다 분류={}", command.type());
            throw PolicyException.duplicateActiveType();
        }
    }

    /**
     * 감사 흔적에 적을 이름.
     *
     * <p>화이트리스트에 이름이 없을 수 있다 — 토큰은 유효한데 그 사이 명단에서 빠진 경우다. 그때는
     * <b>쓰기를 막지 않고</b> 이름 없이 적는다. 권한 판정은 이미 끝났다.
     */
    private String labelOf(UUID adminUserId) {
        return adminAccountService.labelOf(adminUserId).orElse(null);
    }
}
