package com.lib.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.lib.common.BusinessException;
import com.lib.common.PeriodUtil;
import com.lib.common.LoginUser;
import com.lib.common.PermissionCodes;
import com.lib.common.SpaceOpenState;
import com.lib.dto.ReservationCreateRequest;
import com.lib.dto.ReservationQuery;
import com.lib.entity.Area;
import com.lib.entity.Floor;
import com.lib.entity.Building;
import com.lib.entity.Reservation;
import com.lib.entity.Seat;
import com.lib.entity.User;
import com.lib.component.SpaceOpenGuard;
import com.lib.mapper.AreaMapper;
import com.lib.mapper.BuildingMapper;
import com.lib.mapper.FloorMapper;
import com.lib.mapper.ReservationMapper;
import com.lib.mapper.SeatMapper;
import com.lib.mapper.UserMapper;
import com.lib.service.ReservationService;
import com.lib.service.EngagementService;
import com.lib.service.OperationsService;
import com.lib.vo.ReservationVO;
import com.lib.vo.SeatMapVO;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 座位预约服务实现。
 */
@Service
public class ReservationServiceImpl extends ServiceImpl<ReservationMapper, Reservation>
        implements ReservationService {

    /** 状态：有效 */
    private static final int STATUS_ACTIVE = 1;
    /** 状态：已取消 */
    private static final int STATUS_CANCELLED = 2;
    /** 状态：已完成 */
    private static final int STATUS_FINISHED = 3;
    private static final int STATUS_VIOLATION = 4;

    /** 座位状态：可用 */
    private static final int SEAT_AVAILABLE = 1;

    private final SeatMapper seatMapper;
    private final AreaMapper areaMapper;
    private final FloorMapper floorMapper;
    private final BuildingMapper buildingMapper;
    private final UserMapper userMapper;
    private final SpaceOpenGuard openGuard;
    private final EngagementService engagementService;
    private final OperationsService operationsService;
    private final JdbcTemplate jdbc;

    public ReservationServiceImpl(SeatMapper seatMapper, AreaMapper areaMapper,
                                  FloorMapper floorMapper, BuildingMapper buildingMapper,
                                  UserMapper userMapper, SpaceOpenGuard openGuard,
                                  EngagementService engagementService, OperationsService operationsService, JdbcTemplate jdbc) {
        this.seatMapper = seatMapper;
        this.areaMapper = areaMapper;
        this.floorMapper = floorMapper;
        this.buildingMapper = buildingMapper;
        this.userMapper = userMapper;
        this.openGuard = openGuard;
        this.engagementService = engagementService;
        this.operationsService = operationsService;
        this.jdbc = jdbc;
    }

    // 拒绝插队时，已完成的候补分配仍须提交。
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class, noRollbackFor = BusinessException.class)
    public ReservationVO createReservation(ReservationCreateRequest request) {
        LoginUser login = LoginUser.require();
        if (request.getReserveDate() == null) throw new BusinessException(400,"请选择预约日期");
        if (request.getSeatId() == null) throw new BusinessException(400,"请选择座位");
        if (request.getReserveDate().isBefore(LocalDate.now())) {
            throw new BusinessException(400, "不能预约过去的日期");
        }
        operationsService.prepareReservation(request.getSeatId(), request.getReserveDate(), login.getUserId());
        engagementService.assertNotBlacklisted(login.getUserId());

        // 同一座位同一天只能有一条有效预约。
        Reservation exists = getOne(new LambdaQueryWrapper<Reservation>()
                .eq(Reservation::getSeatId, request.getSeatId())
                .eq(Reservation::getReserveDate, request.getReserveDate())
                .eq(Reservation::getActiveFlag, 1)
                .last("limit 1"));
        if (exists != null) {
            String message = login.getUserId().equals(exists.getUserId())
                    ? "该座位已被你预约，请查看我的预约" : "该座位已被预约，可点击座位加入候补";
            throw new BusinessException(409, message);
        }

        operationsService.checkWaitlistAccess(request.getSeatId(), request.getReserveDate());

        Seat seat = seatMapper.selectById(request.getSeatId());
        if (seat == null) {
            throw new BusinessException(404, "座位不存在");
        }
        if (seat.getStatus() == null || seat.getStatus() != SEAT_AVAILABLE) {
            throw new BusinessException(400, "该座位当前不可预约");
        }

        // 预约覆盖楼栋当天开放时间。
        String period = PeriodUtil.ALL_DAY;

        boolean dateOverride = operationsService.checkOpening(seat.getSeatId(), request.getReserveDate(), period);
        openGuard.checkSeatBookable(seat.getSeatId(), period, dateOverride);
        SpaceOpenState bookingState=withDateOpening(openGuard.resolveBySeat(seat.getSeatId()),request.getReserveDate());
        if(bookingState==null || PeriodUtil.isPast(request.getReserveDate(),period,bookingState.getOpenTime(),bookingState.getCloseTime()))
            throw new BusinessException(400,"当天开放时间已结束，请选择其他日期");

        Reservation mine = getOne(new LambdaQueryWrapper<Reservation>()
                .eq(Reservation::getUserId, login.getUserId())
                .eq(Reservation::getActiveFlag, 1)
                .last("limit 1"));
        if (mine != null) {
            throw new BusinessException(400,
                    "你已有有效预约，请先在我的预约中取消当前座位的预约");
        }

        Reservation reservation = new Reservation();
        reservation.setSeatId(seat.getSeatId());
        reservation.setUserId(login.getUserId());
        reservation.setUsername(login.getUsername());
        reservation.setReserveDate(request.getReserveDate());
        reservation.setPeriod(period);
        reservation.setStatus(STATUS_ACTIVE);
        reservation.setActiveFlag(1);
        reservation.setRemark(request.getRemark());

        try {
            save(reservation);
        } catch (DuplicateKeyException e) {
            // 并发下另一个请求抢先预约到了同一座位，或同一用户的另一个请求抢先建了预约
            String message = e.getMessage() == null ? "" : e.getMessage();
            if (message.contains("uk_user_active")) {
                throw new BusinessException(400,
                        "你已有有效预约，请先在我的预约中取消当前座位的预约");
            }
            throw new BusinessException(409, "该座位刚刚已被预约，可点击座位加入候补");
        }

        operationsService.cancelOtherWaitlists(login.getUserId());

        // 走统一的 VO 填充逻辑，保证区域/楼栋/昵称等信息齐全
        Page<Reservation> single = new Page<>(1, 1, 1);
        single.setRecords(List.of(reservation));
        return fillVO(single).getRecords().get(0);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelReservation(Long reservationId) {
        LoginUser login = LoginUser.require();
        operationsService.lockReservationQueue();

        Reservation reservation = getById(reservationId);
        if (reservation == null) {
            throw new BusinessException(404, "预约记录不存在");
        }
        // 只有本人可以取消；管理员可取消任意记录
        if (!reservation.getUserId().equals(login.getUserId())
                && !login.hasPermission(PermissionCodes.RESERVATION_CANCEL_ANY)) {
            throw new BusinessException(403, "只能取消自己的预约");
        }
        if (reservation.getStatus() == null || reservation.getStatus() != STATUS_ACTIVE) {
            throw new BusinessException(400, "只有有效预约可以取消");
        }
        if (reservation.getCheckedInAt() != null) {
            throw new BusinessException(400, "已签到的预约请先签退");
        }

        // 取消后释放时段占用：status 改为已取消，active_flag 置 NULL
        //
        // 注意：不能用 updateById(entity)，MyBatis-Plus 默认的字段策略是
        // NOT_NULL，会跳过值为 null 的字段，导致 active_flag 仍是 1，
        // 座位无法被重新预约。这里用 LambdaUpdateWrapper 显式 set null。
        boolean updated = update(new LambdaUpdateWrapper<Reservation>()
                .eq(Reservation::getReservationId, reservationId)
                .eq(Reservation::getStatus, STATUS_ACTIVE)
                .isNull(Reservation::getCheckedInAt)
                .set(Reservation::getStatus, STATUS_CANCELLED)
                .set(Reservation::getActiveFlag, null)
                .set(Reservation::getCancelledAt, LocalDateTime.now()));
        if (!updated) {
            throw new BusinessException(400, "取消预约失败，请重试");
        }
        operationsService.allocateWaitlist(reservation.getReserveDate());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public IPage<ReservationVO> pageMyReservations(ReservationQuery query, boolean mine) {
        // 先释放已过期的记录，保证列表与实际占用名额一致
        operationsService.finishEndedReservations();
        LambdaQueryWrapper<Reservation> wrapper = buildWrapper(query, mine);
        // 「我的预约」= 仍在占用名额的记录（active_flag=1）。
        // 与 createReservation 的判定同源：占用中就必须先取消才能换座位。
        wrapper.eq(Reservation::getActiveFlag, 1)
                .orderByAsc(Reservation::getReserveDate)
                .orderByAsc(Reservation::getPeriod);

        IPage<Reservation> page = page(new Page<>(queryPageNum(query), queryPageSize(query)), wrapper);
        return fillVO(page);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public IPage<ReservationVO> pageRecords(ReservationQuery query, boolean mine) {
        operationsService.finishEndedReservations();
        LambdaQueryWrapper<Reservation> wrapper = buildWrapper(query, mine);
        switch (query.getCategory() == null ? ReservationQuery.Category.ALL : query.getCategory()) {
            case ALL -> { }
            case PENDING -> wrapper.eq(Reservation::getStatus, STATUS_ACTIVE)
                    .isNull(Reservation::getCheckedInAt);
            case FULFILLED -> wrapper.and(w -> w.eq(Reservation::getStatus, STATUS_FINISHED)
                    .or(a -> a.eq(Reservation::getStatus, STATUS_ACTIVE)
                            .isNotNull(Reservation::getCheckedInAt)));
            case CANCELLED -> wrapper.eq(Reservation::getStatus, STATUS_CANCELLED);
            case VIOLATION -> wrapper.eq(Reservation::getStatus, STATUS_VIOLATION);
        }
        // 正在使用的座位排在历史记录前，便于签到和签退。
        wrapper.orderByDesc(Reservation::getActiveFlag)
                .orderByDesc(Reservation::getReserveDate)
                .orderByDesc(Reservation::getReservationId);
        return fillVO(page(new Page<Reservation>(query.safePageNum(), query.safePageSize()), wrapper));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public IPage<ReservationVO> pageHistory(ReservationQuery query, boolean mine) {
        // 先释放已过期的记录，保证列表与实际占用名额一致
        operationsService.finishEndedReservations();
        LambdaQueryWrapper<Reservation> wrapper = buildWrapper(query, mine);

        // 历史记录 = 已取消 / 已完成 / 已过期不再占用名额的记录
        // 注意：active_flag 为 NULL 必须用 isNull()，
        // eq(active_flag, null) 生成的是 `active_flag = null`，永远匹配不到
        wrapper.isNull(Reservation::getActiveFlag)
                .orderByDesc(Reservation::getReserveDate)
                .orderByDesc(Reservation::getReservationId);

        IPage<Reservation> page = page(new Page<>(queryPageNum(query), queryPageSize(query)), wrapper);
        return fillVO(page);
    }

    @Override
    public SeatMapVO getSeatMap(Integer areaId, LocalDate date, String period) {
        Area area = areaMapper.selectById(areaId);
        if (area == null) {
            throw new BusinessException(404, "区域不存在");
        }

        SeatMapVO vo = new SeatMapVO();
        vo.setAreaId(area.getAreaId());
        vo.setAreaName(area.getAreaName());
        vo.setAreaType(area.getAreaType());
        vo.setFloorId(area.getFloorId());

        Floor floor = floorMapper.selectById(area.getFloorId());
        Building building = null;
        if (floor != null) {
            vo.setFloorName(floor.getFloorName());
            vo.setBuildingId((long) floor.getBuildingId());
            building = buildingMapper.selectById(floor.getBuildingId());
            if (building != null) {
                vo.setBuildingName(building.getBuildingName());
            }
        }

        // 开放 / 关闭时间继承自楼栋，楼层、区域、座位三者保持一致
        SpaceOpenState openState = withDateOpening(openGuard.resolveByArea(areaId),date);
        if (openState != null) {
            if (!Boolean.TRUE.equals(openState.getClosed()))
                vo.setPeriodOptions(java.util.Optional.ofNullable(
                        PeriodUtil.window(PeriodUtil.ALL_DAY, openState.getOpenTime(), openState.getCloseTime()))
                        .map(List::of).orElse(List.of()));
            var hours = PeriodUtil.window(PeriodUtil.ALL_DAY, openState.getOpenTime(), openState.getCloseTime());
            vo.setOpenTime(hours == null ? openState.getOpenTime() : hours.start());
            vo.setCloseTime(hours == null ? openState.getCloseTime() : hours.end());
            vo.setClosed(openState.getClosed());
            vo.setClosedReason(openState.getClosedReason());
            // 所选时段须与楼栋开放时间有交集
            boolean covered = period == null || period.isBlank() || openState.coversPeriod(period);
            vo.setPeriodCovered(covered);
            if (!covered) {
                vo.setPeriodUnavailableReason(openState.periodUnavailableReason(period));
            }
        }

        // 该区域的全部座位
        List<Seat> seats = seatMapper.selectList(new LambdaQueryWrapper<Seat>()
                .eq(Seat::getAreaId, areaId)
                .orderByAsc(Seat::getRowNum)
                .orderByAsc(Seat::getColLetter));

        // 返回所选日期各座位的占用记录。
        Map<Long, List<Reservation>> bySeat = Map.of();
        if (date != null && !seats.isEmpty()) {
            List<Reservation> reservations = list(new LambdaQueryWrapper<Reservation>()
                    .eq(Reservation::getReserveDate, date)
                    .in(Reservation::getSeatId, seats.stream().map(Seat::getSeatId).toList())
                    .eq(Reservation::getActiveFlag, 1));
            bySeat = reservations.stream().collect(Collectors.groupingBy(Reservation::getSeatId));
        }

        // 行列布局
        Set<String> colSet = new TreeSet<>();
        Set<Integer> rowSet = new TreeSet<>();
        List<SeatMapVO.SeatCellVO> cells = new ArrayList<>();
        for (Seat seat : seats) {
            colSet.add(seat.getColLetter());
            rowSet.add(seat.getRowNum());

            SeatMapVO.SeatCellVO cell = new SeatMapVO.SeatCellVO();
            cell.setSeatId(seat.getSeatId());
            cell.setColLetter(seat.getColLetter());
            cell.setRowNum(seat.getRowNum());
            cell.setSeatNo(seat.getSeatNo());
            cell.setSeatCode(seat.getSeatCode());
            cell.setStatus(seat.getStatus());
            cell.setRemark(seat.getRemark());
            List<Reservation> bookings = bySeat.getOrDefault(seat.getSeatId(), List.of());
            cell.setOccupiedPeriods(bookings.stream().map(Reservation::getPeriod).distinct().toList());
            Reservation occupied = bookings.stream()
                    .filter(r -> period == null || period.isBlank() || PeriodUtil.ALL_DAY.equals(period)
                            || PeriodUtil.ALL_DAY.equals(r.getPeriod()) || period.equals(r.getPeriod()))
                    .findFirst().orElse(null);
            cell.setOccupied(occupied != null);
            cell.setOccupiedBy(occupied == null ? null : occupied.getUsername());

            // 可预约性：上级关闭、时段不可用、座位自身不可用，三者任一命中即不可约
            String reason = resolveUnavailableReason(seat, openState, period);
            cell.setBookable(reason == null);
            cell.setUnavailableReason(reason);

            cells.add(cell);
        }

        vo.setColumns(new ArrayList<>(colSet));
        vo.setRows(new ArrayList<>(rowSet));
        vo.setSeats(cells);
        return vo;
    }

    private SpaceOpenState withDateOpening(SpaceOpenState state,LocalDate date) {
        if(state==null || Boolean.TRUE.equals(state.getClosed())) return state;
        Map<String,Object> override=operationsService.openingForBuilding(state.getBuildingId(),date);
        if(override.isEmpty()) return state;
        Object closed=override.get("closed");
        if(Boolean.TRUE.equals(closed) || (closed instanceof Number n && n.intValue()!=0)) {
            state.setClosed(true); state.setClosedReason("当天闭馆");
        } else {
            Object open=override.get("openTime"),close=override.get("closeTime");
            if(open instanceof java.sql.Time t) state.setOpenTime(t.toLocalTime());
            if(close instanceof java.sql.Time t) state.setCloseTime(t.toLocalTime());
            if(open instanceof java.time.LocalTime t) state.setOpenTime(t);
            if(close instanceof java.time.LocalTime t) state.setCloseTime(t);
        }
        return state;
    }

    /**
     * 判断座位不可预约的原因，可预约时返回 null。
     *
     * <p>顺序：上级（楼栋 / 楼层 / 区域）关闭 → 时段不在开放时间 → 座位自身状态。</p>
     */
    private String resolveUnavailableReason(Seat seat, SpaceOpenState openState, String period) {
        if (openState != null && Boolean.TRUE.equals(openState.getClosed())) {
            return openState.getClosedReason();
        }
        if (openState != null && period != null && !period.isBlank()
                && !openState.coversPeriod(period)) {
            return openState.periodUnavailableReason(period);
        }
        if (seat.getStatus() == null || seat.getStatus() != SEAT_AVAILABLE) {
            return seat.getStatus() != null && seat.getStatus() == 2
                    ? "该座位维修中，暂不可预约"
                    : "该座位已停用，不可预约";
        }
        return null;
    }

    @Override
    public List<Long> listOccupiedSeatIds(LocalDate date, String period) {
        if (date == null || period == null || period.isBlank()) {
            return List.of();
        }
        return list(new LambdaQueryWrapper<Reservation>()
                .eq(Reservation::getReserveDate, date)
                .and(w -> w.eq(Reservation::getPeriod, period).or().eq(Reservation::getPeriod, PeriodUtil.ALL_DAY))
                .eq(Reservation::getActiveFlag, 1))
                .stream()
                .map(Reservation::getSeatId)
                .distinct()
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ReservationVO getMyActiveReservation() {
        LoginUser login = LoginUser.current();
        if (login == null) {
            return null;
        }
        // 先释放已过期的记录，避免返回一条实际已失效的预约
        operationsService.finishEndedReservations();
        // 与 createReservation 的判定口径保持一致：只看 active_flag，
        // 不按时段是否过完来排除 —— 否则「今天上午」那条记录被前端当成没有预约，
        // 用户就能直接切换座位，与「必须先取消」的规则冲突
        Reservation active = getOne(new LambdaQueryWrapper<Reservation>()
                .eq(Reservation::getUserId, login.getUserId())
                .eq(Reservation::getActiveFlag, 1)
                .orderByDesc(Reservation::getReservationId)
                .last("limit 1"));
        if (active == null) {
            return null;
        }
        Page<Reservation> single = new Page<>(1, 1, 1);
        single.setRecords(List.of(active));
        return fillVO(single).getRecords().get(0);
    }

    /**
     * 构造通用查询条件。
     */
    private LambdaQueryWrapper<Reservation> buildWrapper(ReservationQuery query, boolean mine) {
        LoginUser login = LoginUser.current();
        LambdaQueryWrapper<Reservation> wrapper = new LambdaQueryWrapper<>();
        if (mine && login != null) {
            wrapper.eq(Reservation::getUserId, login.getUserId());
        }
        if (query.getUserId() != null && !mine) {
            wrapper.eq(Reservation::getUserId, query.getUserId());
        }
        wrapper.eq(query.getSeatId() != null, Reservation::getSeatId, query.getSeatId())
                .eq(query.getReserveDate() != null, Reservation::getReserveDate, query.getReserveDate())
                .eq(query.getPeriod() != null && !query.getPeriod().isBlank(),
                        Reservation::getPeriod, query.getPeriod())
                .eq(query.getStatus() != null, Reservation::getStatus, query.getStatus());
        return wrapper;
    }

    /**
     * 填充 VO（含座位与区域名称）。
     */
    private IPage<ReservationVO> fillVO(IPage<Reservation> page) {
        if (page.getRecords().isEmpty()) {
            Page<ReservationVO> empty = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
            empty.setRecords(List.of());
            return empty;
        }

        // 批量收集座位ID，避免 N+1 查询
        Set<Long> seatIds = page.getRecords().stream()
                .map(Reservation::getSeatId)
                .collect(Collectors.toSet());
        Map<Long, Seat> seatMap = seatMapper.selectBatchIds(seatIds).stream()
                .collect(Collectors.toMap(Seat::getSeatId, Function.identity()));

        Set<Integer> areaIds = seatMap.values().stream()
                .map(Seat::getAreaId)
                .collect(Collectors.toSet());
        Map<Integer, Area> areaMap = areaIds.isEmpty() ? Map.of()
                : areaMapper.selectBatchIds(areaIds).stream()
                .collect(Collectors.toMap(Area::getAreaId, Function.identity()));

        Set<Integer> floorIds = areaMap.values().stream()
                .map(Area::getFloorId)
                .collect(Collectors.toSet());
        Map<Integer, Floor> floorMap = floorIds.isEmpty() ? Map.of()
                : floorMapper.selectBatchIds(floorIds).stream()
                .collect(Collectors.toMap(Floor::getFloorId, Function.identity()));

        Set<Long> buildingIds = floorMap.values().stream()
                .map(f -> (long) f.getBuildingId())
                .collect(Collectors.toSet());
        Map<Long, Building> buildingMap = buildingIds.isEmpty() ? Map.of()
                : buildingMapper.selectBatchIds(buildingIds).stream()
                .collect(Collectors.toMap(Building::getBuildingId, Function.identity()));

        Set<Long> userIds = page.getRecords().stream()
                .map(Reservation::getUserId)
                .collect(Collectors.toSet());
        Map<Long, User> userMap = userMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(User::getUserId, Function.identity()));

        List<ReservationVO> records = page.getRecords().stream()
                .map(r -> toVO(r, seatMap.get(r.getSeatId()), areaMap, floorMap, buildingMap, userMap))
                .toList();

        // 批量读取尚未返回的暂离记录。
        List<Long> ids = records.stream()
                .filter(r -> r.getStatus() == STATUS_ACTIVE && r.getCheckedInAt() != null)
                .map(ReservationVO::getReservationId).toList();
        if (!ids.isEmpty()) {
            String placeholders = String.join(",", java.util.Collections.nCopies(ids.size(), "?"));
            Map<Long, LocalDateTime> leaves = jdbc.query(
                    "SELECT reservation_id,until_at FROM reservation_leave WHERE returned_at IS NULL AND reservation_id IN (" + placeholders + ")",
                    (rs, rowNum) -> Map.entry(rs.getLong("reservation_id"), rs.getTimestamp("until_at").toLocalDateTime()),
                    ids.toArray()).stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
            for (ReservationVO record : records) {
                LocalDateTime until = leaves.get(record.getReservationId());
                if (until != null) {
                    record.setLeftUntil(until);
                    record.setStatusName(until.isAfter(LocalDateTime.now()) ? "暂离中" : "暂离超时");
                }
            }
        }

        Page<ReservationVO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(records);
        return result;
    }

    /**
     * 单条记录转 VO（带各类名称）。
     */
    private ReservationVO toVO(Reservation r, Seat seat,
                               Map<Integer, Area> areaMap,
                               Map<Integer, Floor> floorMap,
                               Map<Long, Building> buildingMap,
                               Map<Long, User> userMap) {
        ReservationVO vo = new ReservationVO();
        vo.setReservationId(r.getReservationId());
        vo.setSeatId(r.getSeatId());
        vo.setUserId(r.getUserId());
        vo.setUsername(r.getUsername());
        vo.setReserveDate(r.getReserveDate());
        vo.setPeriod(r.getPeriod());
        vo.setPeriodName(PeriodUtil.name(r.getPeriod()));
        vo.setStatus(r.getStatus());
        vo.setStatusName(statusName(r));
        vo.setCheckedInAt(r.getCheckedInAt());
        vo.setRemark(r.getRemark());
        vo.setCancelledAt(r.getCancelledAt());
        vo.setCreatedAt(r.getCreatedAt());

        if (seat != null) {
            vo.setSeatNo(seat.getSeatNo());
            vo.setSeatCode(seat.getSeatCode());
            vo.setAreaId(seat.getAreaId());
            Area area = areaMap.get(seat.getAreaId());
            if (area != null) {
                vo.setAreaName(area.getAreaName());
                vo.setFloorId(area.getFloorId());
                Floor floor = floorMap.get(area.getFloorId());
                if (floor != null) {
                    vo.setFloorName(floor.getFloorName());
                    vo.setBuildingId((long) floor.getBuildingId());
                    // 注意：Floor.buildingId 是 Integer，而 buildingMap 的键是 Long，
                    // 必须转成 long 再查，否则 get 返回 null，楼栋名称会丢
                    Building building = buildingMap.get((long) floor.getBuildingId());
                    if (building != null) {
                        vo.setBuildingName(building.getBuildingName());
                    }
                }
            }
        }

        User user = userMap.get(r.getUserId());
        if (user != null) {
            vo.setNickname(user.getNickname());
        }
        return vo;
    }

    /**
     * 展示已落库的状态，超时结果由定时任务确认。
     */
    private String statusName(Reservation r) {
        if (r.getStatus() != null && r.getStatus() == STATUS_VIOLATION) {
            return "预约超时";
        }
        if (r.getStatus() != null && r.getStatus() == STATUS_CANCELLED) {
            return "已取消";
        }
        if (r.getStatus() != null && r.getStatus() == STATUS_FINISHED) {
            return "已完成";
        }
        if (r.getCheckedInAt() != null) {
            return "已签到";
        }
        return "预约中";
    }

    private Long queryPageNum(ReservationQuery query) {
        return query.getPageNum() == null ? 1L : query.getPageNum();
    }

    private Long queryPageSize(ReservationQuery query) {
        return query.getPageSize() == null ? 10L : query.getPageSize();
    }
}
