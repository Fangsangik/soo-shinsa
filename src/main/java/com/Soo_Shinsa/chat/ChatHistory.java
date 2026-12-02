package com.Soo_Shinsa.chat;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 방마다 최근 메시지 50개를 Redis 리스트(chat:history:{brandId}:{customerId})에 보관 (새로 들어온 쪽에 이전 대화를 보여주기 위해).
 * 입점사 방 목록용으로 브랜드별 해시 chat:rooms:{brandId} (customerId → 고객 이름)에 고객이 말을 건 방을 기록한다.
 */
@Component
@RequiredArgsConstructor
public class ChatHistory {
    static final int KEEP = 50;
    private final StringRedisTemplate redis;
    private final ObjectMapper om = new ObjectMapper();

    private static String key(String room) { return "chat:history:" + room; }
    private static String roomsKey(Long brandId) { return "chat:rooms:" + brandId; }

    @SneakyThrows
    public void append(ChatMessage m) {
        redis.opsForList().rightPush(key(m.room()), om.writeValueAsString(m));
        redis.opsForList().trim(key(m.room()), -KEEP, -1);
        if ("CUSTOMER".equals(m.role())) redis.opsForHash().put(roomsKey(Long.valueOf(m.room().split(":")[0])), String.valueOf(m.senderId()), m.sender());
    }

    /** 이 브랜드에 말을 건 고객들 (customerId → 이름) */
    public Map<Object, Object> customers(Long brandId) { return redis.opsForHash().entries(roomsKey(brandId)); }

    public List<ChatMessage> recent(String room) {
        List<String> raw = redis.opsForList().range(key(room), 0, -1);
        return raw == null ? List.of() : raw.stream().map(this::parse).filter(Objects::nonNull).toList();
    }

    public ChatMessage last(String room) {
        String raw = redis.opsForList().index(key(room), -1);
        return raw == null ? null : parse(raw);
    }

    private ChatMessage parse(String raw) { try { return om.readValue(raw, ChatMessage.class); } catch (Exception e) { return null; } }
}
