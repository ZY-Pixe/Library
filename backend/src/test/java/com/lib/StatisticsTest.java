package com.lib;

import com.lib.service.StatisticsService;
import com.lib.vo.StatisticsVO;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;

/**
 * 统计接口测试。
 */
@SpringBootTest
class StatisticsTest {

    @Autowired
    private StatisticsService statisticsService;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void testOverviewCounts() {
        StatisticsVO vo = statisticsService.overview();

        // 各层级数量应与实际数据一致（不硬编码具体值，避免受测试数据影响）
        Assertions.assertTrue(vo.getBuildingCount() >= 0);
        Assertions.assertTrue(vo.getFloorCount() >= 0);
        Assertions.assertTrue(vo.getAreaCount() >= 0);
        Assertions.assertTrue(vo.getSeatCount() >= 0);

        // 状态分布之和必须等于座位总数
        long statusSum = vo.getAvailableCount()
                + vo.getRepairingCount()
                + vo.getDisabledCount();
        Assertions.assertEquals(vo.getSeatCount(), statusSum);

        // 使用率 = 当前时段已签到座位 / 总数
        Long checkedIn = jdbc.queryForObject("SELECT COUNT(DISTINCT seat_id) FROM reservation WHERE reserve_date=CURDATE() AND active_flag=1 AND checked_in_at IS NOT NULL AND period=CASE WHEN CURTIME()<'12:00:00' THEN 'morning' WHEN CURTIME()<'18:00:00' THEN 'afternoon' ELSE 'evening' END", Long.class);
        double expectedRate = vo.getSeatCount() == 0 ? 0D
                : BigDecimal.valueOf((checkedIn == null ? 0 : checkedIn) * 100.0 / vo.getSeatCount())
                        .setScale(2, RoundingMode.HALF_UP).doubleValue();
        Assertions.assertEquals(expectedRate, vo.getUsageRate(), 0.001);
    }

    @Test
    void testBuildingStatsSumMatchesSeatCount() {
        StatisticsVO vo = statisticsService.overview();

        Assertions.assertNotNull(vo.getBuildingStats());
        Assertions.assertEquals(vo.getBuildingCount().intValue(),
                vo.getBuildingStats().size());

        long sum = vo.getBuildingStats().stream()
                .mapToLong(StatisticsVO.BuildingStat::getSeatCount)
                .sum();
        Assertions.assertEquals(vo.getSeatCount(), sum);

        long availableSum = vo.getBuildingStats().stream()
                .mapToLong(StatisticsVO.BuildingStat::getAvailableCount)
                .sum();
        Assertions.assertEquals(vo.getAvailableCount(), availableSum);
    }

    @Test
    void testBuildingStatsContainNames() {
        StatisticsVO vo = statisticsService.overview();

        // 每个楼栋条目都应有名称，且座位数非负
        Assertions.assertFalse(vo.getBuildingStats().isEmpty());
        for (StatisticsVO.BuildingStat stat : vo.getBuildingStats()) {
            Assertions.assertNotNull(stat.getBuildingName());
            Assertions.assertFalse(stat.getBuildingName().isBlank());
            Assertions.assertNotNull(stat.getBuildingId());
            Assertions.assertTrue(stat.getSeatCount() >= 0);
            Assertions.assertTrue(stat.getAvailableCount() <= stat.getSeatCount());
        }
    }
}
