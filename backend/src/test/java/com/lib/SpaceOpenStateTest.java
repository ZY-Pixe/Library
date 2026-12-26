package com.lib;

import com.lib.common.BusinessException;
import com.lib.common.LoginUser;
import com.lib.common.PermissionCodes;
import com.lib.common.SpaceOpenState;
import com.lib.component.SpaceOpenGuard;
import com.lib.dto.ReservationCreateRequest;
import com.lib.entity.Area;
import com.lib.entity.Building;
import com.lib.entity.Floor;
import com.lib.entity.Seat;
import com.lib.mapper.AreaMapper;
import com.lib.mapper.BuildingMapper;
import com.lib.mapper.FloorMapper;
import com.lib.mapper.SeatMapper;
import com.lib.service.AreaService;
import com.lib.service.ReservationService;
import com.lib.vo.SeatMapVO;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * 开放时间继承与关闭级联测试。
 *
 * <p>覆盖两条规则：</p>
 * <ol>
 *     <li><b>时间一致</b>：楼栋是唯一时间源，楼层、区域、座位全部继承楼栋的开闭时间；
 *         预约时段按楼栋的开放窗口裁剪。</li>
 *     <li><b>关闭级联</b>：楼栋停用 → 楼层、区域、座位全部关闭；
 *         楼层停用 → 区域、座位关闭；区域停用 → 座位关闭。</li>
 * </ol>
 *
 * <p>全部方法在事务中执行并回滚，不污染数据库原始数据。</p>
 */
@SpringBootTest
@Transactional(rollbackFor = Exception.class)
class SpaceOpenStateTest {

    @Autowired
    private ReservationService reservationService;
    @Autowired
    private SeatMapper seatMapper;
    @Autowired
    private AreaMapper areaMapper;
    @Autowired
    private FloorMapper floorMapper;
    @Autowired
    private BuildingMapper buildingMapper;
    @Autowired
    private SpaceOpenGuard openGuard;
    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Autowired
    private AreaService areaService;
    @Autowired
    private com.lib.service.FloorService floorService;

    @BeforeEach
    void setUp() {
        LoginUser.set(new LoginUser(9500L, "open_test", "open_test",
                List.of("student"), List.of(PermissionCodes.RESERVATION_CREATE)));
    }

    /**
     * 取一个可用座位及其完整链路（区域 → 楼层 → 楼栋）。
     */
    private record Chain(Seat seat, Area area, Floor floor, Building building) {
    }

    private Chain pickChain() {
        for (Seat seat : seatMapper.selectList(null)) {
            if (seat.getStatus() == null || seat.getStatus() != 1) {
                continue;
            }
            Area area = areaMapper.selectById(seat.getAreaId());
            if (area == null) {
                continue;
            }
            Floor floor = floorMapper.selectById(area.getFloorId());
            if (floor == null) {
                continue;
            }
            Building building = buildingMapper.selectById(floor.getBuildingId());
            if (building != null) {
                return new Chain(seat, area, floor, building);
            }
        }
        throw new IllegalStateException("没有可用座位");
    }

    private ReservationCreateRequest buildRequest(Seat seat, String period) {
        ReservationCreateRequest request = new ReservationCreateRequest();
        request.setSeatId(seat.getSeatId());
        request.setReserveDate(LocalDate.now().plusDays(1));
        request.setPeriod(period);
        return request;
    }

    // ==================== 时间继承 ====================

    /**
     * 楼层、区域、座位的开放时间都等于所属楼栋的时间。
     */
    @Test
    void floorAreaAndSeatInheritBuildingOpenHours() {
        Chain chain = pickChain();

        SpaceOpenState bySeat = openGuard.resolveBySeat(chain.seat().getSeatId());
        SpaceOpenState byArea = openGuard.resolveByArea(chain.area().getAreaId());
        SpaceOpenState byFloor = openGuard.resolveByFloor(chain.floor().getFloorId());

        Assertions.assertNotNull(bySeat);
        Assertions.assertEquals(chain.building().getOpenTime(), bySeat.getOpenTime());
        Assertions.assertEquals(chain.building().getCloseTime(), bySeat.getCloseTime());
        Assertions.assertEquals(bySeat.getOpenTime(), byArea.getOpenTime());
        Assertions.assertEquals(bySeat.getCloseTime(), byArea.getCloseTime());
        Assertions.assertEquals(bySeat.getOpenTime(), byFloor.getOpenTime());
        Assertions.assertEquals(bySeat.getCloseTime(), byFloor.getCloseTime());
    }

    /**
     * 列表接口返回的楼层、区域开闭时间同样继承自楼栋。
     */
    @Test
    void listReturnsInheritedOpenHours() {
        Chain chain = pickChain();

        com.lib.dto.FloorQuery floorQuery = new com.lib.dto.FloorQuery();
        floorQuery.setBuildingId(chain.floor().getBuildingId());
        var floorPage = floorService.pageFloor(floorQuery);
        Floor listed = floorPage.getRecords().stream()
                .filter(f -> f.getFloorId().equals(chain.floor().getFloorId()))
                .findFirst()
                .orElseThrow();
        Assertions.assertEquals(chain.building().getOpenTime(), listed.getOpenTime());
        Assertions.assertEquals(chain.building().getCloseTime(), listed.getCloseTime());

        com.lib.dto.AreaQuery areaQuery = new com.lib.dto.AreaQuery();
        areaQuery.setFloorId(chain.floor().getFloorId());
        var areaPage = areaService.pageArea(areaQuery);
        Area listedArea = areaPage.getRecords().stream()
                .filter(a -> a.getAreaId().equals(chain.area().getAreaId()))
                .findFirst()
                .orElseThrow();
        Assertions.assertEquals(chain.building().getOpenTime(), listedArea.getOpenTime());
        Assertions.assertEquals(chain.building().getCloseTime(), listedArea.getCloseTime());
    }

    // ==================== 关闭级联 ====================

    /**
     * 楼栋停用 → 其下楼层、区域、座位全部关闭。
     */
    @Test
    void buildingClosedCascadesToFloorAreaSeat() {
        Chain chain = pickChain();
        chain.building().setStatus(0);
        buildingMapper.updateById(chain.building());

        SpaceOpenState byFloor = openGuard.resolveByFloor(chain.floor().getFloorId());
        SpaceOpenState byArea = openGuard.resolveByArea(chain.area().getAreaId());
        SpaceOpenState bySeat = openGuard.resolveBySeat(chain.seat().getSeatId());

        Assertions.assertTrue(byFloor.getClosed(), "楼栋停用时楼层应关闭");
        Assertions.assertTrue(byArea.getClosed(), "楼栋停用时区域应关闭");
        Assertions.assertTrue(bySeat.getClosed(), "楼栋停用时座位应关闭");
        Assertions.assertTrue(byFloor.getClosedReason().contains("楼栋"), byFloor.getClosedReason());

        // 楼层列表的有效状态也应体现为关闭
        com.lib.dto.FloorQuery floorQuery = new com.lib.dto.FloorQuery();
        floorQuery.setBuildingId(chain.floor().getBuildingId());
        var floorPage = floorService.pageFloor(floorQuery);
        Floor listed = floorPage.getRecords().stream()
                .filter(f -> f.getFloorId().equals(chain.floor().getFloorId()))
                .findFirst()
                .orElseThrow();
        Assertions.assertEquals(0, listed.getEffectiveStatus());
    }

    /**
     * 楼层停用 → 其下区域、座位关闭（楼栋本身仍开放）。
     */
    @Test
    void floorClosedCascadesToAreaAndSeat() {
        Chain chain = pickChain();
        chain.floor().setStatus(0);
        floorMapper.updateById(chain.floor());

        SpaceOpenState byArea = openGuard.resolveByArea(chain.area().getAreaId());
        SpaceOpenState bySeat = openGuard.resolveBySeat(chain.seat().getSeatId());

        Assertions.assertTrue(byArea.getClosed(), "楼层停用时区域应关闭");
        Assertions.assertTrue(bySeat.getClosed(), "楼层停用时座位应关闭");
        Assertions.assertTrue(byArea.getClosedReason().contains("楼层"), byArea.getClosedReason());
    }

    /**
     * 区域停用 → 其下座位关闭。
     */
    @Test
    void areaClosedCascadesToSeat() {
        Chain chain = pickChain();
        chain.area().setStatus(0);
        areaMapper.updateById(chain.area());

        SpaceOpenState bySeat = openGuard.resolveBySeat(chain.seat().getSeatId());
        Assertions.assertTrue(bySeat.getClosed(), "区域停用时座位应关闭");
        Assertions.assertTrue(bySeat.getClosedReason().contains("区域"), bySeat.getClosedReason());
    }

    // ==================== 预约校验 ====================

    /**
     * 楼栋停用后，其下座位不能预约。
     */
    @Test
    void cannotReserveWhenBuildingClosed() {
        Chain chain = pickChain();
        chain.building().setStatus(0);
        buildingMapper.updateById(chain.building());

        BusinessException ex = Assertions.assertThrows(BusinessException.class,
                () -> reservationService.createReservation(buildRequest(chain.seat(), "morning")));
        Assertions.assertTrue(ex.getMessage().contains("楼栋"), ex.getMessage());
    }

    /**
     * 楼层停用后，其下座位不能预约。
     */
    @Test
    void cannotReserveWhenFloorClosed() {
        Chain chain = pickChain();
        chain.floor().setStatus(0);
        floorMapper.updateById(chain.floor());

        BusinessException ex = Assertions.assertThrows(BusinessException.class,
                () -> reservationService.createReservation(buildRequest(chain.seat(), "morning")));
        Assertions.assertTrue(ex.getMessage().contains("楼层"), ex.getMessage());
    }

    /**
     * 区域停用后，其下座位不能预约。
     */
    @Test
    void cannotReserveWhenAreaClosed() {
        Chain chain = pickChain();
        chain.area().setStatus(0);
        areaMapper.updateById(chain.area());

        BusinessException ex = Assertions.assertThrows(BusinessException.class,
                () -> reservationService.createReservation(buildRequest(chain.seat(), "morning")));
        Assertions.assertTrue(ex.getMessage().contains("区域"), ex.getMessage());
    }

    @Test
    void bookingUsesWholeBuildingOpeningWindow() {
        Chain chain = pickChain();
        chain.building().setOpenTime(LocalTime.of(9, 30));
        chain.building().setCloseTime(LocalTime.of(17, 15));
        buildingMapper.updateById(chain.building());

        var request = buildRequest(chain.seat(), null);
        SeatMapVO map = reservationService.getSeatMap(chain.area().getAreaId(), request.getReserveDate(), null);
        Assertions.assertEquals(1, map.getPeriodOptions().size());
        Assertions.assertEquals("全天 09:30-17:15", map.getPeriodOptions().get(0).label());
        var booking = reservationService.createReservation(request);
        Assertions.assertEquals("allday", booking.getPeriod());
    }

    @Test
    void legacyPeriodBookingBlocksWholeSeatDate() {
        Chain chain = pickChain();
        var request = buildRequest(chain.seat(), "afternoon");
        var booking = reservationService.createReservation(request);
        jdbc.update("UPDATE reservation SET period='afternoon' WHERE reservation_id=?", booking.getReservationId());
        LoginUser.set(new LoginUser(9501L, "other", "other", List.of("student"),
                List.of(PermissionCodes.RESERVATION_CREATE)));
        request.setPeriod("morning");
        Assertions.assertThrows(BusinessException.class, () -> reservationService.createReservation(request));
    }

    /**
     * 座位图返回继承的开闭时间与关闭状态，座位格子的可预约标记同步生效。
     */
    @Test
    void seatMapReflectsOpenHoursAndClosedState() {
        Chain chain = pickChain();
        chain.building().setOpenTime(LocalTime.of(8, 0));
        chain.building().setCloseTime(LocalTime.of(12, 0));
        buildingMapper.updateById(chain.building());

        SeatMapVO vo = reservationService.getSeatMap(chain.area().getAreaId(),
                LocalDate.now().plusDays(1), "evening");

        Assertions.assertEquals(chain.building().getOpenTime(), vo.getOpenTime());
        Assertions.assertEquals(chain.building().getCloseTime(), vo.getCloseTime());
        Assertions.assertFalse(vo.getPeriodCovered(), "晚间时段应不在开放时间内");
        Assertions.assertNotNull(vo.getPeriodUnavailableReason());
        Assertions.assertFalse(vo.getSeats().isEmpty());
        for (SeatMapVO.SeatCellVO cell : vo.getSeats()) {
            Assertions.assertFalse(cell.getBookable(), "时段不可用时座位应不可预约");
            Assertions.assertNotNull(cell.getUnavailableReason());
        }
    }

    /**
     * 区域关闭时，座位图整体标记为关闭。
     */
    @Test
    void seatMapMarksAreaClosed() {
        Chain chain = pickChain();
        chain.area().setStatus(0);
        areaMapper.updateById(chain.area());

        SeatMapVO vo = reservationService.getSeatMap(chain.area().getAreaId(),
                LocalDate.now().plusDays(1), "morning");

        Assertions.assertTrue(vo.getClosed(), "区域停用后座位图应标记为关闭");
        Assertions.assertNotNull(vo.getClosedReason());
        for (SeatMapVO.SeatCellVO cell : vo.getSeats()) {
            Assertions.assertFalse(cell.getBookable());
        }
    }
}
