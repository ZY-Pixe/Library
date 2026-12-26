package com.lib.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 座位预约实体，对应表 reservation。
 *
 * <p>每个座位每天至多一条有效预约。</p>
 */
@Data
@TableName("reservation")
public class Reservation implements Serializable {

    /** 预约ID */
    @TableId(value = "reservation_id", type = IdType.AUTO)
    private Long reservationId;

    /** 座位ID */
    private Long seatId;

    /** 预约人ID */
    private Long userId;

    /** 预约人用户名（冗余，便于查询展示） */
    private String username;

    /** 预约日期 */
    private LocalDate reserveDate;

    /** 新预约统一使用 allday，旧记录保留原时段。 */
    private String period;

    /** 状态：1=有效 2=已取消 3=已完成 */
    private Integer status;

    /**
     * 有效标记：1=占用中，NULL=不占用。
     *
     * <p>用于唯一索引 uk_seat_day_active 规避「取消后重约再取消」的冲突，
     * 详见 db/reservation.sql 注释。</p>
     */
    private Integer activeFlag;

    /** 备注 */
    private String remark;

    /** 取消时间 */
    private LocalDateTime cancelledAt;

    private LocalDateTime checkedInAt;

    /** 创建时间 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    /** 更新时间 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    /** 逻辑删除标记 */
    @TableLogic(value = "'1970-01-01 00:00:00.000'", delval = "now(3)")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime deleted;
}
