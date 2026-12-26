package com.lib.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.lib.common.BusinessException;
import com.lib.common.SpaceOpenState;
import com.lib.dto.PageQuery;
import com.lib.entity.Area;
import com.lib.entity.Building;
import com.lib.entity.Floor;
import com.lib.entity.Seat;
import com.lib.mapper.AreaMapper;
import com.lib.mapper.BuildingMapper;
import com.lib.mapper.FloorMapper;
import com.lib.mapper.SeatMapper;
import com.lib.service.BuildingService;
import com.lib.component.SpaceDeleteGuard;
import com.lib.component.SpaceOpenGuard;
import com.lib.vo.BuildingTreeVO;
import com.lib.vo.SeatVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class BuildingServiceImpl extends ServiceImpl<BuildingMapper, Building> implements BuildingService {

    private final FloorMapper floorMapper;
    private final AreaMapper areaMapper;
    private final SeatMapper seatMapper;
    private final SpaceDeleteGuard deleteGuard;
    private final SpaceOpenGuard openGuard;

    public BuildingServiceImpl(FloorMapper floorMapper, AreaMapper areaMapper,
                               SeatMapper seatMapper, SpaceDeleteGuard deleteGuard,
                               SpaceOpenGuard openGuard) {
        this.floorMapper = floorMapper;
        this.areaMapper = areaMapper;
        this.seatMapper = seatMapper;
        this.deleteGuard = deleteGuard;
        this.openGuard = openGuard;
    }

    @Override
    public IPage<Building> pageBuilding(PageQuery query) {
        LambdaQueryWrapper<Building> wrapper = new LambdaQueryWrapper<Building>()
                .eq(query.getStatus() != null, Building::getStatus, query.getStatus())
                .and(query.getKeyword() != null && !query.getKeyword().isBlank(),
                        w -> w.like(Building::getBuildingName, query.getKeyword())
                                .or().like(Building::getBuildingCode, query.getKeyword())
                                .or().like(Building::getAddress, query.getKeyword()))
                .orderByAsc(Building::getSort)
                .orderByAsc(Building::getBuildingId);
        return page(new Page<>(query.safePageNum(), query.safePageSize()), wrapper);
    }

    @Override
    public Building getByIdOrThrow(Long buildingId) {
        Building building = getById(buildingId);
        if (building == null) {
            throw new BusinessException(404, "楼栋不存在: " + buildingId);
        }
        return building;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createBuilding(Building building) {
        checkCodeUnique(building.getBuildingCode(), null);
        checkTimeRange(building.getOpenTime(), building.getCloseTime());
        applyDefaults(building);
        save(building);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateBuilding(Building building) {
        if (building.getBuildingId() == null) {
            throw new BusinessException("楼栋ID不能为空");
        }
        Building existing = getByIdOrThrow(building.getBuildingId());
        // 按最终落库值校验：只传 openTime 不传 closeTime 时，
        // 必须拿库里的 closeTime 一起判断，否则非法时间范围会绕过校验
        String finalCode = building.getBuildingCode() != null
                ? building.getBuildingCode() : existing.getBuildingCode();
        LocalTime finalOpen = building.getOpenTime() != null
                ? building.getOpenTime() : existing.getOpenTime();
        LocalTime finalClose = building.getCloseTime() != null
                ? building.getCloseTime() : existing.getCloseTime();

        checkCodeUnique(finalCode, building.getBuildingId());
        checkTimeRange(finalOpen, finalClose);

        boolean updated = updateById(building);
        if (!updated) {
            throw new BusinessException("楼栋已被删除，请刷新后重试");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteBuilding(Long buildingId) {
        Building building = getByIdOrThrow(buildingId);
        // 逻辑删除：逐层软删，数据库外键级联只在物理删除时生效
        List<Integer> floorIds = floorMapper.selectList(new LambdaQueryWrapper<Floor>()
                        .eq(Floor::getBuildingId, buildingId))
                .stream().map(Floor::getFloorId).toList();
        if (!floorIds.isEmpty()) {
            List<Integer> areaIds = areaMapper.selectList(new LambdaQueryWrapper<Area>()
                            .in(Area::getFloorId, floorIds))
                    .stream().map(Area::getAreaId).toList();
            List<Long> seatIds = areaIds.isEmpty() ? List.of()
                    : seatMapper.selectList(new LambdaQueryWrapper<Seat>().in(Seat::getAreaId, areaIds))
                    .stream().map(Seat::getSeatId).toList();
            deleteGuard.checkNoActiveReservations(seatIds, "楼栋 " + building.getBuildingName());
            if (!areaIds.isEmpty()) {
                seatMapper.delete(new LambdaQueryWrapper<Seat>().in(Seat::getAreaId, areaIds));
            }
            areaMapper.delete(new LambdaQueryWrapper<Area>().in(Area::getFloorId, floorIds));
            floorMapper.delete(new LambdaQueryWrapper<Floor>().in(Floor::getFloorId, floorIds));
        }
        if (!removeById(buildingId)) {
            throw new BusinessException("楼栋已被删除，请刷新后重试");
        }
    }

    @Override
    public List<BuildingTreeVO> tree() {
        List<Building> buildings = list(new LambdaQueryWrapper<Building>()
                .orderByAsc(Building::getSort).orderByAsc(Building::getBuildingId));
        if (buildings.isEmpty()) {
            return List.of();
        }

        List<Long> buildingIds = buildings.stream().map(Building::getBuildingId).toList();
        List<Floor> floors = floorMapper.selectList(new LambdaQueryWrapper<Floor>()
                .in(Floor::getBuildingId, buildingIds)
                .orderByAsc(Floor::getSort).orderByAsc(Floor::getFloorId));

        List<Integer> floorIds = floors.stream().map(Floor::getFloorId).toList();
        List<Area> areas = floorIds.isEmpty() ? List.of()
                : areaMapper.selectList(new LambdaQueryWrapper<Area>()
                .in(Area::getFloorId, floorIds)
                .orderByAsc(Area::getSort).orderByAsc(Area::getAreaId));

        List<Integer> areaIds = areas.stream().map(Area::getAreaId).toList();
        Map<Integer, List<Seat>> seatMap = areaIds.isEmpty() ? Map.of()
                : seatMapper.selectList(new LambdaQueryWrapper<Seat>()
                        .in(Seat::getAreaId, areaIds)
                        .orderByAsc(Seat::getRowNum).orderByAsc(Seat::getColLetter))
                .stream().collect(Collectors.groupingBy(Seat::getAreaId));

        Map<Integer, List<Area>> areaMap = areas.stream()
                .collect(Collectors.groupingBy(Area::getFloorId));
        Map<Integer, List<Floor>> floorMap = floors.stream()
                .collect(Collectors.groupingBy(Floor::getBuildingId));

        List<BuildingTreeVO> result = new ArrayList<>();
        for (Building building : buildings) {
            BuildingTreeVO node = new BuildingTreeVO();
            node.setBuildingId(building.getBuildingId());
            node.setBuildingCode(building.getBuildingCode());
            node.setBuildingName(building.getBuildingName());
            node.setAddress(building.getAddress());
            node.setStatus(building.getStatus());
            // 开放 / 关闭时间以楼栋为唯一来源，向下继承
            node.setOpenTime(building.getOpenTime());
            node.setCloseTime(building.getCloseTime());
            node.setFloors(new ArrayList<>());
            for (Floor floor : floorMap.getOrDefault(building.getBuildingId().intValue(), List.of())) {
                BuildingTreeVO.FloorTreeVO floorNode = new BuildingTreeVO.FloorTreeVO();
                floorNode.setFloorId(floor.getFloorId());
                floorNode.setFloorCode(floor.getFloorCode());
                floorNode.setFloorName(floor.getFloorName());
                floorNode.setStatus(floor.getStatus());
                SpaceOpenState floorState = openGuard.stateOfFloor(floor, building);
                floorNode.setOpenTime(floorState.getOpenTime());
                floorNode.setCloseTime(floorState.getCloseTime());
                floorNode.setEffectiveStatus(Boolean.TRUE.equals(floorState.getClosed()) ? 0 : 1);
                floorNode.setClosedReason(floorState.getClosedReason());
                floorNode.setAreas(new ArrayList<>());
                for (Area area : areaMap.getOrDefault(floor.getFloorId(), List.of())) {
                    BuildingTreeVO.AreaTreeVO areaNode = new BuildingTreeVO.AreaTreeVO();
                    areaNode.setAreaId(area.getAreaId());
                    areaNode.setAreaCode(area.getAreaCode());
                    areaNode.setAreaName(area.getAreaName());
                    areaNode.setAreaType(area.getAreaType());
                    areaNode.setStatus(area.getStatus());
                    SpaceOpenState areaState = openGuard.stateOfArea(area, floor, building);
                    areaNode.setOpenTime(areaState.getOpenTime());
                    areaNode.setCloseTime(areaState.getCloseTime());
                    areaNode.setEffectiveStatus(Boolean.TRUE.equals(areaState.getClosed()) ? 0 : 1);
                    areaNode.setClosedReason(areaState.getClosedReason());
                    areaNode.setSeats(toSeatVOs(seatMap.getOrDefault(area.getAreaId(), List.of()),
                            areaState));
                    floorNode.getAreas().add(areaNode);
                }
                node.getFloors().add(floorNode);
            }
            result.add(node);
        }
        return result;
    }

    /**
     * 座位实体转座位视图对象。
     *
     * @param areaState 所属区域的开放状态，用于计算座位的有效状态
     */
    private List<SeatVO> toSeatVOs(List<Seat> seats, SpaceOpenState areaState) {
        return seats.stream()
                .sorted(Comparator.comparing(Seat::getRowNum, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Seat::getColLetter, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(seat -> {
                    SeatVO vo = new SeatVO();
                    vo.setSeatId(seat.getSeatId());
                    vo.setAreaId(seat.getAreaId());
                    vo.setColLetter(seat.getColLetter());
                    vo.setRowNum(seat.getRowNum());
                    vo.setSeatNo(seat.getSeatNo());
                    vo.setSeatCode(seat.getSeatCode());
                    vo.setStatus(seat.getStatus());
                    vo.setRemark(seat.getRemark());
                    vo.setUpdatedAt(seat.getUpdatedAt());
                    // 开放时间继承自楼栋，与楼层、区域保持一致
                    vo.setOpenTime(areaState.getOpenTime());
                    vo.setCloseTime(areaState.getCloseTime());
                    boolean closed = Boolean.TRUE.equals(areaState.getClosed())
                            || seat.getStatus() == null
                            || seat.getStatus() != 1;
                    vo.setEffectiveStatus(closed ? 0 : 1);
                    vo.setClosedReason(Boolean.TRUE.equals(areaState.getClosed())
                            ? areaState.getClosedReason()
                            : (seat.getStatus() != null && seat.getStatus() == 2
                                    ? "座位「" + seat.getSeatCode() + "」维修中，不可预约"
                                    : "座位「" + seat.getSeatCode() + "」已停用，不可预约"));
                    return vo;
                })
                .toList();
    }

    /**
     * 校验楼栋编码唯一性。
     */
    private void checkCodeUnique(String code, Long excludeId) {
        if (code == null || code.isBlank()) {
            throw new BusinessException("楼栋编码不能为空");
        }
        LambdaQueryWrapper<Building> wrapper = new LambdaQueryWrapper<Building>()
                .eq(Building::getBuildingCode, code);
        if (excludeId != null) {
            wrapper.ne(Building::getBuildingId, excludeId);
        }
        if (count(wrapper) > 0) {
            throw new BusinessException("楼栋编码已存在: " + code);
        }
    }

    /**
     * 校验开放时间早于关闭时间。
     */
    private void checkTimeRange(LocalTime openTime, LocalTime closeTime) {
        if (openTime != null && closeTime != null && !openTime.isBefore(closeTime)) {
            throw new BusinessException("开放时间必须早于关闭时间");
        }
    }

    /**
     * 填充默认值。
     */
    private void applyDefaults(Building building) {
        if (building.getStatus() == null) {
            building.setStatus(1);
        }
        if (building.getSort() == null) {
            building.setSort(0);
        }
        if (building.getOpenTime() == null) {
            building.setOpenTime(LocalTime.of(8, 0));
        }
        if (building.getCloseTime() == null) {
            building.setCloseTime(LocalTime.of(22, 0));
        }
    }
}
