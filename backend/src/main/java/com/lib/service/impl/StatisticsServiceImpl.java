package com.lib.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lib.entity.Area;
import com.lib.entity.Building;
import com.lib.entity.Floor;
import com.lib.entity.Seat;
import com.lib.mapper.AreaMapper;
import com.lib.mapper.BuildingMapper;
import com.lib.mapper.FloorMapper;
import com.lib.mapper.SeatMapper;
import com.lib.service.StatisticsService;
import com.lib.vo.StatisticsVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 统计服务实现。
 */
@Service
@RequiredArgsConstructor
public class StatisticsServiceImpl implements StatisticsService {

    /** 座位状态：可用 */
    private static final int STATUS_AVAILABLE = 1;
    /** 座位状态：维修中 */
    private static final int STATUS_REPAIRING = 2;
    /** 座位状态：停用 */
    private static final int STATUS_DISABLED = 3;

    private final BuildingMapper buildingMapper;
    private final FloorMapper floorMapper;
    private final AreaMapper areaMapper;
    private final SeatMapper seatMapper;
    private final JdbcTemplate jdbc;

    @Override
    public StatisticsVO overview() {
        StatisticsVO vo = new StatisticsVO();

        List<Building> buildings = buildingMapper.selectList(new LambdaQueryWrapper<Building>()
                .orderByAsc(Building::getSort).orderByAsc(Building::getBuildingId));
        List<Floor> floors = floorMapper.selectList(new LambdaQueryWrapper<Floor>()
                .orderByAsc(Floor::getSort));
        List<Area> areas = areaMapper.selectList(new LambdaQueryWrapper<Area>()
                .orderByAsc(Area::getSort));
        List<Seat> seats = seatMapper.selectList(new LambdaQueryWrapper<Seat>());

        vo.setBuildingCount((long) buildings.size());
        vo.setFloorCount((long) floors.size());
        vo.setAreaCount((long) areas.size());
        vo.setSeatCount((long) seats.size());

        long available = seats.stream().filter(s -> s.getStatus() != null && s.getStatus() == STATUS_AVAILABLE).count();
        long repairing = seats.stream().filter(s -> s.getStatus() != null && s.getStatus() == STATUS_REPAIRING).count();
        long disabled = seats.stream().filter(s -> s.getStatus() != null && s.getStatus() == STATUS_DISABLED).count();
        vo.setAvailableCount(available);
        vo.setRepairingCount(repairing);
        vo.setDisabledCount(disabled);

        // 使用率按当前时段已签到的座位计算。
        Long checkedIn = jdbc.queryForObject("SELECT COUNT(DISTINCT seat_id) FROM reservation WHERE reserve_date=CURDATE() AND active_flag=1 AND checked_in_at IS NOT NULL AND (period='allday' OR period=CASE WHEN CURTIME()<'12:00:00' THEN 'morning' WHEN CURTIME()<'18:00:00' THEN 'afternoon' ELSE 'evening' END)", Long.class);
        double usageRate = 0D;
        if (!seats.isEmpty()) {
            usageRate = BigDecimal.valueOf((checkedIn == null ? 0 : checkedIn) * 100.0 / seats.size())
                    .setScale(2, RoundingMode.HALF_UP)
                    .doubleValue();
        }
        vo.setUsageRate(usageRate);

        // 各楼栋座位分布
        Map<Integer, List<Seat>> seatMap = seats.stream()
                .collect(Collectors.groupingBy(Seat::getAreaId));
        Map<Integer, Long> areaSeatCount = new HashMap<>();
        seatMap.forEach((areaId, list) -> areaSeatCount.put(areaId, (long) list.size()));
        Map<Integer, Long> areaAvailableCount = new HashMap<>();
        seatMap.forEach((areaId, list) -> areaAvailableCount.put(areaId, list.stream()
                .filter(s -> s.getStatus() != null && s.getStatus() == STATUS_AVAILABLE).count()));

        Map<Integer, List<Area>> areaMap = areas.stream()
                .collect(Collectors.groupingBy(Area::getFloorId));
        Map<Long, List<Floor>> floorMap = floors.stream()
                .collect(Collectors.groupingBy(f -> (long) f.getBuildingId(), Collectors.toList()));

        List<StatisticsVO.BuildingStat> stats = new ArrayList<>();
        for (Building building : buildings) {
            StatisticsVO.BuildingStat stat = new StatisticsVO.BuildingStat();
            stat.setBuildingId(building.getBuildingId());
            stat.setBuildingName(building.getBuildingName());

            long seatCount = 0L;
            long availableCount = 0L;
            for (Floor floor : floorMap.getOrDefault(building.getBuildingId(), List.of())) {
                for (Area area : areaMap.getOrDefault(floor.getFloorId(), List.of())) {
                    seatCount += areaSeatCount.getOrDefault(area.getAreaId(), 0L);
                    availableCount += areaAvailableCount.getOrDefault(area.getAreaId(), 0L);
                }
            }
            stat.setSeatCount(seatCount);
            stat.setAvailableCount(availableCount);
            stats.add(stat);
        }
        vo.setBuildingStats(stats);

        return vo;
    }
}
