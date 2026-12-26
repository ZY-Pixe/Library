package com.lib.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 区域查询条件。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class AreaQuery extends PageQuery {

    /** 所属楼层ID */
    private Integer floorId;

    /** 区域类型 */
    private Integer areaType;
}
