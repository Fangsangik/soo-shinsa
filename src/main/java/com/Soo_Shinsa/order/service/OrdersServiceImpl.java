package com.Soo_Shinsa.order.service;

import com.Soo_Shinsa.cartitem.model.CartItem;
import com.Soo_Shinsa.cartitem.repository.CartItemRepository;
import com.Soo_Shinsa.constant.OrdersStatus;
import com.Soo_Shinsa.constant.ProductStatus;
import com.Soo_Shinsa.constant.TossPayStatus;
import com.Soo_Shinsa.exception.ErrorCode;
import com.Soo_Shinsa.exception.InternalServerException;
import com.Soo_Shinsa.exception.NotFoundException;
import com.Soo_Shinsa.order.dto.OrderDateRequestDto;
import com.Soo_Shinsa.order.dto.OrdersResponseDto;
import com.Soo_Shinsa.order.model.OrderItem;
import com.Soo_Shinsa.order.model.Orders;
import com.Soo_Shinsa.order.model.Payment;
import com.Soo_Shinsa.order.repository.OrdersRepository;
import com.Soo_Shinsa.order.repository.PaymentRepository;
import com.Soo_Shinsa.product.model.Product;
import com.Soo_Shinsa.product.repository.ProductRepository;
import com.Soo_Shinsa.user.model.User;
import com.Soo_Shinsa.user.repository.UserRepository;
import com.Soo_Shinsa.utils.EntityValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static com.Soo_Shinsa.exception.ErrorCode.NOT_FOUND_CART;

@Service
@RequiredArgsConstructor
public class OrdersServiceImpl implements OrdersService {
    private final ProductRepository productRepository;
    private final OrdersRepository ordersRepository;
    private final CartItemRepository cartItemRepository;
    private final UserRepository userRepository;
    private final com.Soo_Shinsa.user.service.PointService pointService;
    private final PaymentRepository paymentRepository;
    private final TossPaymentsService tossPaymentsService;


    @Transactional(readOnly = true) // 주문/장바구니 ↔ 상품 lazy 로딩을 서비스 안에서 끝내기 위한 최소 범위 (OSIV off)
    @Override
    public OrdersResponseDto getOrderById(Long orderId, User user) {
        User findUser = userRepository.findByIdOrElseThrow(user.getUserId());

        Orders findOrder = ordersRepository.findByIdOrElseThrow(orderId);

        EntityValidator.validateAndOrders(findOrder, findUser.getUserId());


        return OrdersResponseDto.toDto(findOrder);
    }

    @Transactional(readOnly = true) // 주문/장바구니 ↔ 상품 lazy 로딩을 서비스 안에서 끝내기 위한 최소 범위 (OSIV off)
    @Override
    public Page<OrdersResponseDto> getAllByUserId(User user, OrderDateRequestDto dateRequestDto, int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        return ordersRepository.getAllByUserId(user, dateRequestDto, pageable);
    }


    //    단일 상품 구매
//    상품을 찾아와서 주문번호를 생성 후 주문을 만들고 거기에 주문아이템에 물건을 담음
    @Transactional
    @Override
    public OrdersResponseDto createSingleProductOrder(User user, Long productId, Integer quantity, BigDecimal usePoint) {

        Product product = productRepository.findByIdOrElseThrow(productId);
        if (product.getProductStatus().equals(ProductStatus.SOLD_OUT) || product.getProductStatus().equals(ProductStatus.UNAVAILABLE)) {
            throw new InternalServerException(ErrorCode.CAN_NOT_USE_PRODUCT);
        }

        Orders order = Orders.builder()
                .user(user)
                .totalPrice(product.getPrice().multiply(BigDecimal.valueOf(quantity)))
                .status(OrdersStatus.BEFOREPAYMENT)
                .build();


        OrderItem orderItem = OrderItem.builder()
                .order(order)
                .product(product)
                .quantity(quantity)
                .build();

        order.addOrderItem(orderItem);
        applyPoint(user, order, usePoint);

        ordersRepository.save(order);

        return OrdersResponseDto.toDto(order);
    }

    /** 포인트 사용: 영속 User 잔액 차감 + 주문 결제 금액에서 차감 */
    private void applyPoint(User user, Orders order, BigDecimal usePoint) {
        if (usePoint == null || usePoint.signum() <= 0) return;
        User managed = userRepository.findByIdOrElseThrow(user.getUserId());
        order.applyPoint(pointService.use(managed, usePoint, order.getTotalPrice()));
    }

    @Transactional
    @Override
    public OrdersResponseDto createSingleOrderCartItem (User user, Long cartItemId) {
        CartItem cartItem = cartItemRepository.findByIdOrElseThrow(cartItemId);
        EntityValidator.validateUserOwnership(user.getUserId(), cartItem.getUser().getUserId());

        Product product = cartItem.getProductOption().getProduct();

        if (product.getProductStatus().equals(ProductStatus.SOLD_OUT) || product.getProductStatus().equals(ProductStatus.UNAVAILABLE)) {
            throw new InternalServerException(ErrorCode.CAN_NOT_USE_PRODUCT);
        }

        // 카트 아이템의 최종 금액 (쿠폰 적용된 금액) 사용
        BigDecimal discountedPrice = cartItem.getDiscountedPrice();
        if (discountedPrice == null || discountedPrice.compareTo(BigDecimal.ZERO) <= 0) {
            discountedPrice = product.getPrice();
        }

        Orders order = Orders.builder()
                .user(user)
                .status(OrdersStatus.BEFOREPAYMENT)
                .build();

        OrderItem orderItem = OrderItem.builder()
                .order(order)
                .price(product.getPrice())
                .discountPrice(cartItem.getDiscountedPrice())
                .product(product)
                .quantity(cartItem.getQuantity())
                .build();

        order.addOrderItem(orderItem);
        ordersRepository.save(order);

        cartItemRepository.delete(cartItem); // 다른 사용자의 장바구니까지 지우던 deleteAll() 제거

        return OrdersResponseDto.toDto(order);
    }

    @Transactional
    @Override
    public OrdersResponseDto createAllOrderFromCart(User user, BigDecimal usePoint) {

        List<CartItem> cartItems = cartItemRepository.findByUserUserId(user.getUserId());
        if (cartItems.isEmpty()) {
            throw new NotFoundException(NOT_FOUND_CART);
        }
        Orders order = Orders.builder()
                .user(user)
                .status(OrdersStatus.BEFOREPAYMENT)
                .build();


        // CartItem 데이터를 기반으로 OrderItem 생성 및 추가
        for (CartItem cartItem : cartItems) {
            Product product = cartItem.getProductOption().getProduct();
            Integer quantity = cartItem.getQuantity();


            BigDecimal discountedPrice = cartItem.getDiscountedPrice() != null ?
                    cartItem.getDiscountedPrice() : product.getPrice();

            OrderItem orderItem = OrderItem.builder()
                    .order(order)
                    .price(product.getPrice())
                    .discountPrice(discountedPrice)
                    .product(product)
                    .quantity(quantity)
                    .build();

            order.addOrderItem(orderItem);
        }
        applyPoint(user, order, usePoint);

        ordersRepository.save(order);

        // 카트 비우기
        cartItemRepository.deleteAll(cartItems);

        return OrdersResponseDto.toDto(order);
    }

    @Transactional
    @Override
    public OrdersResponseDto createOrder(User user) {

        Orders order = Orders.builder()
                .totalPrice(BigDecimal.ZERO)
                .user(user)
                .status(OrdersStatus.BEFOREPAYMENT)
                .build();

        Orders savedOrder = ordersRepository.save(order);


        return OrdersResponseDto.toDto(savedOrder);
    }

    @Transactional
    @Override
    public OrdersResponseDto updateOrder(User user, Long orderId, OrdersStatus status) {

        User findUser = userRepository.findByIdOrElseThrow(user.getUserId());
        Orders findOrder = ordersRepository.findByIdOrElseThrow(orderId);
        // Toss 로 실제 결제된(DONE) 주문을 취소 상태로 바꾸면 환불도 일어나야 한다
        Payment payment = status == OrdersStatus.CANCEL || status == OrdersStatus.RETURN ? paymentRepository.findByOrderId(findOrder.getOrderId()) : null;
        boolean tossPaid = payment != null && payment.getStatus() == TossPayStatus.DONE;

        if (findUser.isAdmin()) {
            // 관리자: 제한 없음
        } else if (findUser.isVendor()) {
            if (!ordersRepository.existsByIdAndVendorUserId(orderId, findUser.getUserId())) {
                throw new com.Soo_Shinsa.exception.NoAuthorizedException(ErrorCode.NO_CONNECT);
            }
        } else {
            EntityValidator.validateAndOrders(findOrder, findUser.getUserId());
            if (!isCustomerTransitionAllowed(findOrder.getStatus(), status)) {
                throw new com.Soo_Shinsa.exception.InvalidInputException(ErrorCode.INVALID_ORDER_STATUS);
            }
            if (tossPaid) {
                // 결제 완료 주문 취소 = 기존 결제 취소 흐름(Toss 환불 → RETURN '취소 완료' + 포인트 되돌리기)을 같은 트랜잭션에서 실행.
                // Toss 호출이 실패하면 예외로 주문·포인트 변경도 함께 롤백된다.
                cancelWithRefund(payment, findUser);
                return OrdersResponseDto.toDto(findOrder);
            }
        }
        if (tossPaid) {
            // 관리자/입점사에게는 Toss 환불 경로가 없으므로(결제 취소는 주문자 본인만) 상태만 바꿔 돈이 남는 일을 막는다
            throw new com.Soo_Shinsa.exception.InvalidInputException(ErrorCode.PAID_ORDER_REFUND_REQUIRED);
        }
        findOrder.updateStatus(status);
        pointService.onStatusChanged(findOrder, status); // 결제 완료 → 적립, 취소/반품 → 되돌리기
        Orders savedOrder = ordersRepository.save(findOrder);
        return OrdersResponseDto.toDto(savedOrder);
    }

    private void cancelWithRefund(Payment payment, User user) {
        try {
            tossPaymentsService.cancelPayment(payment.getPaymentKey(), "고객 주문 취소", user);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new InternalServerException(ErrorCode.PAYMENT_CANCEL_FAILED);
        }
    }

    @Transactional(readOnly = true) // 주문/장바구니 ↔ 상품 lazy 로딩을 서비스 안에서 끝내기 위한 최소 범위 (OSIV off)
    @Override
    public Page<OrdersResponseDto> getAllForStaff(User user, OrdersStatus status, OrderDateRequestDto dateRequestDto, int page, int size) {
        User findUser = userRepository.findByIdOrElseThrow(user.getUserId());
        EntityValidator.validateAdminOrVendorAccess(findUser);
        Long vendorUserId = findUser.isAdmin() ? null : findUser.getUserId();
        return ordersRepository.getAllForStaff(vendorUserId, status, dateRequestDto, PageRequest.of(page, size));
    }

    /** 고객이 직접 바꿀 수 있는 상태 전이. 결제/배송 상태는 ADMIN/VENDOR만 변경 가능. */
    static boolean isCustomerTransitionAllowed(OrdersStatus from, OrdersStatus to) {
        return switch (to) {
            case CANCEL -> from == OrdersStatus.BEFOREPAYMENT || from == OrdersStatus.PAYMENTCOMPLETED;
            case REQUESTFORRETURN, APPLYFOREXCHANGE -> from == OrdersStatus.DELIVERYCOMPLETED || from == OrdersStatus.ORDERCOMPLETED;
            case CANCELRETURN -> from == OrdersStatus.REQUESTFORRETURN;
            case EXCHANGECANCELLATION -> from == OrdersStatus.APPLYFOREXCHANGE;
            default -> false;
        };
    }
}
