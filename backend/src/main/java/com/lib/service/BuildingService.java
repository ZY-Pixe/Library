package com.lib.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.spring.service.IService;
import com.lib.dto.PageQuery;
import com.lib.entity.Building;
import com.lib.vo.BuildingTreeVO;

import java.util.List;

/**
 * 楼栋服务。
 */
public interface BuildingService extends IService<Building> {

    /**
     * 分页查询楼栋。
     */
    IPage<Building> pageBuilding(PageQuery query);

    /**
     * 根据ID查询楼栋，不存在则抛业务异常。
     */
    Building getByIdOrThrow(Long buildingId);

    /**
     * 新增楼栋。
     */
    void createBuilding(Building building);

    /**
     * 更新楼栋。
     */
    void updateBuilding(Building building);

    /**
     * 删除楼栋（数据库外键 ON DELETE CASCADE，会级联删除楼层、区域、座位）。
     */
    void deleteBuilding(Long buildingId);

    /**
     * 查询楼栋-楼层-区域-座位完整树。
     */
    List<BuildingTreeVO> tree();
}
