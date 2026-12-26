package com.lib;

import com.lib.common.BusinessException;
import com.lib.entity.Area;
import com.lib.entity.Building;
import com.lib.entity.Floor;
import com.lib.entity.Reservation;
import com.lib.entity.Seat;
import com.lib.mapper.ReservationMapper;
import com.lib.service.AreaService;
import com.lib.service.BuildingService;
import com.lib.service.FloorService;
import com.lib.service.SeatService;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * 事务与校验安全性回归测试。
 *
 * <p>覆盖「按最终落库值校验」与「删除前的业务保护」两类隐患，
 * 全部在事务内执行并回滚，不污染数据库原始数据。</p>
 */
@SpringBootTest
@Transactional(rollbackFor = Exception.class)
class TransactionSafetyTest {

    @Autowired
    private BuildingService buildingService;
    @Autowired
    private FloorService floorService;
    @Autowired
    private AreaService areaService;
    @Autowired
    private SeatService seatService;
    @Autowired
    private ReservationMapper reservationMapper;

    // ==================== 更新：按最终值校验 ====================

    @Test
    void updateAreaOnlyFloorIdStillChecksCodeUnique() {
        // 楼层 1 与楼层 2 下都有编码 A 的区域（种子数据 area 1 / area 3）
        Area patch = new Area();
        patch.setAreaId(1);
        patch.setFloorId(2);

        BusinessException ex = Assertions.assertThrows(BusinessException.class,
                () -> areaService.updateArea(patch));
        Assertions.assertTrue(ex.getMessage().contains("区域编码已存在"), ex.getMessage());
        // 校验失败后原值未被改动
        Assertions.assertEquals(1, areaService.getByIdOrThrow(1).getFloorId());
    }

    @Test
    void updateAreaOnlyNameStillSucceeds() {
        Area patch = new Area();
        patch.setAreaId(1);
        patch.setAreaName("改名后的自习区");

        Assertions.assertDoesNotThrow(() -> areaService.updateArea(patch));
        Assertions.assertEquals("改名后的自习区", areaService.getByIdOrThrow(1).getAreaName());
    }

    @Test
    void updateFloorOnlyBuildingIdStillChecksCodeUnique() {
        Floor patch = new Floor();
        patch.setFloorId(1);
        patch.setBuildingId(2); // 楼栋 2 下已有 floor1

        BusinessException ex = Assertions.assertThrows(BusinessException.class,
                () -> floorService.updateFloor(patch));
        Assertions.assertTrue(ex.getMessage().contains("楼层编码已存在"), ex.getMessage());
        Assertions.assertEquals(1, floorService.getByIdOrThrow(1).getBuildingId());
    }

    @Test
    void updateBuildingOnlyOpenTimeChecksFinalTimeRange() {
        Building patch = new Building();
        patch.setBuildingId(1L);
        patch.setOpenTime(LocalTime.of(23, 0)); // closeTime 不传，应取库里的 22:00

        BusinessException ex = Assertions.assertThrows(BusinessException.class,
                () -> buildingService.updateBuilding(patch));
        Assertions.assertTrue(ex.getMessage().contains("开放时间必须早于关闭时间"), ex.getMessage());
        Assertions.assertEquals(LocalTime.of(8, 0), buildingService.getByIdOrThrow(1L).getOpenTime());
    }

    @Test
    void updateSeatOnlyAreaIdStillChecksSeatNoUnique() {
        // 先腾开区域 3 的 a1 位置，让冲突只来自座位编号而非位置
        Seat movePos = new Seat();
        movePos.setSeatId(7L);
        movePos.setRowNum(50);
        seatService.updateSeat(movePos);

        Seat patch = new Seat();
        patch.setSeatId(1L);
        patch.setAreaId(3); // 区域 3 下已有座位编号 a1

        BusinessException ex = Assertions.assertThrows(BusinessException.class,
                () -> seatService.updateSeat(patch));
        Assertions.assertTrue(ex.getMessage().contains("座位编号已存在"), ex.getMessage());
        Assertions.assertEquals(1, seatService.getByIdOrThrow(1L).getAreaId());
    }

    // ==================== 删除：有效预约保护 ====================

    /** 造一个带有效预约的临时座位，返回座位ID。 */
    private Long createSeatWithActiveReservation(String suffix) {
        Seat seat = new Seat();
        seat.setAreaId(1);
        seat.setColLetter("z");
        seat.setRowNum(90 + suffix.hashCode() % 9);
        seat.setSeatNo("gz" + suffix);
        seat.setSeatCode("GUARD_TEST/" + suffix);
        seatService.createSeat(seat);

        Reservation reservation = new Reservation();
        reservation.setSeatId(seat.getSeatId());
        // 用一个不存在于 user 表的测试用户，避开 uk_user_active 唯一索引
        reservation.setUserId(999999L);
        reservation.setUsername("guard_tester");
        reservation.setReserveDate(LocalDate.now().plusDays(3));
        reservation.setPeriod("evening");
        reservation.setStatus(1);
        reservation.setActiveFlag(1);
        reservationMapper.insert(reservation);
        return seat.getSeatId();
    }

    private void assertRejectedByActiveReservation(RuntimeException ex) {
        Assertions.assertTrue(ex.getMessage().contains("有效预约"), ex.getMessage());
    }

    @Test
    void deleteSeatWithActiveReservationRejected() {
        Long seatId = createSeatWithActiveReservation("seat");
        RuntimeException ex = Assertions.assertThrows(BusinessException.class,
                () -> seatService.deleteSeat(seatId));
        assertRejectedByActiveReservation(ex);
        Assertions.assertNotNull(seatService.getByIdOrThrow(seatId));
    }

    @Test
    void deleteAreaWithActiveReservationRejected() {
        createSeatWithActiveReservation("area");
        RuntimeException ex = Assertions.assertThrows(BusinessException.class,
                () -> areaService.deleteArea(1));
        assertRejectedByActiveReservation(ex);
        Assertions.assertNotNull(areaService.getByIdOrThrow(1));
    }

    @Test
    void deleteFloorWithActiveReservationRejected() {
        createSeatWithActiveReservation("floor");
        RuntimeException ex = Assertions.assertThrows(BusinessException.class,
                () -> floorService.deleteFloor(1));
        assertRejectedByActiveReservation(ex);
        Assertions.assertNotNull(floorService.getByIdOrThrow(1));
    }

    @Test
    void deleteBuildingWithActiveReservationRejected() {
        createSeatWithActiveReservation("building");
        RuntimeException ex = Assertions.assertThrows(BusinessException.class,
                () -> buildingService.deleteBuilding(1L));
        assertRejectedByActiveReservation(ex);
        Assertions.assertNotNull(buildingService.getByIdOrThrow(1L));
    }

    @Test
    void deleteSeatWithoutReservationStillWorks() {
        Seat seat = new Seat();
        seat.setAreaId(1);
        seat.setColLetter("q");
        seat.setRowNum(88);
        seat.setSeatNo("q88");
        seat.setSeatCode("GUARD_TEST/clean");
        seatService.createSeat(seat);

        Assertions.assertDoesNotThrow(() -> seatService.deleteSeat(seat.getSeatId()));
        Assertions.assertThrows(RuntimeException.class,
                () -> seatService.getByIdOrThrow(seat.getSeatId()));
    }
}
