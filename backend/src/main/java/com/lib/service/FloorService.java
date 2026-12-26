package com.lib.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.spring.service.IService;
import com.lib.dto.FloorQuery;
import com.lib.entity.Floor;

/**
 * 楼层服务。
 */
public interface FloorService extends IService<Floor> {

    /**
     * 分页查询楼层。
     */
    IPage<Floor> pageFloor(FloorQuery query);

    /**
     * 根据ID查询楼层，不存在则抛业务异常。
     */
    Floor getByIdOrThrow(Integer floorId);

    /**
     * 新增楼层。
     */
    void createFloor(Floor floor);

    /**
     * 更新楼层。
     */
    void updateFloor(Floor floor);

    /**
     * 删除楼层（级联删除其下区域与座位）。
     */
    void deleteFloor(Integer floorId);
}
