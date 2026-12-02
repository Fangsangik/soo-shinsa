package com.Soo_Shinsa.chat;

import com.Soo_Shinsa.brand.model.Brand;
import com.Soo_Shinsa.brand.repository.BrandRepository;
import com.Soo_Shinsa.user.model.User;
import com.Soo_Shinsa.utils.CommonResponse;
import com.Soo_Shinsa.utils.UserUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Comparator;
import java.util.List;

@RestController
@RequestMapping("/chat")
@RequiredArgsConstructor
public class ChatController {
    private final BrandRepository brandRepository;
    private final ChatHistory history;

    /** room = "{brandId}:{customerId}" — WebSocket 접속 시 그대로 room 파라미터로 쓴다. */
    public record Room(String room, Long brandId, String brandName, Long customerId, String customerName, ChatMessage last) { }

    /**
     * 들어갈 수 있는 상담방 목록 + 마지막 메시지.
     * CUSTOMER: 브랜드마다 자기 방 하나. VENDOR: 자기 브랜드에 말을 건 고객별 방. ADMIN: 전체 브랜드의 고객별 방.
     */
    @GetMapping("/rooms")
    public ResponseEntity<CommonResponse<List<Room>>> rooms(@AuthenticationPrincipal UserDetails userDetails) {
        User user = UserUtils.getUser(userDetails);
        List<Brand> brands = user.isVendor() ? brandRepository.findAllByUserUserId(user.getUserId()) : brandRepository.findAll(PageRequest.of(0, 200)).getContent();
        List<Room> rooms = user.isAdminOrVendor()
                ? brands.stream().flatMap(b -> history.customers(b.getId()).entrySet().stream().map(e -> room(b, Long.valueOf(e.getKey().toString()), e.getValue().toString())))
                    .sorted(Comparator.comparingLong((Room r) -> r.last() == null ? 0 : r.last().at()).reversed()).toList() // 최근 대화 순
                : brands.stream().map(b -> room(b, user.getUserId(), user.getName())).toList();
        return ResponseEntity.ok(new CommonResponse<>("상담방 목록", rooms));
    }

    private Room room(Brand b, Long customerId, String customerName) {
        String key = b.getId() + ":" + customerId;
        return new Room(key, b.getId(), b.getName(), customerId, customerName, history.last(key));
    }
}
