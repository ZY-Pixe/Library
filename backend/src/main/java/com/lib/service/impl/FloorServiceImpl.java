package com.lib.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.lib.common.BusinessException;
import com.lib.common.SpaceOpenState;
import com.lib.dto.FloorQuery;
import com.lib.entity.Area;
import com.lib.entity.Building;
import com.lib.entity.Floor;
import com.lib.entity.Seat;
import com.lib.mapper.AreaMapper;
import com.lib.mapper.BuildingMapper;
import com.lib.mapper.FloorMapper;
import com.lib.mapper.SeatMapper;
import com.lib.service.FloorService;
import com.lib.component.SpaceDeleteGuard;
import com.lib.component.SpaceOpenGuard;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class FloorServiceImpl extends ServiceImpl<FloorMapper, Floor> implements FloorService {

    private final BuildingMapper buildingMapper;
    private final AreaMapper areaMapper;
    private final SeatMapper seatMapper;
    private final SpaceDeleteGuard deleteGuard;
    private final SpaceOpenGuard openGuard;

    public FloorServiceImpl(BuildingMapper buildingMapper, AreaMapper areaMapper,
                            SeatMapper seatMapper, SpaceDeleteGuard deleteGuard,
                            SpaceOpenGuard openGuard) {
        this.buildingMapper = buildingMapper;
        this.areaMapper = areaMapper;
        this.seatMapper = seatMapper;
        this.deleteGuard = deleteGuard;
        this.openGuard = openGuard;
    }

    @Override
    public IPage<Floor> pageFloor(FloorQuery query) {
        LambdaQueryWrapper<Floor> wrapper = new LambdaQueryWrapper<Floor>()
                .eq(query.getBuildingId() != null, Floor::getBuildingId, query.getBuildingId())
                .eq(query.getStatus() != null, Floor::getStatus, query.getStatus())
                .and(query.getKeyword() != null && !query.getKeyword().isBlank(),
                        w -> w.like(Floor::getFloorName, query.getKeyword())
                                .or().like(Floor::getFloorCode, query.getKeyword()))
                .orderByAsc(Floor::getBuildingId)
                .orderByAsc(Floor::getSort)
                .orderByAsc(Floor::getFloorId);
        IPage<Floor> page = page(new Page<>(query.safePageNum(), query.safePageSize()), wrapper);
        fillOpenState(page.getRecords());
        return page;
    }

    /**
     * 填充楼层继承自楼栋的开放 / 关闭时间，以及级联后的有效状态。
     *
     * <p>楼栋停用 → 其下楼层跟着关闭。</p>
     */
    private void fillOpenState(List<Floor> floors) {
        if (floors == null || floors.isEmpty()) {
            return;
        }
        Set<Integer> buildingIds = floors.stream()
                .map(Floor::getBuildingId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, Building> buildings = openGuard.loadBuildings(
                buildingIds.stream().map(id -> (long) id).toList());
        for (Floor floor : floors) {
            Building building = buildings.get(floor.getBuildingId() == null
                    ? null : floor.getBuildingId().longValue());
            SpaceOpenState state = openGuard.stateOfFloor(floor, building);
            floor.setOpenTime(state.getOpenTime());
            floor.setCloseTime(state.getCloseTime());
            floor.setEffectiveStatus(Boolean.TRUE.equals(state.getClosed()) ? 0 : 1);
            floor.setClosedReason(state.getClosedReason());
        }
    }

    @Override
    public Floor getByIdOrThrow(Integer floorId) {
        Floor floor = getById(floorId);
        if (floor == null) {
            throw new BusinessException(404, "楼层不存在: " + floorId);
        }
        return floor;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createFloor(Floor floor) {
        checkBuildingExists(floor.getBuildingId());
        checkCodeUnique(floor.getBuildingId(), floor.getFloorCode(), null);
        applyDefaults(floor);
        save(floor);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateFloor(Floor floor) {
        if (floor.getFloorId() == null) {
            throw new BusinessException("楼层ID不能为空");
        }
        Floor existing = getByIdOrThrow(floor.getFloorId());
        // 与 Area/Building 统一口径：按最终落库值校验，避免只改所属楼栋时漏掉编码判重
        Integer finalBuildingId = floor.getBuildingId() != null ? floor.getBuildingId() : existing.getBuildingId();
        String finalCode = floor.getFloorCode() != null ? floor.getFloorCode() : existing.getFloorCode();

        if (floor.getBuildingId() != null && !floor.getBuildingId().equals(existing.getBuildingId())) {
            checkBuildingExists(floor.getBuildingId());
        }
        checkCodeUnique(finalBuildingId, finalCode, floor.getFloorId());

        boolean updated = updateById(floor);
        if (!updated) {
            throw new BusinessException("楼层已被删除，请刷新后重试");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteFloor(Integer floorId) {
        Floor floor = getByIdOrThrow(floorId);
        List<Integer> areaIds = areaMapper.selectList(new LambdaQueryWrapper<Area>()
                        .eq(Area::getFloorId, floorId))
                .stream().map(Area::getAreaId).toList();
        List<Long> seatIds = areaIds.isEmpty() ? List.of()
                : seatMapper.selectList(new LambdaQueryWrapper<Seat>().in(Seat::getAreaId, areaIds))
                .stream().map(Seat::getSeatId).toList();
        deleteGuard.checkNoActiveReservations(seatIds, "楼层 " + floor.getFloorName());

        if (!areaIds.isEmpty()) {
            seatMapper.delete(new LambdaQueryWrapper<Seat>().in(Seat::getAreaId, areaIds));
            areaMapper.delete(new LambdaQueryWrapper<Area>().in(Area::getAreaId, areaIds));
        }
        if (!removeById(floorId)) {
            throw new BusinessException("楼层已被删除，请刷新后重试");
        }
    }

    /**
     * 校验所属楼栋存在。
     */
    private void checkBuildingExists(Integer buildingId) {
        if (buildingId == null) {
            throw new BusinessException("所属楼栋不能为空");
        }
        Building building = buildingMapper.selectById(buildingId);
        if (building == null) {
            throw new BusinessException("所属楼栋不存在: " + buildingId);
        }
    }

    /**
     * 校验同一楼栋下楼层编码唯一。
     */
    private void checkCodeUnique(Integer buildingId, String code, Integer excludeId) {
        if (code == null || code.isBlank()) {
            throw new BusinessException("楼层编码不能为空");
        }
        LambdaQueryWrapper<Floor> wrapper = new LambdaQueryWrapper<Floor>()
                .eq(Floor::getBuildingId, buildingId)
                .eq(Floor::getFloorCode, code);
        if (excludeId != null) {
            wrapper.ne(Floor::getFloorId, excludeId);
        }
        if (count(wrapper) > 0) {
            throw new BusinessException("该楼栋下楼层编码已存在: " + code);
        }
    }

    /**
     * 填充默认值。
     */
    private void applyDefaults(Floor floor) {
        if (floor.getStatus() == null) {
            floor.setStatus(1);
        }
        if (floor.getSort() == null) {
            floor.setSort(0);
        }
    }
}
