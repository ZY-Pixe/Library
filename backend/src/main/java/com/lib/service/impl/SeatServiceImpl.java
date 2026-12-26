package com.lib.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.lib.common.BusinessException;
import com.lib.common.SpaceOpenState;
import com.lib.dto.SeatQuery;
import com.lib.entity.Area;
import com.lib.entity.Building;
import com.lib.entity.Floor;
import com.lib.entity.Seat;
import com.lib.mapper.AreaMapper;
import com.lib.mapper.FloorMapper;
import com.lib.mapper.SeatMapper;
import com.lib.service.SeatService;
import com.lib.component.SpaceDeleteGuard;
import com.lib.component.SpaceOpenGuard;
import com.lib.vo.SeatVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class SeatServiceImpl extends ServiceImpl<SeatMapper, Seat> implements SeatService {

    private final AreaMapper areaMapper;
    private final FloorMapper floorMapper;
    private final SpaceDeleteGuard deleteGuard;
    private final SpaceOpenGuard openGuard;

    public SeatServiceImpl(AreaMapper areaMapper, FloorMapper floorMapper,
                           SpaceDeleteGuard deleteGuard, SpaceOpenGuard openGuard) {
        this.areaMapper = areaMapper;
        this.floorMapper = floorMapper;
        this.deleteGuard = deleteGuard;
        this.openGuard = openGuard;
    }

    @Override
    public IPage<Seat> pageSeat(SeatQuery query) {
        LambdaQueryWrapper<Seat> wrapper = new LambdaQueryWrapper<Seat>()
                .eq(query.getAreaId() != null, Seat::getAreaId, query.getAreaId())
                .eq(query.getColLetter() != null && !query.getColLetter().isBlank(),
                        Seat::getColLetter, query.getColLetter())
                .eq(query.getRowNum() != null, Seat::getRowNum, query.getRowNum())
                .eq(query.getSeatNo() != null && !query.getSeatNo().isBlank(),
                        Seat::getSeatNo, query.getSeatNo())
                .eq(query.getStatus() != null, Seat::getStatus, query.getStatus())
                .and(query.getKeyword() != null && !query.getKeyword().isBlank(),
                        w -> w.like(Seat::getSeatCode, query.getKeyword())
                                .or().like(Seat::getSeatNo, query.getKeyword()))
                .orderByAsc(Seat::getAreaId)
                .orderByAsc(Seat::getRowNum)
                .orderByAsc(Seat::getColLetter);
        IPage<Seat> page = page(new Page<>(query.safePageNum(), query.safePageSize()), wrapper);
        fillOpenState(page.getRecords());
        return page;
    }

    /**
     * 填充座位继承自楼栋的开放 / 关闭时间，以及级联后的有效状态。
     *
     * <p>楼栋、楼层或区域停用 → 其下座位跟着关闭。</p>
     */
    private void fillOpenState(List<Seat> seats) {
        if (seats == null || seats.isEmpty()) {
            return;
        }
        Set<Integer> areaIds = seats.stream()
                .map(Seat::getAreaId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Integer, Area> areas = areaIds.isEmpty() ? Map.of()
                : areaMapper.selectBatchIds(areaIds).stream()
                .collect(Collectors.toMap(Area::getAreaId, a -> a, (a, b) -> a));
        Set<Integer> floorIds = areas.values().stream()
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
        for (Seat seat : seats) {
            Area area = areas.get(seat.getAreaId());
            Floor floor = area == null ? null : floors.get(area.getFloorId());
            Building building = floor == null ? null
                    : buildings.get(floor.getBuildingId() == null ? null : floor.getBuildingId().longValue());
            SpaceOpenState state = openGuard.stateOfSeat(seat, area, floor, building);
            seat.setOpenTime(state.getOpenTime());
            seat.setCloseTime(state.getCloseTime());
            seat.setEffectiveStatus(Boolean.TRUE.equals(state.getClosed()) ? 0 : 1);
            seat.setClosedReason(state.getClosedReason());
        }
    }

    @Override
    public Seat getByIdOrThrow(Long seatId) {
        Seat seat = getById(seatId);
        if (seat == null) {
            throw new BusinessException(404, "座位不存在: " + seatId);
        }
        return seat;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createSeat(Seat seat) {
        checkAreaExists(seat.getAreaId());
        checkCodeUnique(seat.getSeatCode(), null);
        checkPositionUnique(seat.getAreaId(), seat.getColLetter(), seat.getRowNum(), null);
        checkSeatNoUnique(seat.getAreaId(), seat.getSeatNo(), null);
        applyDefaults(seat);
        save(seat);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createSeats(List<Seat> seats) {
        if (seats == null || seats.isEmpty()) {
            throw new BusinessException("座位列表不能为空");
        }
        for (Seat seat : seats) {
            createSeat(seat);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSeat(Seat seat) {
        if (seat.getSeatId() == null) {
            throw new BusinessException("座位ID不能为空");
        }
        Seat existing = getByIdOrThrow(seat.getSeatId());
        // 统一按最终落库值校验：只改区域、不改座位编号时也要检查编号在新区域内是否冲突
        Integer finalAreaId = seat.getAreaId() != null ? seat.getAreaId() : existing.getAreaId();
        String finalCode = seat.getSeatCode() != null ? seat.getSeatCode() : existing.getSeatCode();
        String finalColLetter = seat.getColLetter() != null ? seat.getColLetter() : existing.getColLetter();
        Integer finalRowNum = seat.getRowNum() != null ? seat.getRowNum() : existing.getRowNum();
        String finalSeatNo = seat.getSeatNo() != null ? seat.getSeatNo() : existing.getSeatNo();

        if (seat.getAreaId() != null && !seat.getAreaId().equals(existing.getAreaId())) {
            checkAreaExists(seat.getAreaId());
        }
        checkCodeUnique(finalCode, seat.getSeatId());
        checkPositionUnique(finalAreaId, finalColLetter, finalRowNum, seat.getSeatId());
        checkSeatNoUnique(finalAreaId, finalSeatNo, seat.getSeatId());

        boolean updated = updateById(seat);
        if (!updated) {
            throw new BusinessException("座位已被删除，请刷新后重试");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSeat(Long seatId) {
        Seat seat = getByIdOrThrow(seatId);
        deleteGuard.checkNoActiveReservations(List.of(seatId), "座位 " + seat.getSeatCode());
        if (!removeById(seatId)) {
            throw new BusinessException("座位已被删除，请刷新后重试");
        }
    }

    @Override
    public List<SeatVO> listSeatDetail(SeatQuery query) {
        List<SeatVO> list = baseMapper.selectSeatDetailList(
                query.getAreaId(), query.getKeyword(), query.getStatus());
        for (SeatVO vo : list) {
            // 关闭状态自上而下级联：楼栋 → 楼层 → 区域 → 座位
            if (!isOpen(vo.getBuildingStatus())) {
                vo.setEffectiveStatus(0);
                vo.setClosedReason("所属楼栋已关闭，其下楼层、区域、座位均不可预约");
            } else if (!isOpen(vo.getFloorStatus())) {
                vo.setEffectiveStatus(0);
                vo.setClosedReason("所属楼层已关闭，其下区域、座位均不可预约");
            } else if (!isOpen(vo.getAreaStatus())) {
                vo.setEffectiveStatus(0);
                vo.setClosedReason("所属区域已关闭，座位不可预约");
            } else if (vo.getStatus() == null || vo.getStatus() != 1) {
                vo.setEffectiveStatus(0);
                vo.setClosedReason(vo.getStatus() != null && vo.getStatus() == 2
                        ? "座位维修中，不可预约" : "座位已停用，不可预约");
            } else {
                vo.setEffectiveStatus(1);
            }
        }
        return list;
    }

    /**
     * 状态是否为开放。null 视为开放，避免历史数据缺状态时误伤。
     */
    private boolean isOpen(Integer status) {
        return status == null || status == 1;
    }

    /**
     * 校验所属区域存在。
     */
    private void checkAreaExists(Integer areaId) {
        if (areaId == null) {
            throw new BusinessException("所属区域不能为空");
        }
        Area area = areaMapper.selectById(areaId);
        if (area == null) {
            throw new BusinessException("所属区域不存在: " + areaId);
        }
    }

    /**
     * 校验座位编码全局唯一。
     */
    private void checkCodeUnique(String code, Long excludeId) {
        if (code == null || code.isBlank()) {
            throw new BusinessException("座位编码不能为空");
        }
        LambdaQueryWrapper<Seat> wrapper = new LambdaQueryWrapper<Seat>()
                .eq(Seat::getSeatCode, code);
        if (excludeId != null) {
            wrapper.ne(Seat::getSeatId, excludeId);
        }
        if (count(wrapper) > 0) {
            throw new BusinessException("座位编码已存在: " + code);
        }
    }

    /**
     * 校验同一区域内「列字母 + 行号」位置唯一。
     */
    private void checkPositionUnique(Integer areaId, String colLetter, Integer rowNum, Long excludeId) {
        if (areaId == null || colLetter == null || rowNum == null) {
            return;
        }
        LambdaQueryWrapper<Seat> wrapper = new LambdaQueryWrapper<Seat>()
                .eq(Seat::getAreaId, areaId)
                .eq(Seat::getColLetter, colLetter)
                .eq(Seat::getRowNum, rowNum);
        if (excludeId != null) {
            wrapper.ne(Seat::getSeatId, excludeId);
        }
        if (count(wrapper) > 0) {
            throw new BusinessException("该区域下座位位置已存在: " + colLetter + "排" + rowNum);
        }
    }

    /**
     * 校验同一区域内座位编号唯一。
     */
    private void checkSeatNoUnique(Integer areaId, String seatNo, Long excludeId) {
        if (areaId == null || seatNo == null || seatNo.isBlank()) {
            return;
        }
        LambdaQueryWrapper<Seat> wrapper = new LambdaQueryWrapper<Seat>()
                .eq(Seat::getAreaId, areaId)
                .eq(Seat::getSeatNo, seatNo);
        if (excludeId != null) {
            wrapper.ne(Seat::getSeatId, excludeId);
        }
        if (count(wrapper) > 0) {
            throw new BusinessException("该区域下座位编号已存在: " + seatNo);
        }
    }

    /**
     * 填充默认值。createdAt / updatedAt / deleted 由 MyMetaObjectHandler 自动填充。
     */
    private void applyDefaults(Seat seat) {
        if (seat.getStatus() == null) {
            seat.setStatus(1);
        }
    }
}
