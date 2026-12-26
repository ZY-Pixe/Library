package com.lib.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;

/**
 * Excel 导入行模型。
 *
 * <p>对应导入模板的列：
 * <ul>
 *     <li>用户名 —— 必填，登录账号</li>
 *     <li>昵称 —— 必填</li>
 *     <li>学院 —— 必填，须为学院字典中已有名称</li>
 *     <li>专业 —— 必填，须属于上面的学院</li>
 *     <li>班级 —— 必填，须属于上面的专业</li>
 *     <li>角色编码 —— 必填，teacher / student / librarian / super_admin 之一</li>
 *     <li>状态 —— 选填，启用 / 禁用，默认启用</li>
 * </ul>
 * 密码统一使用初始密码 a12345678，不在 Excel 中填写。</p>
 */
@Data
public class UserImportRow {

    /** 用户名 */
    @ExcelProperty("用户名")
    private String username;

    /** 昵称 */
    @ExcelProperty("昵称")
    private String nickname;

    /** 学院 */
    @ExcelProperty("学院")
    private String college;

    /** 专业 */
    @ExcelProperty("专业")
    private String major;

    /** 班级 */
    @ExcelProperty("班级")
    private String className;

    /** 角色编码 */
    @ExcelProperty("角色编码")
    private String roleCode;

    /** 状态：启用 / 禁用 */
    @ExcelProperty("状态")
    private String status;
}
