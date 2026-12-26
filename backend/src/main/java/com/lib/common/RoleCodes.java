package com.lib.common;

/**
 * 角色编码常量，与 db/rbac.sql 中 role 表的 role_code 一一对应。
 *
 * <p>系统固定四种身份，一个用户只能选择一个：
 * <ul>
 *     <li>{@link #TEACHER} 教师 —— 可查看空间、预约座位</li>
 *     <li>{@link #STUDENT} 学生 —— 与教师权限相同</li>
 *     <li>{@link #LIBRARIAN} 图书管理员 —— 兼具教师/学生的预约权限，另可维护空间与预约，并只读查询用户</li>
 *     <li>{@link #SUPER_ADMIN} 超级管理员 —— 拥有全部权限，含用户增删改查</li>
 * </ul>
 * 图书管理员角色本身已包含教师与学生的权限，无需再叠加其他角色。</p>
 */
public final class RoleCodes {

    /** 教师 */
    public static final String TEACHER = "teacher";

    /** 学生 */
    public static final String STUDENT = "student";

    /** 图书管理员 */
    public static final String LIBRARIAN = "librarian";

    /** 超级管理员（唯一拥有用户管理权限的角色） */
    public static final String SUPER_ADMIN = "super_admin";

    private RoleCodes() {
    }
}
