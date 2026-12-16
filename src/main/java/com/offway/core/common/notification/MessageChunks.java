package com.offway.core.common.notification;

import java.util.ArrayList;
import java.util.List;

/**
 * 긴 메시지를 한 통의 상한 안으로 <b>줄 단위로</b> 나눈다(#627).
 *
 * <p>점검 알림은 걸린 것을 한 통에 줄줄이 묶는다. 같은 날 걸린 것이 많으면 상한을 넘는데, 앞부분만 남기고
 * 자르면 <b>뒤쪽 항목이 조용히 사라진다</b> — 그 알림은 정해진 날 하루에만 걸려 다음 날 다시 오지도 않는다.
 * 그래서 자르지 않고 나눈다.
 *
 * <p>줄 중간에서 끊지 않는다. 한 줄이 상한보다 길 때만 그 줄을 자른다 — 그런 줄은 사람이 읽을 알림이 아니다.
 */
final class MessageChunks {

    private static final char LINE_BREAK = '\n';
    private static final String TRUNCATED = "…";

    private MessageChunks() {
    }

    /** 상한 이하면 그대로 한 통, 넘으면 줄 경계에서 나눈 여러 통. 순서는 원문 그대로다. */
    static List<String> split(String message, int limit) {
        if (message.length() <= limit) {
            return List.of(message);
        }
        List<String> chunks = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String line : message.split(String.valueOf(LINE_BREAK), -1)) {
            String fitted = fit(line, limit);
            if (!current.isEmpty() && current.length() + 1 + fitted.length() > limit) {
                chunks.add(current.toString());
                current.setLength(0);
            }
            if (!current.isEmpty()) {
                current.append(LINE_BREAK);
            }
            current.append(fitted);
        }
        if (!current.isEmpty()) {
            chunks.add(current.toString());
        }
        return List.copyOf(chunks);
    }

    private static String fit(String line, int limit) {
        return line.length() <= limit ? line : line.substring(0, limit - TRUNCATED.length()) + TRUNCATED;
    }
}
