package com.lib;

import com.lib.dto.AreaQuery;
import com.lib.dto.FloorQuery;
import com.lib.dto.PageQuery;
import com.lib.dto.SeatQuery;
import com.lib.entity.Area;
import com.lib.entity.Building;
import com.lib.entity.Floor;
import com.lib.entity.Seat;
import com.lib.service.AreaService;
import com.lib.service.BuildingService;
import com.lib.service.FloorService;
import com.lib.service.SeatService;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalTime;
import java.util.List;

/**
 * 图书座位预约管理系统 CRUD 集成测试。
 *
 * <p>全部方法在事务中执行并在结束时回滚，不会污染数据库原始数据。</p>
 */
@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@Transactional(rollbackFor = Exception.class)
class LibraryCrudTest {

    @Autowired
    private BuildingService buildingService;
    @Autowired
    private FloorService floorService;
    @Autowired
    private AreaService areaService;
    @Autowired
    private SeatService seatService;

    // ==================== 楼栋 ====================

    @Test
    @Order(1)
    void testCreateBuilding() {
        Building building = new Building();
        building.setBuildingCode("TEST_B1");
        building.setBuildingName("测试楼栋");
        building.setAddress("测试地址");
        buildingService.createBuilding(building);
        Assertions.assertNotNull(building.getBuildingId());
        Assertions.assertEquals(1, building.getStatus());
        Assertions.assertEquals(LocalTime.of(8, 0), building.getOpenTime());
    }

    @Test
    @Order(2)
    void testBuildingCodeDuplicateRejected() {
        Building building = new Building();
        building.setBuildingCode("building1");
        building.setBuildingName("重复楼栋");
        Assertions.assertThrows(RuntimeException.class, () -> buildingService.createBuilding(building));
    }

    @Test
    @Order(3)
    void testPageBuilding() {
        PageQuery query = new PageQuery();
        query.setPageNum(1L);
        query.setPageSize(10L);
        Assertions.assertTrue(buildingService.pageBuilding(query).getTotal() >= 2);
    }

    @Test
    @Order(4)
    void testGetBuildingById() {
        Building building = buildingService.getByIdOrThrow(1L);
        Assertions.assertEquals("building1", building.getBuildingCode());
    }

    @Test
    @Order(5)
    void testGetBuildingNotFound() {
        Assertions.assertThrows(RuntimeException.class, () -> buildingService.getByIdOrThrow(999999L));
    }

    @Test
    @Order(6)
    void testUpdateBuilding() {
        Building building = new Building();
        building.setBuildingId(1L);
        building.setBuildingName("改名后的总馆");
        buildingService.updateBuilding(building);
        Assertions.assertEquals("改名后的总馆", buildingService.getByIdOrThrow(1L).getBuildingName());
    }

    @Test
    @Order(7)
    void testBuildingTimeRangeInvalid() {
        Building building = new Building();
        building.setBuildingCode("TEST_B2");
        building.setBuildingName("时间异常楼栋");
        building.setOpenTime(LocalTime.of(22, 0));
        building.setCloseTime(LocalTime.of(8, 0));
        Assertions.assertThrows(RuntimeException.class, () -> buildingService.createBuilding(building));
    }

    // ==================== 楼层 ====================

    @Test
    @Order(8)
    void testCreateFloor() {
        Floor floor = new Floor();
        floor.setBuildingId(1);
        floor.setFloorCode("TEST_F1");
        floor.setFloorName("测试楼层");
        floorService.createFloor(floor);
        Assertions.assertNotNull(floor.getFloorId());
    }

    @Test
    @Order(9)
    void testFloorBuildingNotFound() {
        Floor floor = new Floor();
        floor.setBuildingId(999999);
        floor.setFloorCode("TEST_F2");
        floor.setFloorName("孤儿楼层");
        Assertions.assertThrows(RuntimeException.class, () -> floorService.createFloor(floor));
    }

    @Test
    @Order(10)
    void testFloorCodeDuplicateInSameBuilding() {
        Floor floor = new Floor();
        floor.setBuildingId(1);
        floor.setFloorCode("floor1");
        floor.setFloorName("重复楼层");
        Assertions.assertThrows(RuntimeException.class, () -> floorService.createFloor(floor));
    }

    @Test
    @Order(11)
    void testPageFloor() {
        FloorQuery query = new FloorQuery();
        query.setBuildingId(1);
        Assertions.assertEquals(3, floorService.pageFloor(query).getTotal());
    }

    // ==================== 区域 ====================

    @Test
    @Order(12)
    void testCreateArea() {
        Area area = new Area();
        area.setFloorId(1);
        area.setAreaCode("TEST_A");
        area.setAreaName("测试区域");
        areaService.createArea(area);
        Assertions.assertNotNull(area.getAreaId());
    }

    @Test
    @Order(13)
    void testAreaFloorNotFound() {
        Area area = new Area();
        area.setFloorId(999999);
        area.setAreaCode("TEST_A2");
        area.setAreaName("孤儿区域");
        Assertions.assertThrows(RuntimeException.class, () -> areaService.createArea(area));
    }

    @Test
    @Order(14)
    void testPageArea() {
        AreaQuery query = new AreaQuery();
        query.setFloorId(1);
        Assertions.assertEquals(2, areaService.pageArea(query).getTotal());
    }

    // ==================== 座位 ====================

    @Test
    @Order(15)
    void testCreateSeat() {
        Seat seat = new Seat();
        seat.setAreaId(1);
        seat.setColLetter("z");
        seat.setRowNum(99);
        seat.setSeatNo("z99");
        seat.setSeatCode("TEST/z99");
        seatService.createSeat(seat);
        Assertions.assertNotNull(seat.getSeatId());
        Assertions.assertEquals(1, seat.getStatus());
    }

    @Test
    @Order(16)
    void testSeatCodeDuplicate() {
        Seat seat = new Seat();
        seat.setAreaId(1);
        seat.setColLetter("y");
        seat.setRowNum(98);
        seat.setSeatNo("y98");
        seat.setSeatCode("building1/floor1/A/a1");
        Assertions.assertThrows(RuntimeException.class, () -> seatService.createSeat(seat));
    }

    @Test
    @Order(17)
    void testSeatPositionDuplicate() {
        Seat seat = new Seat();
        seat.setAreaId(1);
        seat.setColLetter("a");
        seat.setRowNum(1);
        seat.setSeatNo("dup");
        seat.setSeatCode("TEST/dup");
        Assertions.assertThrows(RuntimeException.class, () -> seatService.createSeat(seat));
    }

    @Test
    @Order(18)
    void testPageSeat() {
        SeatQuery query = new SeatQuery();
        query.setAreaId(1);
        Assertions.assertEquals(6, seatService.pageSeat(query).getTotal());
    }

    @Test
    @Order(19)
    void testUpdateSeat() {
        Seat seat = new Seat();
        seat.setSeatId(1L);
        seat.setStatus(2);
        seat.setRemark("已预约");
        seatService.updateSeat(seat);
        Seat updated = seatService.getByIdOrThrow(1L);
        Assertions.assertEquals(2, updated.getStatus());
        Assertions.assertEquals("已预约", updated.getRemark());
    }

    @Test
    @Order(20)
    void testDeleteSeat() {
        seatService.deleteSeat(1L);
        Assertions.assertThrows(RuntimeException.class, () -> seatService.getByIdOrThrow(1L));
    }

    @Test
    @Order(21)
    void testListSeatDetail() {
        SeatQuery query = new SeatQuery();
        List<?> list = seatService.listSeatDetail(query);
        // 联表查询应能返回数据，且数量不超过座位总数
        Assertions.assertNotNull(list);
        Assertions.assertTrue(list.size() <= 31);
    }

    @Test
    @Order(22)
    void testBuildingTree() {
        List<?> tree = buildingService.tree();
        // 树结构至少包含根节点
        Assertions.assertNotNull(tree);
        Assertions.assertFalse(tree.isEmpty());
    }
}
