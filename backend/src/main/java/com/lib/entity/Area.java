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
 * 区域实体，对应表 area（如 A 区、B 区、自习区）。
 */
@Data
@TableName("area")
public class Area implements Serializable {

    /** 区域ID */
    @TableId(value = "area_id", type = IdType.AUTO)
    private Integer areaId;

    /** 所属楼层ID */
    private Integer floorId;

    /** 区域编码，同一楼层下唯一 */
    private String areaCode;

    /** 区域名称 */
    private String areaName;

    /** 区域类型：1=自习区 2=阅览区 3=电子阅览区 4=研讨室 */
    private Integer areaType;

    /** 区域平面图地址 */
    private String planImage;

    /** 状态：1=开放，0=停用 */
    private Integer status;

    /** 开放时间（继承自所属楼栋，非数据库字段） */
    @TableField(exist = false)
    private LocalTime openTime;

    /** 关闭时间（继承自所属楼栋，非数据库字段） */
    @TableField(exist = false)
    private LocalTime closeTime;

    /** 有效状态：1=开放 0=关闭（楼栋或楼层停用时本区域跟着关闭） */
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
