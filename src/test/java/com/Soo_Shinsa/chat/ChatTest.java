package com.Soo_Shinsa.chat;

import com.Soo_Shinsa.auth.JwtAccessTokenService;
import com.Soo_Shinsa.auth.JwtBlackListService;
import com.Soo_Shinsa.auth.JwtProvider;
import com.Soo_Shinsa.auth.UserDetailsImp;
import com.Soo_Shinsa.brand.repository.BrandRepository;
import com.Soo_Shinsa.constant.Role;
import com.Soo_Shinsa.user.model.User;
import com.Soo_Shinsa.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.connection.DefaultMessage;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.ListOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;

import java.net.URI;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.Soo_Shinsa.support.Fixtures.brand;
import static com.Soo_Shinsa.support.Fixtures.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** 상담 채팅: (브랜드, 고객) 방 권한(핸드셰이크), 방 목록, 방별 전달(Redis → 그 방 세션만). */
@ExtendWith(MockitoExtension.class)
class ChatTest {
    @Mock UserRepository userRepository;
    @Mock JwtBlackListService blackList;
    @Mock JwtAccessTokenService accessTokens;
    @Mock BrandRepository brandRepository;
    @Mock ServerHttpRequest request;
    @Mock ServerHttpResponse response;

    private JwtProvider provider() {
        JwtProvider p = new JwtProvider(userRepository, blackList);
        ReflectionTestUtils.setField(p, "secret", "unit-test-secret-key-that-is-at-least-32-bytes-long!!");
        return p;
    }

    private String token(JwtProvider p, User u) {
        when(userRepository.findByEmailOrElseThrow(u.getEmail())).thenReturn(u);
        return p.generateTokenBy(u.getEmail(), 60_000);
    }

    @Test
    void 방은_브랜드와_고객_한_쌍이고_고객은_자기_방만_입점사는_자기_브랜드의_고객별_방만_들어간다() {
        JwtProvider p = provider();
        ChatHandshakeInterceptor it = new ChatHandshakeInterceptor(p, accessTokens, brandRepository);
        User vendor = user(3L, Role.VENDOR), customer = user(1L, Role.CUSTOMER);
        String vt = token(p, vendor), ct = token(p, customer);
        when(accessTokens.getAccessToken(any())).thenReturn("x");
        when(brandRepository.existsByIdAndUserUserId(7L, 3L)).thenReturn(true);
        when(brandRepository.existsByIdAndUserUserId(8L, 3L)).thenReturn(false);
        when(brandRepository.existsById(8L)).thenReturn(true);

        Map<String, Object> attrs = new HashMap<>();
        when(request.getURI()).thenReturn(URI.create("ws://h/ws/chat?token=" + vt + "&room=7:1"));
        assertThat(it.beforeHandshake(request, response, null, attrs)).isTrue();
        assertThat(attrs).containsEntry("room", "7:1").containsEntry("role", "VENDOR").containsEntry("userId", 3L);

        when(request.getURI()).thenReturn(URI.create("ws://h/ws/chat?token=" + vt + "&room=7"));   // 고객을 지정하지 않은 브랜드 공용 방은 없다
        assertThat(it.beforeHandshake(request, response, null, new HashMap<>())).isFalse();
        when(request.getURI()).thenReturn(URI.create("ws://h/ws/chat?token=" + vt + "&room=8:1")); // 남의 브랜드
        assertThat(it.beforeHandshake(request, response, null, new HashMap<>())).isFalse();

        Map<String, Object> cattrs = new HashMap<>();
        when(request.getURI()).thenReturn(URI.create("ws://h/ws/chat?token=" + ct + "&room=8"));   // 고객은 브랜드만 보내도 자기 방으로 고정
        assertThat(it.beforeHandshake(request, response, null, cattrs)).isTrue();
        assertThat(cattrs).containsEntry("room", "8:1");
        when(request.getURI()).thenReturn(URI.create("ws://h/ws/chat?token=" + ct + "&room=8:2")); // 다른 고객의 방 엿보기
        assertThat(it.beforeHandshake(request, response, null, new HashMap<>())).isFalse();
    }

    @Test
    void 고객_메시지만_브랜드별_방_목록에_기록되고_입점사는_고객별_방을_최근_대화순으로_본다() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked") ListOperations<String, String> list = mock(ListOperations.class);
        @SuppressWarnings("unchecked") HashOperations<String, Object, Object> hash = mock(HashOperations.class);
        when(redis.opsForList()).thenReturn(list);
        when(redis.opsForHash()).thenReturn(hash);
        ChatHistory history = new ChatHistory(redis);

        history.append(new ChatMessage("7:1", 1L, "고객1", "CUSTOMER", "문의", 1L));
        history.append(new ChatMessage("7:1", 3L, "입점사", "VENDOR", "답변", 2L));
        verify(list).rightPush(eq("chat:history:7:1"), contains("문의"));
        verify(hash).put("chat:rooms:7", "1", "고객1");
        verify(hash, never()).put(any(), eq("3"), any());

        ChatHistory h = mock(ChatHistory.class);
        User vendor = user(3L, Role.VENDOR);
        when(brandRepository.findAllByUserUserId(3L)).thenReturn(List.of(brand(7L, vendor)));
        when(h.customers(7L)).thenReturn(Map.of("1", "고객1", "2", "고객2"));
        when(h.last("7:1")).thenReturn(new ChatMessage("7:1", 1L, "고객1", "CUSTOMER", "옛날", 10L));
        when(h.last("7:2")).thenReturn(new ChatMessage("7:2", 2L, "고객2", "CUSTOMER", "최근", 20L));

        List<ChatController.Room> rooms = new ChatController(brandRepository, h).rooms(new UserDetailsImp(vendor)).getBody().getData();
        assertThat(rooms).extracting(ChatController.Room::room).containsExactly("7:2", "7:1");
        assertThat(rooms).extracting(ChatController.Room::customerName).containsExactly("고객2", "고객1");
    }

    @Test
    void 세션이_없거나_토큰이_잘못되면_거절() {
        JwtProvider p = provider();
        ChatHandshakeInterceptor it = new ChatHandshakeInterceptor(p, accessTokens, brandRepository);
        when(request.getURI()).thenReturn(URI.create("ws://h/ws/chat?token=bad&room=1:1"));
        assertThat(it.beforeHandshake(request, response, null, new HashMap<>())).isFalse();
        String t = token(p, user(1L, Role.CUSTOMER));
        when(accessTokens.getAccessToken(t)).thenReturn(null); // 유휴 만료/로그아웃
        when(request.getURI()).thenReturn(URI.create("ws://h/ws/chat?token=" + t + "&room=1"));
        assertThat(it.beforeHandshake(request, response, null, new HashMap<>())).isFalse();
    }

    @Test
    void Redis_메시지는_같은_방의_열린_세션에만_전달된다() throws Exception {
        ChatRoomRegistry registry = new ChatRoomRegistry();
        ChatWebSocketHandler handler = new ChatWebSocketHandler(registry, mock(ChatHistory.class), mock(StringRedisTemplate.class));
        WebSocketSession a = mock(WebSocketSession.class), b = mock(WebSocketSession.class), closed = mock(WebSocketSession.class);
        when(a.isOpen()).thenReturn(true); when(closed.isOpen()).thenReturn(false);
        registry.join("7:1", a); registry.join("7:1", closed); registry.join("7:2", b); // 같은 브랜드의 다른 고객 방

        handler.onMessage(new DefaultMessage("chat:room:7:1".getBytes(), "{\"text\":\"hi\"}".getBytes()), null);

        verify(a).sendMessage(any(TextMessage.class));
        verify(closed, never()).sendMessage(any());
        verify(b, never()).sendMessage(any());
    }

    @Test
    void 보낸_메시지는_히스토리에_쌓이고_방_채널로_발행된다() throws Exception {
        ChatHistory history = mock(ChatHistory.class); StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ChatWebSocketHandler handler = new ChatWebSocketHandler(new ChatRoomRegistry(), history, redis);
        WebSocketSession s = mock(WebSocketSession.class);
        when(s.getAttributes()).thenReturn(Map.of("room", "7:1", "userId", 1L, "name", "고객", "role", "CUSTOMER"));

        handler.handleTextMessage(s, new TextMessage("안녕하세요"));

        verify(history).append(argThat(m -> m.room().equals("7:1") && m.text().equals("안녕하세요") && m.sender().equals("고객")));
        verify(redis).convertAndSend(eq("chat:room:7:1"), contains("안녕하세요"));
    }

    @Test
    void 세션은_동시_전송에_안전한_데코레이터로_등록되고_종료_시_제거된다() throws Exception {
        ChatRoomRegistry registry = new ChatRoomRegistry();
        ChatHistory history = mock(ChatHistory.class);
        ChatWebSocketHandler handler = new ChatWebSocketHandler(registry, history, mock(StringRedisTemplate.class));
        WebSocketSession raw = mock(WebSocketSession.class);
        when(raw.getAttributes()).thenReturn(new HashMap<>(Map.of("room", "7:1", "name", "고객")));
        when(history.recent("7:1")).thenReturn(List.of());

        handler.afterConnectionEstablished(raw);
        assertThat(registry.sessions("7:1")).singleElement().isInstanceOf(ConcurrentWebSocketSessionDecorator.class);

        handler.afterConnectionClosed(raw, CloseStatus.NORMAL);
        assertThat(registry.sessions("7:1")).isEmpty();
    }
}
