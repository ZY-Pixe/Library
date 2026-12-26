package com.lib.controller;

import com.lib.common.PermissionCodes;
import com.lib.common.Result;
import com.lib.dto.PageQuery;
import com.lib.entity.Building;
import com.lib.service.BuildingService;
import com.lib.vo.BuildingTreeVO;
import com.lib.config.RequirePermission;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 楼栋接口。
 */
@RestController
@RequestMapping("/api/buildings")
@RequiredArgsConstructor
public class BuildingController {

    private final BuildingService buildingService;

    /**
     * 分页查询楼栋。
     */
    @RequirePermission(PermissionCodes.BUILDING_LIST)
    @GetMapping
    public Result<?> page(PageQuery query) {
        return Result.success(buildingService.pageBuilding(query));
    }

    /**
     * 查询楼栋-楼层-区域-座位树。
     */
    @RequirePermission(PermissionCodes.BUILDING_LIST)
    @GetMapping("/tree")
    public Result<List<BuildingTreeVO>> tree() {
        return Result.success(buildingService.tree());
    }

    /**
     * 根据ID查询楼栋。
     */
    @RequirePermission(PermissionCodes.BUILDING_LIST)
    @GetMapping("/{buildingId}")
    public Result<Building> get(@PathVariable Long buildingId) {
        return Result.success(buildingService.getByIdOrThrow(buildingId));
    }

    /**
     * 新增楼栋。
     */
    @RequirePermission(PermissionCodes.BUILDING_ADD)
    @PostMapping
    public Result<Void> create(@RequestBody Building building) {
        buildingService.createBuilding(building);
        return Result.success("新增楼栋成功", null);
    }

    /**
     * 更新楼栋。
     */
    @RequirePermission(PermissionCodes.BUILDING_EDIT)
    @PutMapping("/{buildingId}")
    public Result<Void> update(@PathVariable Long buildingId, @RequestBody Building building) {
        building.setBuildingId(buildingId);
        buildingService.updateBuilding(building);
        return Result.success("更新楼栋成功", null);
    }

    /**
     * 删除楼栋。
     */
    @RequirePermission(PermissionCodes.BUILDING_DELETE)
    @DeleteMapping("/{buildingId}")
    public Result<Void> delete(@PathVariable Long buildingId) {
        buildingService.deleteBuilding(buildingId);
        return Result.success("删除楼栋成功", null);
    }
}
