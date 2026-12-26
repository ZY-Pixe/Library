package com.lib.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * 座位实体，对应表 seat。
 */
@Data
@TableName("seat")
public class Seat implements Serializable {

    /** 座位ID */
    @TableId(value = "seat_id", type = IdType.AUTO)
    private Long seatId;

    /** 所属区域ID */
    private Integer areaId;

    /** 座位所在列字母 */
    private String colLetter;

    /** 座位所在行号 */
    private Integer rowNum;

    /** 座位编号，同一区域内唯一 */
    private String seatNo;

    /** 座位唯一编码，全局唯一 */
    private String seatCode;

    /** 状态：1=可用 2=维修 3=停用 */
    private Integer status;

    /** 开放时间（继承自所属楼栋，非数据库字段） */
    @TableField(exist = false)
    private LocalTime openTime;

    /** 关闭时间（继承自所属楼栋，非数据库字段） */
    @TableField(exist = false)
    private LocalTime closeTime;

    /** 有效状态：1=开放 0=关闭（楼栋、楼层或区域停用时本座位跟着关闭） */
    @TableField(exist = false)
    private Integer effectiveStatus;

    /** 关闭原因（上一级关闭时说明是哪一级关闭） */
    @TableField(exist = false)
    private String closedReason;

    /** 备注 */
    private String remark;

    /** 创建时间 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    /** 更新时间 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    /** 逻辑删除标记：值为删除时间，未删除为 1970-01-01 00:00:00 */
    @TableLogic(value = "'1970-01-01 00:00:00.000'", delval = "now(3)")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime deleted;
}
