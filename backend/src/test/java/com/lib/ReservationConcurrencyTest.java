package com.lib;

import com.lib.common.BusinessException;
import com.lib.common.LoginUser;
import com.lib.dto.ReservationCreateRequest;
import com.lib.service.EngagementService;
import com.lib.service.OperationsService;
import com.lib.service.ReservationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.IntFunction;

import static org.junit.jupiter.api.Assertions.*;

// 每个请求都独立提交，只允许在专用临时库运行。
@SpringBootTest
@EnabledIfEnvironmentVariable(named="SPRING_DATASOURCE_URL", matches="jdbc:mysql://.*/library_review_[a-f0-9]{12}.*")
class ReservationConcurrencyTest {
    private static final LocalDate DATE = LocalDate.of(2098, 5, 6);
    private static final int CLIENTS = 12;
    private static final long USER = 680000;
    @Autowired JdbcTemplate jdbc;
    @Autowired ReservationService reservations;
    @Autowired OperationsService operations;
    @Autowired EngagementService engagement;
    @Autowired PlatformTransactionManager transactions;
    private List<Long> seats;
    private boolean isolated;

    @BeforeEach void prepare() {
        String database = jdbc.queryForObject("SELECT DATABASE()", String.class);
        assertTrue(database != null && database.matches("library_review_[a-f0-9]{12}"));
        seats = jdbc.queryForList("SELECT seat_id FROM seat WHERE status=1 ORDER BY seat_id", Long.class);
        assertTrue(seats.size() >= 2);
        isolated = true;
        for (long id = USER; id < USER + CLIENTS; id++) {
            jdbc.update("INSERT INTO `user`(user_id,username,password,nickname) VALUES(?,?,'disabled','并发测试')", id, "race"+id);
            jdbc.update("INSERT INTO user_role(user_id, role_id) SELECT ?,role_id FROM role WHERE role_code='student'", id);
        }
    }

    @AfterEach void clean() {
        LoginUser.clear();
        if (!isolated) return;
        jdbc.update("DELETE FROM reservation_waitlist WHERE reserve_date IN (?,?)", DATE, DATE.plusDays(1));
        jdbc.update("DELETE FROM reservation WHERE reserve_date=?", DATE);
        jdbc.update("DELETE FROM operation_audit WHERE actor_id=? AND action='checkout'", 700000+seats.get(0));
        for (String table : List.of("user_notice", "user_reputation", "user_role", "`user`")) {
            jdbc.update("DELETE FROM " + table + " WHERE user_id>=? AND user_id<?", USER, USER+CLIENTS);
        }
    }

    private void login(long id) {
        LoginUser.set(new LoginUser(id, "race"+id, "race", List.of("student"), List.of("reservation:create")));
    }

    private <T> List<T> race(IntFunction<T> task) throws Exception {
        var pool = Executors.newFixedThreadPool(CLIENTS);
        var barrier = new CyclicBarrier(CLIENTS);
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (int i=0; i<CLIENTS; i++) {
                int client = i;
                futures.add(pool.submit(() -> {
                    try {
                        barrier.await(10, TimeUnit.SECONDS);
                        return task.apply(client);
                    } finally {
                        LoginUser.clear();
                    }
                }));
            }
            List<T> results = new ArrayList<>();
            for (Future<T> f : futures) results.add(f.get(20, TimeUnit.SECONDS));
            return results;
        } finally {
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        }
    }

    private long book(long user, long seat) {
        login(user);
        var request = new ReservationCreateRequest();
        request.setSeatId(seat);
        request.setReserveDate(DATE);
        return reservations.createReservation(request).getReservationId();
    }

    private boolean tryBook(long user, long seat) {
        try {
            book(user, seat);
            return true;
        } catch (BusinessException e) {
            assertTrue(e.getMessage().contains("已被预约") || e.getMessage().contains("已被你预约") || e.getMessage().contains("取消当前座位"), e.getMessage());
            return false;
        }
    }

    private String join(long user, long seat) {
        login(user);
        return (String)operations.act(seat == 0 ? "wait-global" : "wait",
                Map.of("date", DATE.toString(), "seatId", seat)).get("status");
    }

    private int count(String sql, Object... args) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + sql, Integer.class, args);
    }

    @Test void oneSeatHasOneWinnerEvenAcrossLegacyPeriods() throws Exception {
        long seat = seats.get(0);
        var wins = race(i -> tryBook(USER+i, seat));
        assertEquals(1, wins.stream().filter(Boolean::booleanValue).count());
        assertEquals(1, count("reservation WHERE seat_id=? AND reserve_date=? AND active_flag=1", seat, DATE));
        assertThrows(DuplicateKeyException.class, () -> jdbc.update("""
            INSERT INTO reservation(seat_id,user_id,username,reserve_date,period)
            VALUES(?,690000,'legacy',?,'morning')
            """, seat, DATE));
    }

    @Test void sameUserCannotGrabMultipleSeats() throws Exception {
        var wins = race(i -> tryBook(USER, seats.get(i % seats.size())));
        assertEquals(1, wins.stream().filter(Boolean::booleanValue).count());
        assertEquals(1, count("reservation WHERE user_id=? AND active_flag=1", USER));
    }

    @ParameterizedTest @ValueSource(booleans = {true,false})
    void applicationLocksAllowUnrelatedBooking(boolean queued) throws Exception {
        if (queued) {
            jdbc.update("""
                    INSERT INTO reservation_waitlist(user_id,seat_id,reserve_date,period)
                    VALUES(?,?,?,'allday'),(?,?,?,'allday')
                    """, USER, seats.get(0), DATE.plusDays(1), USER+1, seats.get(1), DATE.plusDays(1));
        }
        var pool = Executors.newSingleThreadExecutor();
        try {
            var transaction = new TransactionTemplate(transactions);
            transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
            transaction.executeWithoutResult(status -> {
                // 在插入前暂停，单独验证业务锁是否阻塞另一个座位。
                operations.prepareReservation(seats.get(0), DATE, USER);
                var second = pool.submit(() -> {
                    try { return book(USER+1, seats.get(1)); }
                    finally { LoginUser.clear(); }
                });
                assertTrue(assertDoesNotThrow(() -> second.get(5, TimeUnit.SECONDS)) > 0);
                book(USER, seats.get(0));
            });
            assertEquals(2, count("reservation WHERE reserve_date=? AND active_flag=1", DATE));
            assertEquals(queued ? 2 : 0, count("reservation_waitlist WHERE reserve_date=? AND status='cancelled'", DATE.plusDays(1)));
        } finally {
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        }
    }

    @Test void concurrentDifferentSeatsCanBeBookedAndRebooked() throws Exception {
        assertTrue(seats.size() >= CLIENTS);
        var ids = race(i -> book(USER+i, seats.get(i)));
        assertEquals(CLIENTS, ids.stream().distinct().count());
        for (int i=0; i<CLIENTS; i++) {
            login(USER+i);
            reservations.cancelReservation(ids.get(i));
        }
        // 使用刚释放的索引键并发换座，所有事务按实际业务流程自行提交。
        var next = race(i -> book(USER+i, seats.get((i+1) % CLIENTS)));
        assertEquals(CLIENTS, next.stream().distinct().count());
        assertEquals(CLIENTS, count("reservation WHERE reserve_date=? AND active_flag=1", DATE));
        assertEquals(CLIENTS, count("reservation WHERE reserve_date=? AND status=2 AND active_flag IS NULL", DATE));
    }

    @Test void simultaneousDuplicateJoinsKeepOnePlaceAndOneNotification() throws Exception {
        long seat = seats.get(0);
        long id = book(USER, seat);
        assertTrue(race(i -> join(USER+1, seat)).stream().allMatch("waiting"::equals));
        assertEquals(1, count("reservation_waitlist WHERE user_id=? AND status='waiting'", USER+1));
        assertEquals("waiting", join(USER+2, seat));
        login(USER);
        reservations.cancelReservation(id);
        assertEquals(1, count("reservation_waitlist WHERE user_id=? AND status='claimed'", USER+1));
        assertEquals(1, count("user_notice WHERE user_id=? AND title='候补预约成功'", USER+1));
        assertEquals(1, count("reservation_waitlist WHERE user_id=? AND status='waiting'", USER+2));
    }

    @ParameterizedTest @ValueSource(booleans = {true,false})
    void releaseRespectsMixedQueueEvenDuringDirectBookings(boolean globalFirst) throws Exception {
        long seat = seats.get(0);
        long id = book(USER, seat);
        jdbc.update("""
                INSERT INTO reservation(seat_id,user_id,username,reserve_date,period)
                SELECT seat_id,700000+seat_id,'occupied',?,'allday' FROM seat WHERE seat_id<>?
                """, DATE, seat);
        assertEquals("waiting", join(USER+1, globalFirst ? 0 : seat));
        assertEquals("waiting", join(USER+2, globalFirst ? seat : 0));
        var results = race(i -> {
            if (i==0) {
                login(USER);
                reservations.cancelReservation(id);
                return false;
            }
            return tryBook(USER+i, seat);
        });
        assertFalse(results.contains(true));
        assertEquals(1, count("reservation WHERE user_id=? AND seat_id=? AND active_flag=1", USER+1, seat));
        assertEquals(1, count("reservation_waitlist WHERE user_id=? AND status='waiting'", USER+2));
        assertEquals(1, count("user_notice WHERE user_id=? AND title='候补预约成功'", USER+1));
    }

    @Test void concurrentMixedJoinsGetOneSeatInQueueOrderOnCheckout() throws Exception {
        jdbc.update("""
                INSERT INTO reservation(seat_id,user_id,username,reserve_date,period,checked_in_at)
                SELECT seat_id,700000+seat_id,'occupied',?,'allday',NOW() FROM seat
                """, DATE);
        long seat = seats.get(0);
        long id = jdbc.queryForObject("SELECT reservation_id FROM reservation WHERE seat_id=? AND reserve_date=?",
                Long.class, seat, DATE);
        var joins = race(i -> join(USER+i, i%2 == 0 ? 0 : seat));
        assertTrue(joins.stream().allMatch("waiting"::equals));
        long head = jdbc.queryForObject("""
                SELECT user_id FROM reservation_waitlist WHERE reserve_date=?
                ORDER BY created_at,id LIMIT 1
                """, Long.class, DATE);
        race(i -> {
            if (i==0) {
                login(700000+seat);
                operations.act("checkout", Map.of("reservationId", id));
            } else {
                operations.allocateWaitlist(DATE);
            }
            return true;
        });
        assertEquals(1, count("reservation WHERE seat_id=? AND user_id=? AND active_flag=1", seat, head));
        assertEquals(1, count("user_notice WHERE user_id=? AND title='候补预约成功'", head));
        assertEquals(CLIENTS-1, count("reservation_waitlist WHERE reserve_date=? AND status='waiting'", DATE));
    }

    @Test void concurrentTimeoutSweepsReleaseOnceAndNotifyOnce() throws Exception {
        for (int i=0; i<2; i++) {
            long id = book(USER+i, seats.get(i));
            assertEquals("waiting", join(USER+2+i, seats.get(i)));
            jdbc.update("UPDATE reservation SET created_at=DATE_SUB(NOW(),INTERVAL 2 HOUR) WHERE reservation_id=?", id);
        }
        race(i -> {
            engagement.processCheckInDeadlines();
            return true;
        });
        for (int i=0; i<2; i++) {
            assertEquals(1, count("reservation WHERE user_id=? AND status=4 AND active_flag IS NULL", USER+i));
            assertEquals(1, count("user_notice WHERE user_id=? AND title='预约违约'", USER+i));
            assertEquals(1, count("user_notice WHERE user_id=? AND title='候补预约成功'", USER+2+i));
            assertEquals(1, count("reservation WHERE user_id=? AND seat_id=? AND active_flag=1", USER+2+i, seats.get(i)));
        }
    }

    @Test void cancelledAndRejoinedEntryMovesBehindExistingWaiter() {
        long seat = seats.get(0);
        long id = book(USER, seat);
        assertEquals("waiting", join(USER+1, seat));
        long first = jdbc.queryForObject("SELECT id FROM reservation_waitlist WHERE user_id=?", Long.class, USER+1);
        operations.act("unwait", Map.of("id", first));
        assertEquals("waiting", join(USER+2, seat));
        assertEquals("waiting", join(USER+1, seat));
        login(USER);
        reservations.cancelReservation(id);
        assertEquals(1, count("reservation WHERE user_id=? AND active_flag=1", USER+2));
        assertEquals(1, count("reservation_waitlist WHERE user_id=? AND status='waiting'", USER+1));
    }

    @Test void sameAccountRacingJoinAndDirectBookingCannotKeepBoth() throws Exception {
        long occupied = seats.get(0);
        book(USER, occupied);
        race(i -> {
            if (i%2 == 0) return tryBook(USER+1, seats.get(1));
            try { join(USER+1, occupied); }
            catch (BusinessException e) { assertTrue(e.getMessage().contains("已有有效预约")); }
            return false;
        });
        assertEquals(1, count("reservation WHERE user_id=? AND active_flag=1", USER+1));
        assertEquals(0, count("reservation_waitlist WHERE user_id=? AND status='waiting'", USER+1));
    }
}
