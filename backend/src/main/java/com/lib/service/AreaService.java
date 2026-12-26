package com.lib.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.spring.service.IService;
import com.lib.dto.AreaQuery;
import com.lib.entity.Area;

/**
 * 区域服务。
 */
public interface AreaService extends IService<Area> {

    /**
     * 分页查询区域。
     */
    IPage<Area> pageArea(AreaQuery query);

    /**
     * 根据ID查询区域，不存在则抛业务异常。
     */
    Area getByIdOrThrow(Integer areaId);

    /**
     * 新增区域。
     */
    void createArea(Area area);

    /**
     * 更新区域。
     */
    void updateArea(Area area);

    /**
     * 删除区域（级联删除其下座位）。
     */
    void deleteArea(Integer areaId);
}
