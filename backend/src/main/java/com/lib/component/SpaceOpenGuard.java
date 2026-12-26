package com.lib.component;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lib.common.BusinessException;
import com.lib.common.SpaceOpenState;
import com.lib.entity.Area;
import com.lib.entity.Building;
import com.lib.entity.Floor;
import com.lib.entity.Seat;
import com.lib.mapper.AreaMapper;
import com.lib.mapper.BuildingMapper;
import com.lib.mapper.FloorMapper;
import com.lib.mapper.SeatMapper;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 空间开放状态守卫。
 *
 * <p>统一两条规则：</p>
 * <ol>
 *     <li><b>时间一致</b>：楼栋是开放 / 关闭时间的唯一来源，楼层、区域、座位全部继承楼栋的时间。
 *         预约时段按楼栋的开放窗口裁剪。</li>
 *     <li><b>关闭级联</b>：楼栋停用 → 其下楼层、区域、座位全部关闭；
 *         楼层停用 → 其下区域、座位关闭；区域停用 → 其下座位关闭。
 *         上一级关闭，下一级跟着关闭。</li>
 * </ol>
 *
 * <p>放在 component 包而非 service 包：它是可复用的校验组件，不实现任何 Service 接口。</p>
 */
@Component
public class SpaceOpenGuard {

    /** 状态：开放 / 可用 */
    private static final int STATUS_OPEN = 1;

    private final SeatMapper seatMapper;
    private final AreaMapper areaMapper;
    private final FloorMapper floorMapper;
    private final BuildingMapper buildingMapper;

    public SpaceOpenGuard(SeatMapper seatMapper, AreaMapper areaMapper,
                           FloorMapper floorMapper, BuildingMapper buildingMapper) {
        this.seatMapper = seatMapper;
        this.areaMapper = areaMapper;
        this.floorMapper = floorMapper;
        this.buildingMapper = buildingMapper;
    }

    /**
     * 解析座位所属链路的开放状态（座位 → 区域 → 楼层 → 楼栋）。
     *
     * @param seatId 座位ID
     * @return 链路开放状态；座位或其区域不存在时返回 null
     */
    public SpaceOpenState resolveBySeat(Long seatId) {
        Seat seat = seatMapper.selectById(seatId);
        if (seat == null) {
            return null;
        }
        Area area = areaMapper.selectById(seat.getAreaId());
        if (area == null) {
            return null;
        }
        Floor floor = floorMapper.selectById(area.getFloorId());
        Building building = floor == null ? null : buildingMapper.selectById(floor.getBuildingId());
        return buildState(building, floor, area.getStatus(), area.getAreaName(), "区域");
    }

    /**
     * 解析区域所属链路的开放状态（区域 → 楼层 → 楼栋）。
     *
     * @param areaId 区域ID
     * @return 链路开放状态；区域不存在时返回 null
     */
    public SpaceOpenState resolveByArea(Integer areaId) {
        Area area = areaMapper.selectById(areaId);
        if (area == null) {
            return null;
        }
        Floor floor = floorMapper.selectById(area.getFloorId());
        Building building = floor == null ? null : buildingMapper.selectById(floor.getBuildingId());
        return buildState(building, floor, area.getStatus(), area.getAreaName(), "区域");
    }

    /**
     * 解析楼层所属链路的开放状态（楼层 → 楼栋）。
     *
     * @param floorId 楼层ID
     * @return 链路开放状态；楼层不存在时返回 null
     */
    public SpaceOpenState resolveByFloor(Integer floorId) {
        Floor floor = floorMapper.selectById(floorId);
        if (floor == null) {
            return null;
        }
        Building building = buildingMapper.selectById(floor.getBuildingId());
        return buildState(building, floor, floor.getStatus(), floor.getFloorName(), "楼层");
    }

    /**
     * 校验座位在指定时段是否可预约，任一层级关闭或时段与开放时间无交集时拒绝。
     *
     * @param seatId 座位ID
     * @param period 预约时段
     * @throws BusinessException 不可预约时抛出，消息说明具体原因
     */
    public void checkSeatBookable(Long seatId, String period) {
        checkSeatBookable(seatId, period, false);
    }

    public void checkSeatBookable(Long seatId, String period, boolean dateOverride) {
        Seat seat = seatMapper.selectById(seatId);
        if (seat == null) {
            throw new BusinessException(404, "座位不存在");
        }
        if (seat.getStatus() == null || seat.getStatus() != STATUS_OPEN) {
            throw new BusinessException(400, "该座位当前不可预约");
        }

        SpaceOpenState state = resolveBySeat(seatId);
        if (state == null) {
            throw new BusinessException(404, "座位不存在");
        }
        if (Boolean.TRUE.equals(state.getClosed())) {
            throw new BusinessException(400, state.getClosedReason());
        }
        if (!dateOverride && !state.coversPeriod(period)) {
            throw new BusinessException(400, state.periodUnavailableReason(period));
        }
    }

    /**
     * 批量解析楼栋的开闭时间，供列表页展示「继承自楼栋」的时间。
     *
     * @param buildingIds 楼栋ID集合
     * @return 楼栋ID → 开闭时间
     */
    public Map<Long, Building> loadBuildings(Collection<Long> buildingIds) {
        List<Long> ids = buildingIds == null ? List.of() : buildingIds.stream()
                .filter(id -> id != null)
                .distinct()
                .toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return buildingMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(Building::getBuildingId, Function.identity(), (a, b) -> a));
    }

    /**
     * 批量解析楼栋下的楼层，供列表页判定「楼栋关闭 → 楼层跟着关闭」。
     *
     * @param buildingIds 楼栋ID集合
     * @return 楼栋ID → 该楼栋下的楼层列表
     */
    public Map<Integer, List<Floor>> loadFloorsByBuilding(Collection<Integer> buildingIds) {
        List<Integer> ids = buildingIds == null ? List.of() : buildingIds.stream()
                .filter(id -> id != null)
                .distinct()
                .toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return floorMapper.selectList(new LambdaQueryWrapper<Floor>()
                        .in(Floor::getBuildingId, ids))
                .stream()
                .collect(Collectors.groupingBy(Floor::getBuildingId));
    }

    /**
     * 逐级向上解析链路，判定关闭状态。
     *
     * <p>关闭状态自上而下级联：先看楼栋，再看楼层，最后看自身；
     * 任何一级停用，整条链路都算关闭。</p>
     *
     * @param building  所属楼栋，可为 null
     * @param floor     所属楼层，可为 null
     * @param selfStatus 当前层级状态
     * @param selfName  当前层级名称
     * @param selfLabel 当前层级称呼（楼层 / 区域）
     */
    private SpaceOpenState buildState(Building building, Floor floor, Integer selfStatus,
                                      String selfName, String selfLabel) {
        SpaceOpenState state = new SpaceOpenState();

        if (building != null) {
            state.setBuildingId(building.getBuildingId());
            state.setBuildingName(building.getBuildingName());
            state.setOpenTime(building.getOpenTime());
            state.setCloseTime(building.getCloseTime());
        }

        if (building != null && !isOpen(building.getStatus())) {
            state.setClosed(true);
            state.setClosedReason("楼栋「" + building.getBuildingName()
                    + "」已关闭，其下楼层、区域、座位均不可预约");
            return state;
        }
        if (floor != null && !isOpen(floor.getStatus())) {
            state.setClosed(true);
            state.setClosedReason("楼层「" + floor.getFloorName()
                    + "」已关闭，其下区域、座位均不可预约");
            return state;
        }
        if (!isOpen(selfStatus)) {
            state.setClosed(true);
            state.setClosedReason(selfLabel + "「" + selfName + "」已关闭，不可预约");
        }
        return state;
    }

    /**
     * 状态是否为开放。null 视为开放，避免历史数据缺状态时误伤。
     */
    private boolean isOpen(Integer status) {
        return status == null || status == STATUS_OPEN;
    }

    /**
     * 构造楼栋自身的开放状态（楼栋没有上级，只需看自己）。
     */
    public SpaceOpenState stateOfBuilding(Building building) {
        SpaceOpenState state = new SpaceOpenState();
        if (building == null) {
            return state;
        }
        state.setBuildingId(building.getBuildingId());
        state.setBuildingName(building.getBuildingName());
        state.setOpenTime(building.getOpenTime());
        state.setCloseTime(building.getCloseTime());
        if (!isOpen(building.getStatus())) {
            state.setClosed(true);
            state.setClosedReason("楼栋「" + building.getBuildingName()
                    + "」已关闭，其下楼层、区域、座位均不可预约");
        }
        return state;
    }

    /**
     * 构造楼层自身的开放状态（楼栋关闭时楼层跟着关闭）。
     */
    public SpaceOpenState stateOfFloor(Floor floor, Building building) {
        return buildState(building, floor, floor.getStatus(), floor.getFloorName(), "楼层");
    }

    /**
     * 构造区域自身的开放状态（楼栋 / 楼层关闭时区域跟着关闭）。
     */
    public SpaceOpenState stateOfArea(Area area, Floor floor, Building building) {
        return buildState(building, floor, area.getStatus(), area.getAreaName(), "区域");
    }

    /**
     * 构造座位自身的开放状态（楼栋 / 楼层 / 区域关闭时座位跟着关闭）。
     *
     * <p>座位自身的停用 / 维修状态不在这里判定，
     * 因为它不等于「关闭」，而是「该座位不可用」，由调用方区分处理。</p>
     */
    public SpaceOpenState stateOfSeat(Seat seat, Area area, Floor floor, Building building) {
        SpaceOpenState state = buildState(building, floor,
                area == null ? null : area.getStatus(),
                area == null ? null : area.getAreaName(), "区域");
        if (!Boolean.TRUE.equals(state.getClosed()) && seat.getStatus() != null
                && seat.getStatus() != STATUS_OPEN) {
            state.setClosed(true);
            state.setClosedReason(seat.getStatus() == 2
                    ? "座位「" + seat.getSeatCode() + "」维修中，不可预约"
                    : "座位「" + seat.getSeatCode() + "」已停用，不可预约");
        }
        return state;
    }
}
