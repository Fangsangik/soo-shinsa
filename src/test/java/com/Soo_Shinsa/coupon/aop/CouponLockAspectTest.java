package com.Soo_Shinsa.coupon.aop;

import com.Soo_Shinsa.cartitem.dto.ApplyCouponCartRequestDto;
import org.junit.jupiter.api.Test;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.EnableAspectJAutoProxy;

import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** 락 키는 SpEL 로 평가돼 쿠폰마다 달라야 한다 (이전에는 식 문자열 그대로라 전역 락 하나였다). 운영과 같은 auto-proxy 로 검증. */
class CouponLockAspectTest {

    public static class Target {
        @CouponLock(key = "'lock:coupon:' + #requestDto.couponId")
        public String apply(ApplyCouponCartRequestDto requestDto) { return "applied"; }
    }

    @EnableAspectJAutoProxy
    static class Config { }

    @Test
    void 쿠폰_id_로_락_키를_만들고_끝나면_푼다() throws Exception {
        RedissonClient redisson = mock(RedissonClient.class);
        RLock lock = mock(RLock.class);
        when(redisson.getLock(anyString())).thenReturn(lock);
        when(lock.tryLock(10, 10, TimeUnit.SECONDS)).thenReturn(true);
        when(lock.isHeldByCurrentThread()).thenReturn(true);

        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.register(Config.class, Target.class);
            ctx.registerBean(CouponLockAspect.class, () -> new CouponLockAspect(redisson));
            ctx.refresh();
            Target target = ctx.getBean(Target.class);

            assertThat(target.apply(new ApplyCouponCartRequestDto(7L))).isEqualTo("applied");
            assertThat(target.apply(new ApplyCouponCartRequestDto(8L))).isEqualTo("applied");
        }

        verify(redisson).getLock("lock:coupon:7");
        verify(redisson).getLock("lock:coupon:8");
        verify(lock, times(2)).unlock();
    }
}
