package com.lib;

import com.lib.entity.Building;
import com.lib.entity.Seat;
import com.lib.service.BuildingService;
import com.lib.service.SeatService;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 逻辑删除行为验证（事务内执行并回滚，不污染数据）。
 */
@SpringBootTest
@Transactional(rollbackFor = Exception.class)
class LogicDeleteTest {

    @Autowired
    private BuildingService buildingService;
    @Autowired
    private SeatService seatService;

    @Test
    void testDeleteMarksTimestamp() {
        Building b = new Building();
        b.setBuildingCode("LD_TEST_1");
        b.setBuildingName("逻辑删除测试");
        buildingService.createBuilding(b);
        Long id = b.getBuildingId();
        Assertions.assertNotNull(id);

        buildingService.deleteBuilding(id);

        // 逻辑删除后查不到
        Assertions.assertThrows(RuntimeException.class, () -> buildingService.getByIdOrThrow(id));
    }

    @Test
    void testRecreateSameCodeAfterSoftDelete() {
        Building b1 = new Building();
        b1.setBuildingCode("LD_TEST_2");
        b1.setBuildingName("待删除楼栋");
        buildingService.createBuilding(b1);
        buildingService.deleteBuilding(b1.getBuildingId());

        // 软删后应能重建同编码
        Building b2 = new Building();
        b2.setBuildingCode("LD_TEST_2");
        b2.setBuildingName("重建楼栋");
        Assertions.assertDoesNotThrow(() -> buildingService.createBuilding(b2));
        Assertions.assertNotEquals(b1.getBuildingId(), b2.getBuildingId());
    }

    @Test
    void testAutoFillTimestamps() {
        Building b = new Building();
        b.setBuildingCode("LD_TEST_3");
        b.setBuildingName("时间戳测试");
        buildingService.createBuilding(b);
        Assertions.assertNotNull(b.getCreatedAt());
        Assertions.assertNotNull(b.getUpdatedAt());
        Assertions.assertNotNull(b.getDeleted());
        Assertions.assertEquals(1970, b.getDeleted().getYear());
    }

    @Test
    void testSeatLogicDelete() {
        Seat s = new Seat();
        s.setAreaId(1);
        s.setColLetter("w");
        s.setRowNum(77);
        s.setSeatNo("w77");
        s.setSeatCode("LD_TEST/w77");
        seatService.createSeat(s);
        seatService.deleteSeat(s.getSeatId());
        Assertions.assertThrows(RuntimeException.class, () -> seatService.getByIdOrThrow(s.getSeatId()));
    }
}
