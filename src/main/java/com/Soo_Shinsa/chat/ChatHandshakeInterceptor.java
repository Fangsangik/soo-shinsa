package com.Soo_Shinsa.chat;

import com.Soo_Shinsa.auth.JwtAccessTokenService;
import com.Soo_Shinsa.auth.JwtProvider;
import com.Soo_Shinsa.brand.repository.BrandRepository;
import com.Soo_Shinsa.user.model.User;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Map;

/**
 * 브라우저 WebSocket 은 Authorization 헤더를 못 보내므로 ?token= 으로 받아 JWT 필터와 같은 규칙으로 검증한다.
 * 방 = (브랜드, 고객) 한 쌍, 키는 "{brandId}:{customerId}". 고객끼리는 서로의 대화를 볼 수 없다.
 * CUSTOMER: room={brandId} (또는 자기 id 가 들어간 키) → 항상 "{brandId}:{본인 id}" 로 고정.
 * VENDOR: 자기 브랜드의 "{brandId}:{customerId}" 만. ADMIN: 아무 "{brandId}:{customerId}".
 */
@Component
@RequiredArgsConstructor
public class ChatHandshakeInterceptor implements HandshakeInterceptor {
    private final JwtProvider jwtProvider;
    private final JwtAccessTokenService jwtAccessTokenService;
    private final BrandRepository brandRepository;

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler wsHandler, Map<String, Object> attributes) {
        var q = UriComponentsBuilder.fromUri(request.getURI()).build().getQueryParams();
        String token = q.getFirst("token"), room = q.getFirst("room");
        if (token == null || room == null || !room.matches("\\d{1,18}(:\\d{1,18})?") || jwtProvider.check(token) != null || jwtAccessTokenService.getAccessToken(token) == null) {
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }
        User user = jwtProvider.principalFrom(token);
        String key = roomKey(user, room);
        if (key == null) { response.setStatusCode(HttpStatus.FORBIDDEN); return false; }
        attributes.put("userId", user.getUserId()); attributes.put("name", user.getName()); attributes.put("role", user.getRole().name()); attributes.put("room", key);
        return true;
    }

    /** 들어갈 방 키. 권한이 없으면 null. */
    String roomKey(User user, String room) {
        String[] p = room.split(":");
        long brandId = Long.parseLong(p[0]);
        Long customerId = p.length == 2 ? Long.valueOf(p[1]) : null;
        return switch (user.getRole()) {
            case CUSTOMER -> (customerId == null || customerId.equals(user.getUserId())) && brandRepository.existsById(brandId)
                    ? brandId + ":" + user.getUserId() : null;
            case VENDOR -> customerId != null && brandRepository.existsByIdAndUserUserId(brandId, user.getUserId()) ? brandId + ":" + customerId : null;
            case ADMIN -> customerId != null ? brandId + ":" + customerId : null;
        };
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler wsHandler, Exception exception) { }
}
