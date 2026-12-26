package com.lib.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.spring.service.IService;
import com.lib.dto.UserImportRow;
import com.lib.dto.UserQuery;
import com.lib.dto.UserSaveRequest;
import com.lib.entity.User;
import com.lib.vo.RoleVO;
import com.lib.vo.UserImportResult;
import com.lib.vo.UserVO;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 用户管理服务。
 */
public interface UserService extends IService<User> {

    /**
     * 分页查询用户（含角色信息）。
     */
    IPage<UserVO> pageUsers(UserQuery query, Long pageNum, Long pageSize);

    /**
     * 查询用户详情（含角色），不存在返回 null。
     */
    UserVO getUserDetail(Long userId);

    /**
     * 查询全部角色（供前端分配角色时下拉选择）。
     */
    List<RoleVO> listAllRoles();

    /**
     * 新增用户。
     */
    UserVO createUser(UserSaveRequest request);

    /**
     * 修改用户（用户名、昵称、学院、专业、班级、头像、状态、角色）。
     */
    UserVO updateUser(UserSaveRequest request);

    /**
     * 逻辑删除单个用户。
     */
    void deleteUser(Long userId);

    /**
     * 批量逻辑删除用户，同时清理其角色关联。
     */
    int batchDeleteUsers(List<Long> userIds);

    /**
     * 重置用户密码为初始密码。
     */
    void resetPassword(Long userId);

    /**
     * 通过 Excel 批量导入用户。
     */
    UserImportResult importFromExcel(MultipartFile file);

    /**
     * 校验导入的行数据，返回可直接落库的用户列表与失败明细。
     */
    UserImportResult parseImportRows(List<UserImportRow> rows);
}
