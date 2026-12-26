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
 * 楼栋实体，对应表 building。
 */
@Data
@TableName("building")
public class Building implements Serializable {

    /** 楼栋ID */
    @TableId(value = "building_id", type = IdType.AUTO)
    private Long buildingId;

    /** 楼栋编码，唯一 */
    private String buildingCode;

    /** 楼栋名称 */
    private String buildingName;

    /** 地址 */
    private String address;

    /** 开放时间 */
    private LocalTime openTime;

    /** 关闭时间 */
    private LocalTime closeTime;

    /** 状态：1=开放，0=停用 */
    private Integer status;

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
