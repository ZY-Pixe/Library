package com.lib.common;

/**
 * 权限码常量，与 db/rbac.sql 中 permission 表的 permission_code 一一对应。
 *
 * <p>后端用 {@code @RequirePermission} 标注接口，前端用同一份编码控制菜单与按钮，
 * 避免出现「前端叫 building:add、后端叫 building:create」这类对不上的问题。</p>
 */
public final class PermissionCodes {

    /** 超级通配，拥有该权限的角色跳过一切权限校验 */
    public static final String ALL = "*:*:*";

    public static final String STATISTICS_VIEW = "statistics:view";

    public static final String BUILDING_VIEW = "building:view";
    public static final String BUILDING_LIST = "building:list";
    public static final String BUILDING_ADD = "building:add";
    public static final String BUILDING_EDIT = "building:edit";
    public static final String BUILDING_DELETE = "building:delete";

    public static final String FLOOR_VIEW = "floor:view";
    public static final String FLOOR_LIST = "floor:list";
    public static final String FLOOR_ADD = "floor:add";
    public static final String FLOOR_EDIT = "floor:edit";
    public static final String FLOOR_DELETE = "floor:delete";

    public static final String AREA_VIEW = "area:view";
    public static final String AREA_LIST = "area:list";
    public static final String AREA_ADD = "area:add";
    public static final String AREA_EDIT = "area:edit";
    public static final String AREA_DELETE = "area:delete";

    public static final String SEAT_VIEW = "seat:view";
    public static final String SEAT_LIST = "seat:list";
    public static final String SEAT_ADD = "seat:add";
    public static final String SEAT_EDIT = "seat:edit";
    public static final String SEAT_DELETE = "seat:delete";

    public static final String RESERVATION_VIEW = "reservation:view";
    public static final String RESERVATION_LIST = "reservation:list";
    public static final String RESERVATION_CREATE = "reservation:create";
    public static final String RESERVATION_CANCEL = "reservation:cancel";
    public static final String RESERVATION_CANCEL_ANY = "reservation:cancelAny";
    public static final String RESERVATION_LIST_ALL = "reservation:listAll";
    public static final String SEATMAP_VIEW = "seatmap:view";

    public static final String USER_VIEW = "user:view";
    public static final String USER_LIST = "user:list";
    public static final String USER_ADD = "user:add";
    public static final String USER_EDIT = "user:edit";
    public static final String USER_DELETE = "user:delete";
    public static final String USER_BATCH_DELETE = "user:batchDelete";
    public static final String USER_IMPORT = "user:import";
    public static final String USER_RESET_PWD = "user:resetPwd";
    public static final String USER_ASSIGN_ROLE = "user:assignRole";

    public static final String ROLE_VIEW = "role:view";
    public static final String ROLE_LIST = "role:list";
    public static final String ROLE_ASSIGN_PERMISSION = "role:assignPermission";

    private PermissionCodes() {
    }
}
