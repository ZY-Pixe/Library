package com.lib.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 用户新增 / 修改请求。
 */
@Data
public class UserSaveRequest {

    /** 用户ID，修改时必填 */
    private Long userId;

    /** 登录用户名 */
    @NotBlank(message = "用户名不能为空")
    @Size(max = 50, message = "用户名长度不能超过 50")
    private String username;

    /** 昵称 */
    @NotBlank(message = "昵称不能为空")
    @Size(max = 50, message = "昵称长度不能超过 50")
    private String nickname;

    /** 学院（必填，须存在于学院字典） */
    @NotBlank(message = "学院不能为空")
    @Size(max = 100, message = "学院长度不能超过 100")
    private String college;

    /** 专业（必填，须属于所选学院） */
    @NotBlank(message = "专业不能为空")
    @Size(max = 100, message = "专业长度不能超过 100")
    private String major;

    /** 班级（必填，须属于所选专业） */
    @NotBlank(message = "班级不能为空")
    @Size(max = 100, message = "班级长度不能超过 100")
    private String className;

    /** 头像地址 */
    @Size(max = 500, message = "头像地址长度不能超过 500")
    private String avatar;

    /** 状态：1=启用 0=禁用 */
    private Integer status = 1;

    /** 密码，新增时可选（不填则用初始密码） */
    @Size(min = 8, max = 30, message = "密码长度需在 8-30 位之间")
    private String password;

    /** 角色编码（只能传一个），如 ["teacher"] */
    @NotEmpty(message = "至少需要分配一个角色")
    private List<String> roleCodes;
}
