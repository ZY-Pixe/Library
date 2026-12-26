package com.lib.component;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lib.common.BusinessException;
import com.lib.entity.Reservation;
import com.lib.mapper.ReservationMapper;
import org.springframework.stereotype.Component;

import java.util.Collection;

/**
 * 空间删除前的业务保护：禁止删除仍被有效预约占用的座位及其上级空间。
 *
 * <p>楼栋 / 楼层 / 区域 / 座位的删除都是级联逻辑软删，数据本身可以恢复；
 * 但把正在占用的座位软删后，预约记录会指向一个「不存在」的座位，
 * 用户看到的预约信息会残缺。因此在删除前统一拦截。</p>
 */
@Component
public class SpaceDeleteGuard {

    private final ReservationMapper reservationMapper;

    public SpaceDeleteGuard(ReservationMapper reservationMapper) {
        this.reservationMapper = reservationMapper;
    }

    /**
     * 校验给定座位上不存在有效预约（active_flag = 1）。
     *
     * @param seatIds 待删除的座位ID集合
     * @param target  待删除对象的描述，用于友好提示
     */
    public void checkNoActiveReservations(Collection<Long> seatIds, String target) {
        if (seatIds == null || seatIds.isEmpty()) {
            return;
        }
        Long count = reservationMapper.selectCount(new LambdaQueryWrapper<Reservation>()
                .in(Reservation::getSeatId, seatIds)
                .eq(Reservation::getActiveFlag, 1));
        if (count != null && count > 0) {
            throw new BusinessException(400,
                    "「" + target + "」下存在 " + count + " 个正在使用的有效预约，请先取消预约后再删除");
        }
    }
}
