package com.offway.core.policy.domain;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * 정책이 고른 지역 id 들을 컬럼 하나에 쉼표로 적는다(#631) — {@code "12,45,67"}.
 *
 * <h2>왜 별도 테이블이 아닌가</h2>
 *
 * <p>컬렉션으로 매핑하면 지연 로딩이 되는데, 이 앱은 {@code open-in-view=false} 라 컨트롤러가 응답을 만들 때
 * 이미 세션이 닫혀 있다. 매칭도 검증된 정책 전부를 읽어 메모리에서 하므로 지역 기준 조인 쿼리가 필요 없다.
 * 89곳을 다 골라도 400자 안쪽이다.
 *
 * <p>비었으면 {@code null} 로 적는다 — 지역을 고르지 않는 분류가 대부분이라 빈 문자열과 null 이 섞이지 않게 한다.
 */
@Converter
public class RegionIdsConverter implements AttributeConverter<Set<Long>, String> {

    private static final String DELIMITER = ",";

    @Override
    public String convertToDatabaseColumn(Set<Long> regionIds) {
        if (regionIds == null || regionIds.isEmpty()) {
            return null;
        }
        return new TreeSet<>(regionIds).stream().map(String::valueOf).collect(Collectors.joining(DELIMITER));
    }

    @Override
    public Set<Long> convertToEntityAttribute(String column) {
        if (column == null || column.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(column.split(DELIMITER))
                .map(String::strip)
                .filter(token -> !token.isEmpty())
                .map(Long::valueOf)
                .collect(Collectors.toUnmodifiableSet());
    }
}
