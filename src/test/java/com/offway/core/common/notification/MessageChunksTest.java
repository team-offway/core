package com.offway.core.common.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** 긴 알림을 나누는 규칙(#627) — 뒤쪽 항목이 잘려 사라지지 않는 것이 핵심이다. */
class MessageChunksTest {

    private static final int 상한 = 100;

    @Test
    void 상한_이하면_그대로_한_통이다() {
        assertEquals(List.of("⏰ 배너 종료 예고 1건\n· 고향사랑기부제"), MessageChunks.split("⏰ 배너 종료 예고 1건\n· 고향사랑기부제", 상한));
    }

    /** 배너 20개가 같은 날 끝나는 경우 — 자르면 뒤쪽 배너가 사라지고, 그 알림은 다음 날 다시 오지 않는다. */
    @Test
    void 넘치면_줄_단위로_나눠_한_줄도_잃지_않는다() {
        List<String> lines = IntStream.rangeClosed(1, 20).mapToObj(i -> "· 배너 %02d — 오늘 종료".formatted(i)).toList();
        String message = String.join("\n", lines);

        List<String> chunks = MessageChunks.split(message, 상한);

        assertTrue(chunks.size() > 1, "나뉘지 않았다");
        chunks.forEach(chunk -> assertTrue(chunk.length() <= 상한, "상한을 넘는 통: " + chunk.length()));
        assertEquals(message, chunks.stream().collect(Collectors.joining("\n")), "나눈 통을 이으면 원문이어야 한다");
    }

    @Test
    void 상한보다_긴_한_줄만_자른다() {
        String longLine = "가".repeat(상한 + 50);

        List<String> chunks = MessageChunks.split("제목\n" + longLine, 상한);

        assertEquals(2, chunks.size());
        assertEquals("제목", chunks.get(0));
        assertEquals(상한, chunks.get(1).length());
        assertTrue(chunks.get(1).endsWith("…"));
    }
}
