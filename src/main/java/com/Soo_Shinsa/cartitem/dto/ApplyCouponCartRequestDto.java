package com.Soo_Shinsa.cartitem.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
public class ApplyCouponCartRequestDto {
    @jakarta.validation.constraints.NotNull(message = "쿠폰을 선택해주세요.")
    private Long couponId;

    public ApplyCouponCartRequestDto(Long couponId) {
        this.couponId = couponId;
    }
}
