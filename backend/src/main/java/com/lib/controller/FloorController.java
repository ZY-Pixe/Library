package com.lib.controller;

import com.lib.common.PermissionCodes;
import com.lib.common.Result;
import com.lib.dto.FloorQuery;
import com.lib.entity.Floor;
import com.lib.service.FloorService;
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
 * 楼层接口。
 */
@RestController
@RequestMapping("/api/floors")
@RequiredArgsConstructor
public class FloorController {

    private final FloorService floorService;

    /**
     * 分页查询楼层。
     */
    @RequirePermission(PermissionCodes.FLOOR_LIST)
    @GetMapping
    public Result<?> page(FloorQuery query) {
        return Result.success(floorService.pageFloor(query));
    }

    /**
     * 根据ID查询楼层。
     */
    @RequirePermission(PermissionCodes.FLOOR_LIST)
    @GetMapping("/{floorId}")
    public Result<Floor> get(@PathVariable Integer floorId) {
        return Result.success(floorService.getByIdOrThrow(floorId));
    }

    /**
     * 新增楼层。
     */
    @RequirePermission(PermissionCodes.FLOOR_ADD)
    @PostMapping
    public Result<Void> create(@RequestBody Floor floor) {
        floorService.createFloor(floor);
        return Result.success("新增楼层成功", null);
    }

    /**
     * 更新楼层。
     */
    @RequirePermission(PermissionCodes.FLOOR_EDIT)
    @PutMapping("/{floorId}")
    public Result<Void> update(@PathVariable Integer floorId, @RequestBody Floor floor) {
        floor.setFloorId(floorId);
        floorService.updateFloor(floor);
        return Result.success("更新楼层成功", null);
    }

    /**
     * 删除楼层。
     */
    @RequirePermission(PermissionCodes.FLOOR_DELETE)
    @DeleteMapping("/{floorId}")
    public Result<Void> delete(@PathVariable Integer floorId) {
        floorService.deleteFloor(floorId);
        return Result.success("删除楼层成功", null);
    }
}
