package com.Soo_Shinsa.coupon.aop;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * 쿠폰별 Redisson 분산 락.
 * - key 는 SpEL 로 평가한다 (예: 'lock:coupon:' + #requestDto.couponId → lock:coupon:7). 이전에는 식 문자열 자체가 키라서 모든 쿠폰이 전역 락 하나를 공유했다.
 * - 순서: 락이 @Transactional 바깥을 감싸야 커밋 후에 락이 풀린다 (커밋 전에 풀리면 다음 요청이 갱신 전 수량을 읽는다).
 */
@Aspect
@Component
@Order(Ordered.LOWEST_PRECEDENCE - 1) // 트랜잭션 어드바이저(LOWEST) 바로 바깥. HIGHEST 로 두면 ExposeInvocationInterceptor 보다 앞서 @annotation 바인딩이 깨진다
@RequiredArgsConstructor
@Slf4j
public class CouponLockAspect {
    private static final SpelExpressionParser PARSER = new SpelExpressionParser();
    private static final DefaultParameterNameDiscoverer NAMES = new DefaultParameterNameDiscoverer();

    private final RedissonClient redissonClient;

    @Around("@annotation(couponLock)")
    public Object lock(ProceedingJoinPoint joinPoint, CouponLock couponLock) throws Throwable {
        String lockKey = resolveKey(joinPoint, couponLock.key());
        RLock lock = redissonClient.getLock(lockKey);

        boolean acquired = false;
        try {
            acquired = lock.tryLock(couponLock.waitTime(), couponLock.leaseTime(), TimeUnit.SECONDS);
            if (!acquired) {
                throw new IllegalStateException("현재 쿠폰 발급 요청이 많아 잠시 후 다시 시도해주세요.");
            }
            return joinPoint.proceed();
        } finally {
            if (acquired && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    static String resolveKey(ProceedingJoinPoint joinPoint, String expression) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        var context = new MethodBasedEvaluationContext(null, signature.getMethod(), joinPoint.getArgs(), NAMES);
        return String.valueOf(PARSER.parseExpression(expression).getValue(context));
    }
}
