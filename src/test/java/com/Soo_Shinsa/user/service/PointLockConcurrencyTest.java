package com.Soo_Shinsa.user.service;

import com.Soo_Shinsa.config.QuerydslConfig;
import com.Soo_Shinsa.constant.Role;
import com.Soo_Shinsa.constant.UserStatus;
import com.Soo_Shinsa.exception.InvalidInputException;
import com.Soo_Shinsa.user.model.User;
import com.Soo_Shinsa.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 같은 사용자가 동시에 포인트를 쓰는 상황 (H2, 실제 트랜잭션).
 * 모든 스레드가 잔액 1000 을 먼저 읽은 뒤 동시에 300씩 사용한다. 락이 없으면 다섯 건 모두 성공하고 잔액이 700 으로 남는다(이중 사용 + 갱신 유실).
 * PointService 의 SELECT ... FOR UPDATE 재조회로 세 건만 성공하고 잔액은 100 이어야 한다.
 */
@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pointlock;MODE=MySQL;LOCK_TIMEOUT=10000;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.hikari.connection-init-sql=SELECT 1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.jpa.properties.hibernate.auto_quote_keyword=true",
        "spring.jpa.show-sql=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PointService.class, QuerydslConfig.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED) // 각 스레드가 자기 트랜잭션으로 커밋해야 하므로 테스트 트랜잭션을 쓰지 않는다
class PointLockConcurrencyTest {
    @Autowired PointService pointService;
    @Autowired UserRepository userRepository;
    @Autowired PlatformTransactionManager txManager;

    @Test
    void 동시에_포인트를_써도_잔액을_넘겨_쓰거나_갱신이_유실되지_않는다() throws Exception {
        User u = User.builder().email("lock@test.com").password("pw").name("락").phoneNum("010-0000-0000")
                .status(UserStatus.ACTIVE).role(Role.CUSTOMER).build();
        u.addPoint(new BigDecimal("1000"));
        Long id = userRepository.save(u).getUserId();

        int threads = 5;
        CountDownLatch allRead = new CountDownLatch(threads);
        AtomicInteger ok = new AtomicInteger(), rejected = new AtomicInteger();
        TransactionTemplate tx = new TransactionTemplate(txManager);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            for (int i = 0; i < threads; i++) {
                pool.submit(() -> tx.executeWithoutResult(s -> {
                    User mine = userRepository.findById(id).orElseThrow(); // 락 없이 먼저 읽어 둔다 (updateOrder 의 findUser 와 같은 상황)
                    allRead.countDown();
                    try { allRead.await(5, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                    try {
                        pointService.use(mine, new BigDecimal("300"), new BigDecimal("10000"));
                        ok.incrementAndGet();
                    } catch (InvalidInputException e) {
                        rejected.incrementAndGet();
                    }
                }));
            }
            pool.shutdown();
            assertThat(pool.awaitTermination(30, TimeUnit.SECONDS)).isTrue();
        } finally {
            pool.shutdownNow();
        }

        assertThat(ok.get()).isEqualTo(3);
        assertThat(rejected.get()).isEqualTo(2);
        assertThat(userRepository.findById(id).orElseThrow().getPoint()).isEqualByComparingTo("100");
    }
}
