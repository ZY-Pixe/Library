package com.lib.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.lib.common.BusinessException;
import com.lib.common.SpaceOpenState;
import com.lib.dto.AreaQuery;
import com.lib.entity.Area;
import com.lib.entity.Building;
import com.lib.entity.Floor;
import com.lib.entity.Seat;
import com.lib.mapper.AreaMapper;
import com.lib.mapper.FloorMapper;
import com.lib.mapper.SeatMapper;
import com.lib.service.AreaService;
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
public class AreaServiceImpl extends ServiceImpl<AreaMapper, Area> implements AreaService {

    private final FloorMapper floorMapper;
    private final SeatMapper seatMapper;
    private final SpaceDeleteGuard deleteGuard;
    private final SpaceOpenGuard openGuard;

    public AreaServiceImpl(FloorMapper floorMapper, SeatMapper seatMapper,
                           SpaceDeleteGuard deleteGuard, SpaceOpenGuard openGuard) {
        this.floorMapper = floorMapper;
        this.seatMapper = seatMapper;
        this.deleteGuard = deleteGuard;
        this.openGuard = openGuard;
    }

    @Override
    public IPage<Area> pageArea(AreaQuery query) {
        LambdaQueryWrapper<Area> wrapper = new LambdaQueryWrapper<Area>()
                .eq(query.getFloorId() != null, Area::getFloorId, query.getFloorId())
                .eq(query.getAreaType() != null, Area::getAreaType, query.getAreaType())
                .eq(query.getStatus() != null, Area::getStatus, query.getStatus())
                .and(query.getKeyword() != null && !query.getKeyword().isBlank(),
                        w -> w.like(Area::getAreaName, query.getKeyword())
                                .or().like(Area::getAreaCode, query.getKeyword()))
                .orderByAsc(Area::getFloorId)
                .orderByAsc(Area::getSort)
                .orderByAsc(Area::getAreaId);
        IPage<Area> page = page(new Page<>(query.safePageNum(), query.safePageSize()), wrapper);
        fillOpenState(page.getRecords());
        return page;
    }

    /**
     * 填充区域继承自楼栋的开放 / 关闭时间，以及级联后的有效状态。
     *
     * <p>楼栋或楼层停用 → 其下区域跟着关闭。</p>
     */
    private void fillOpenState(List<Area> areas) {
        if (areas == null || areas.isEmpty()) {
            return;
        }
        Set<Integer> floorIds = areas.stream()
                .map(Area::getFloorId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Integer, Floor> floors = floorIds.isEmpty() ? Map.of()
                : floorMapper.selectBatchIds(floorIds).stream()
                .collect(Collectors.toMap(Floor::getFloorId, f -> f, (a, b) -> a));
        Set<Long> buildingIds = floors.values().stream()
                .map(f -> (long) f.getBuildingId())
                .collect(Collectors.toSet());
        Map<Long, Building> buildings = openGuard.loadBuildings(buildingIds);
        for (Area area : areas) {
            Floor floor = floors.get(area.getFloorId());
            Building building = floor == null ? null
                    : buildings.get(floor.getBuildingId() == null ? null : floor.getBuildingId().longValue());
            SpaceOpenState state = openGuard.stateOfArea(area, floor, building);
            area.setOpenTime(state.getOpenTime());
            area.setCloseTime(state.getCloseTime());
            area.setEffectiveStatus(Boolean.TRUE.equals(state.getClosed()) ? 0 : 1);
            area.setClosedReason(state.getClosedReason());
        }
    }

    @Override
    public Area getByIdOrThrow(Integer areaId) {
        Area area = getById(areaId);
        if (area == null) {
            throw new BusinessException(404, "区域不存在: " + areaId);
        }
        return area;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createArea(Area area) {
        checkFloorExists(area.getFloorId());
        checkCodeUnique(area.getFloorId(), area.getAreaCode(), null);
        applyDefaults(area);
        save(area);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateArea(Area area) {
        if (area.getAreaId() == null) {
            throw new BusinessException("区域ID不能为空");
        }
        Area existing = getByIdOrThrow(area.getAreaId());
        // 校验必须基于「入参与现有值合并后的最终落库值」：
        // 否则只改楼层不改编码时，checkCodeUnique 会被整个跳过，
        // 目标楼层下出现两个相同编码的非法数据。
        Integer finalFloorId = area.getFloorId() != null ? area.getFloorId() : existing.getFloorId();
        String finalCode = area.getAreaCode() != null ? area.getAreaCode() : existing.getAreaCode();

        if (area.getFloorId() != null && !area.getFloorId().equals(existing.getFloorId())) {
            checkFloorExists(area.getFloorId());
        }
        checkCodeUnique(finalFloorId, finalCode, area.getAreaId());

        boolean updated = updateById(area);
        if (!updated) {
            throw new BusinessException("区域已被删除，请刷新后重试");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteArea(Integer areaId) {
        Area area = getByIdOrThrow(areaId);
        List<Long> seatIds = seatMapper.selectList(new LambdaQueryWrapper<Seat>()
                        .eq(Seat::getAreaId, areaId))
                .stream().map(Seat::getSeatId).toList();
        deleteGuard.checkNoActiveReservations(seatIds, "区域 " + area.getAreaName());

        // 级联逻辑软删：座位表与主表在同一事务内，误删也可恢复
        seatMapper.delete(new LambdaQueryWrapper<Seat>().eq(Seat::getAreaId, areaId));
        if (!removeById(areaId)) {
            throw new BusinessException("区域已被删除，请刷新后重试");
        }
    }

    /**
     * 校验所属楼层存在。
     */
    private void checkFloorExists(Integer floorId) {
        if (floorId == null) {
            throw new BusinessException("所属楼层不能为空");
        }
        Floor floor = floorMapper.selectById(floorId);
        if (floor == null) {
            throw new BusinessException("所属楼层不存在: " + floorId);
        }
    }

    /**
     * 校验同一楼层下区域编码唯一。
     */
    private void checkCodeUnique(Integer floorId, String code, Integer excludeId) {
        if (code == null || code.isBlank()) {
            throw new BusinessException("区域编码不能为空");
        }
        LambdaQueryWrapper<Area> wrapper = new LambdaQueryWrapper<Area>()
                .eq(Area::getFloorId, floorId)
                .eq(Area::getAreaCode, code);
        if (excludeId != null) {
            wrapper.ne(Area::getAreaId, excludeId);
        }
        if (count(wrapper) > 0) {
            throw new BusinessException("该楼层下区域编码已存在: " + code);
        }
    }


    /**
     * 填充默认值。
     */
    private void applyDefaults(Area area) {
        if (area.getStatus() == null) {
            area.setStatus(1);
        }
        if (area.getAreaType() == null) {
            area.setAreaType(1);
        }
        if (area.getSort() == null) {
            area.setSort(0);
        }
    }
}
