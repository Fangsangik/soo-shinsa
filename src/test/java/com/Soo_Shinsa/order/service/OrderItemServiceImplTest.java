package com.Soo_Shinsa.order.service;

import com.Soo_Shinsa.constant.OrdersStatus;
import com.Soo_Shinsa.constant.Role;
import com.Soo_Shinsa.exception.InvalidInputException;
import com.Soo_Shinsa.order.model.OrderItem;
import com.Soo_Shinsa.order.model.Orders;
import com.Soo_Shinsa.order.repository.OrderItemRepository;
import com.Soo_Shinsa.order.repository.OrdersRepository;
import com.Soo_Shinsa.product.model.Product;
import com.Soo_Shinsa.product.repository.ProductRepository;
import com.Soo_Shinsa.user.model.User;
import com.Soo_Shinsa.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.api.RedissonClient;
import org.springframework.test.util.ReflectionTestUtils;

import static com.Soo_Shinsa.support.Fixtures.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** 주문 항목 수정/삭제: 결제 전 주문만, 항목만 지우고 결제 금액을 다시 계산한다. */
@ExtendWith(MockitoExtension.class)
class OrderItemServiceImplTest {
    @Mock OrderItemRepository orderItemRepository;
    @Mock ProductRepository productRepository;
    @Mock OrdersRepository ordersRepository;
    @Mock UserRepository userRepository;
    @Mock RedissonClient redissonClient;
    @InjectMocks OrderItemServiceImpl service;

    User me;
    Orders order;
    OrderItem a, b;

    @BeforeEach
    void setUp() {
        me = user(1L, Role.CUSTOMER);
        Product p = product(10L, brand(100L, user(3L, Role.VENDOR)), 10_000);
        order = order(1L, me, OrdersStatus.BEFOREPAYMENT);
        a = orderItem(5L, order, p, 1, null);
        b = orderItem(6L, order, p, 2, null);
        order.addOrderItem(a);
        order.addOrderItem(b); // 30,000
        lenient().when(userRepository.findByIdOrElseThrow(1L)).thenReturn(me);
        lenient().when(orderItemRepository.findByIdOrElseThrow(5L)).thenReturn(a);
        lenient().when(ordersRepository.findByIdOrElseThrow(1L)).thenReturn(order);
        lenient().when(orderItemRepository.save(any(OrderItem.class))).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void 항목_삭제는_주문을_남기고_그_항목만_지우며_총액을_다시_계산한다() {
        service.delete(5L, me);

        verify(orderItemRepository).delete(a);
        verify(ordersRepository, never()).delete(any()); // 이전 구현은 주문 전체를 삭제했다
        assertThat(order.getOrderItems()).containsExactly(b);
        assertThat(order.getTotalPrice()).isEqualByComparingTo("20000");
    }

    @Test
    void 수량_수정은_결제_금액도_함께_갱신한다() {
        service.update(5L, 3, me);
        assertThat(order.getTotalPrice()).isEqualByComparingTo("50000");
    }

    @Test
    void 결제가_끝난_주문의_항목은_수정_삭제할_수_없다() {
        ReflectionTestUtils.setField(order, "status", OrdersStatus.PAYMENTCOMPLETED);

        assertThatThrownBy(() -> service.update(5L, 9, me)).isInstanceOf(InvalidInputException.class);
        assertThatThrownBy(() -> service.delete(5L, me)).isInstanceOf(InvalidInputException.class);
        assertThat(a.getQuantity()).isEqualTo(1);
        verify(orderItemRepository, never()).delete(any());
    }
}
