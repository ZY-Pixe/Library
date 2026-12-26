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
 * 楼层实体，对应表 floor。
 */
@Data
@TableName("floor")
public class Floor implements Serializable {

    /** 楼层ID */
    @TableId(value = "floor_id", type = IdType.AUTO)
    private Integer floorId;

    /** 所属楼栋ID */
    private Integer buildingId;

    /** 楼层编码，同一楼栋下唯一 */
    private String floorCode;

    /** 楼层名称 */
    private String floorName;

    /** 状态：1=开放，0=停用 */
    private Integer status;

    /** 开放时间（继承自所属楼栋，非数据库字段） */
    @TableField(exist = false)
    private LocalTime openTime;

    /** 关闭时间（继承自所属楼栋，非数据库字段） */
    @TableField(exist = false)
    private LocalTime closeTime;

    /** 有效状态：1=开放 0=关闭（楼栋停用时本楼层跟着关闭） */
    @TableField(exist = false)
    private Integer effectiveStatus;

    /** 关闭原因（上一级关闭时说明是哪一级关闭） */
    @TableField(exist = false)
    private String closedReason;

    /** 排序值 */
    private Integer sort;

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
