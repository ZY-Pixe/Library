package com.lib.controller;

import com.lib.common.PermissionCodes;
import com.lib.common.Result;
import com.lib.dto.AreaQuery;
import com.lib.entity.Area;
import com.lib.service.AreaService;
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

/**
 * 区域接口。
 */
@RestController
@RequestMapping("/api/areas")
@RequiredArgsConstructor
public class AreaController {

    private final AreaService areaService;

    /**
     * 分页查询区域。
     */
    @RequirePermission(PermissionCodes.AREA_LIST)
    @GetMapping
    public Result<?> page(AreaQuery query) {
        return Result.success(areaService.pageArea(query));
    }

    /** 预约页面使用座位图权限读取区域选项。 */
    @RequirePermission(PermissionCodes.SEATMAP_VIEW)
    @GetMapping("/booking-options")
    public Result<?> bookingOptions(AreaQuery query) {
        return Result.success(areaService.pageArea(query));
    }

    /**
     * 根据ID查询区域。
     */
    @RequirePermission(PermissionCodes.AREA_LIST)
    @GetMapping("/{areaId}")
    public Result<Area> get(@PathVariable Integer areaId) {
        return Result.success(areaService.getByIdOrThrow(areaId));
    }

    /**
     * 新增区域。
     */
    @RequirePermission(PermissionCodes.AREA_ADD)
    @PostMapping
    public Result<Void> create(@RequestBody Area area) {
        areaService.createArea(area);
        return Result.success("新增区域成功", null);
    }

    /**
     * 更新区域。
     */
    @RequirePermission(PermissionCodes.AREA_EDIT)
    @PutMapping("/{areaId}")
    public Result<Void> update(@PathVariable Integer areaId, @RequestBody Area area) {
        area.setAreaId(areaId);
        areaService.updateArea(area);
        return Result.success("更新区域成功", null);
    }

    /**
     * 删除区域。
     */
    @RequirePermission(PermissionCodes.AREA_DELETE)
    @DeleteMapping("/{areaId}")
    public Result<Void> delete(@PathVariable Integer areaId) {
        areaService.deleteArea(areaId);
        return Result.success("删除区域成功", null);
    }
}
