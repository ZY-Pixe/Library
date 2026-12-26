package com.lib.service.impl;

import com.alibaba.excel.EasyExcel;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.lib.common.BusinessException;
import com.lib.common.LoginUser;
import com.lib.dto.UserImportRow;
import com.lib.dto.UserQuery;
import com.lib.dto.UserSaveRequest;
import com.lib.entity.Role;
import com.lib.entity.User;
import com.lib.entity.UserRole;
import com.lib.mapper.RoleMapper;
import com.lib.mapper.UserMapper;
import com.lib.mapper.UserRoleMapper;
import com.lib.service.DictionaryService;
import com.lib.service.UserService;
import com.lib.vo.RoleVO;
import com.lib.vo.UserImportResult;
import com.lib.vo.UserRoleRow;
import com.lib.vo.UserVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 用户管理服务实现。
 *
 * <p>用户与角色通过 user_role 关联表多对多绑定，
 * 增删改用户时同步维护关联表，避免留下脏关联。</p>
 */
@Service
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements UserService {

    private static final Logger log = LoggerFactory.getLogger(UserServiceImpl.class);

    /** 初始密码，导入和新增时未指定密码则用这个 */
    public static final String DEFAULT_PASSWORD = "a12345678";

    private final UserMapper userMapper;
    private final RoleMapper roleMapper;
    private final UserRoleMapper userRoleMapper;
    private final DictionaryService dictionaryService;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public UserServiceImpl(UserMapper userMapper, RoleMapper roleMapper,
                            UserRoleMapper userRoleMapper, DictionaryService dictionaryService) {
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
        this.userRoleMapper = userRoleMapper;
        this.dictionaryService = dictionaryService;
    }

    /**
     * 校验学院 / 专业 / 班级：三者必填，且专业属于学院、班级属于该专业。
     *
     * @throws BusinessException 任一字段为空或归属不匹配
     */
    private void checkClassification(String college, String major, String className) {
        if (college == null || major == null || className == null) {
            throw new BusinessException("学院、专业、班级均为必填项");
        }
        if (!dictionaryService.collegeExists(college)) {
            throw new BusinessException("学院不存在: " + college);
        }
        if (!dictionaryService.majorBelongsTo(college, major)) {
            throw new BusinessException("专业「" + major + "」不属于学院「" + college + "」");
        }
        if (!dictionaryService.classBelongsTo(college, major, className)) {
            throw new BusinessException("班级「" + className + "」不属于专业「" + major + "」");
        }
    }

    @Override
    public IPage<UserVO> pageUsers(UserQuery query, Long pageNum, Long pageSize) {
        // 先把可空字段归一，避免 null.trim() —— MyBatis-Plus 的 xxx(condition,col,val)
        // 即使 condition=false 也会求值 val 参数
        String college = trimToNull(query.getCollege());
        String major = trimToNull(query.getMajor());
        String className = trimToNull(query.getClassName());
        String keyword = trimToNull(query.getKeyword());

        LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<User>()
                .eq(query.getStatus() != null, User::getStatus, query.getStatus())
                .like(college != null, User::getCollege, college)
                .like(major != null, User::getMajor, major)
                .like(className != null, User::getClassName, className)
                .and(keyword != null,
                        w -> w.like(User::getUsername, keyword)
                                .or().like(User::getNickname, keyword))
                .orderByDesc(User::getUserId);

        // 按角色过滤：联表查出该角色下的用户ID，再作为条件
        if (query.getRoleCode() != null && !query.getRoleCode().isBlank()) {
            List<Long> userIds = userMapper.listUserIdsByRoleCode(query.getRoleCode().trim());
            if (userIds.isEmpty()) {
                long safePageNum = pageNum == null || pageNum < 1 ? 1 : pageNum;                long safePageSize = pageSize == null || pageSize < 1 ? 10 : Math.min(pageSize, 200);                return new Page<>(safePageNum, safePageSize);
            }
            wrapper.in(User::getUserId, userIds);
        }

        long safePageNum = pageNum == null || pageNum < 1 ? 1 : pageNum;        long safePageSize = pageSize == null || pageSize < 1 ? 10 : Math.min(pageSize, 200);        IPage<User> page = page(new Page<>(safePageNum, safePageSize), wrapper);
        return fillUserVO(page);
    }

    @Override
    public UserVO getUserDetail(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            return null;
        }
        List<UserRoleRow> rows = userMapper.listRoleRowsByUserIds(List.of(userId));
        List<String> roleCodes = new ArrayList<>();
        List<String> roleNames = new ArrayList<>();
        for (UserRoleRow row : rows) {
            roleCodes.add(row.getRoleCode());
            roleNames.add(row.getRoleName());
        }
        UserVO vo = new UserVO();
        vo.setUserId(user.getUserId());
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        vo.setCollege(user.getCollege());
        vo.setMajor(user.getMajor());
        vo.setClassName(user.getClassName());
        vo.setAvatar(user.getAvatar());
        vo.setStatus(user.getStatus());
        vo.setLastLoginAt(user.getLastLoginAt());
        vo.setCreatedAt(user.getCreatedAt());
        vo.setRoleCodes(roleCodes);
        vo.setRoleNames(roleNames);
        return vo;
    }

    @Override
    public List<RoleVO> listAllRoles() {
        return roleMapper.selectList(new LambdaQueryWrapper<Role>()
                        .eq(Role::getStatus, 1)
                        .orderByAsc(Role::getSort))
                .stream()
                .map(this::toRoleVO)
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserVO createUser(UserSaveRequest request) {
        checkUsernameUnique(request.getUsername(), null);
        Map<String, Role> roleMap = resolveRoles(request.getRoleCodes());
        String college = trimToNull(request.getCollege());
        String major = trimToNull(request.getMajor());
        String className = trimToNull(request.getClassName());
        checkClassification(college, major, className);

        User user = new User();
        user.setUsername(request.getUsername().trim());
        user.setNickname(request.getNickname().trim());
        user.setCollege(college);
        user.setMajor(major);
        user.setClassName(className);
        user.setAvatar(request.getAvatar());
        user.setStatus(request.getStatus() == null ? 1 : request.getStatus());
        String rawPassword = (request.getPassword() == null || request.getPassword().isBlank())
                ? DEFAULT_PASSWORD : request.getPassword();
        user.setPassword(passwordEncoder.encode(rawPassword));
        save(user);

        saveUserRoles(user.getUserId(), roleMap, request.getRoleCodes());
        return toUserVO(user, request.getRoleCodes(), roleMap);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserVO updateUser(UserSaveRequest request) {
        if (request.getUserId() == null) {
            throw new BusinessException("用户ID不能为空");
        }
        User existing = userMapper.selectById(request.getUserId());
        if (existing == null) {
            throw new BusinessException(404, "用户不存在");
        }
        if (request.getUsername() == null || request.getUsername().isBlank()) {
            throw new BusinessException("用户名不能为空");
        }
        if (request.getNickname() == null || request.getNickname().isBlank()) {
            throw new BusinessException("昵称不能为空");
        }
        String username = request.getUsername().trim();
        // 用去空格后的最终值判重，避免带空格的入参绕过唯一性校验
        if (!existing.getUsername().equals(username)) {
            checkUsernameUnique(username, request.getUserId());
        }
        Map<String, Role> roleMap = resolveRoles(request.getRoleCodes());
        String college = trimToNull(request.getCollege());
        String major = trimToNull(request.getMajor());
        String className = trimToNull(request.getClassName());
        checkClassification(college, major, className);

        User update = new User();
        update.setUserId(request.getUserId());
        update.setUsername(username);
        update.setNickname(request.getNickname().trim());
        update.setCollege(college);
        update.setMajor(major);
        update.setClassName(className);
        update.setAvatar(request.getAvatar());
        update.setStatus(request.getStatus() == null ? 1 : request.getStatus());
        // 修改时不传密码则保持原密码不变
        if (request.getPassword() != null && !request.getPassword().isBlank()) {
            update.setPassword(passwordEncoder.encode(request.getPassword()));
        }
        if (!updateById(update)) {
            throw new BusinessException("用户已被删除，请刷新后重试");
        }

        saveUserRoles(request.getUserId(), roleMap, request.getRoleCodes());
        return toUserVO(update, request.getRoleCodes(), roleMap);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteUser(Long userId) {
        User existing = userMapper.selectById(userId);
        if (existing == null) {
            throw new BusinessException(404, "用户不存在");
        }
        checkNotSelf(userId, existing.getUsername());
        // 逻辑删除用户，同时释放角色关联
        if (!removeById(userId)) {
            throw new BusinessException("用户已被删除，请刷新后重试");
        }
        clearUserRoles(userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int batchDeleteUsers(List<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            throw new BusinessException("请先选择要删除的用户");
        }
        List<User> users = userMapper.selectBatchIds(userIds);
        if (users.isEmpty()) {
            throw new BusinessException(404, "所选用户不存在");
        }
        // 不允许把自己删掉，避免管理员把自己踢出系统
        for (User user : users) {
            checkNotSelf(user.getUserId(), user.getUsername());
        }
        int deleted = 0;
        for (User user : users) {
            if (!removeById(user.getUserId())) {
                throw new BusinessException("用户 " + user.getUsername() + " 已被删除，请刷新后重试");
            }
            clearUserRoles(user.getUserId());
            deleted++;
        }
        return deleted;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetPassword(Long userId) {
        User existing = userMapper.selectById(userId);
        if (existing == null) {
            throw new BusinessException(404, "用户不存在");
        }
        User update = new User();
        update.setUserId(userId);
        update.setPassword(passwordEncoder.encode(DEFAULT_PASSWORD));
        if (!updateById(update)) {
            throw new BusinessException("用户已被删除，请刷新后重试");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserImportResult importFromExcel(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("请选择要导入的 Excel 文件");
        }
        String filename = file.getOriginalFilename();
        if (filename == null || !(filename.toLowerCase().endsWith(".xlsx")
                || filename.toLowerCase().endsWith(".xls"))) {
            throw new BusinessException("仅支持 .xlsx / .xls 格式的 Excel 文件");
        }
        List<UserImportRow> rows;
        try (InputStream in = file.getInputStream()) {
            rows = EasyExcel.read(in).head(UserImportRow.class).sheet().doReadSync();
        } catch (IOException e) {
            log.error("读取 Excel 失败", e);
            throw new BusinessException("Excel 文件读取失败，请确认文件未损坏");
        }
        if (rows == null || rows.isEmpty()) {
            throw new BusinessException("Excel 中没有可导入的数据");
        }
        return doImport(rows);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserImportResult parseImportRows(List<UserImportRow> rows) {
        return doImport(rows);
    }

    /**
     * 执行导入：逐行校验，合格的入库，不合格的收集原因。
     *
     * <p>整批不抛异常，单行失败不影响其他行，最后把失败明细返回给前端。</p>
     */
    private UserImportResult doImport(List<UserImportRow> rows) {
        UserImportResult result = new UserImportResult();

        // 角色字典：roleCode → Role
        Map<String, Role> roleMap = new HashMap<>();
        for (Role role : roleMapper.selectList(new LambdaQueryWrapper<Role>()
                .eq(Role::getStatus, 1))) {
            roleMap.put(role.getRoleCode(), role);
        }

        // 本批内已存在的用户名（库里已有的 + 本批前面已插入的）
        Set<String> seenUsernames = new HashSet<>();
        Set<String> queried = new LinkedHashSet<>();
        for (UserImportRow row : rows) {
            if (row != null && row.getUsername() != null && !row.getUsername().isBlank()) {
                queried.add(row.getUsername().trim());
            }
        }
        if (!queried.isEmpty()) {
            for (UserVO existing : userMapper.listExistingByUsernames(new ArrayList<>(queried))) {
                seenUsernames.add(existing.getUsername());
            }
        }

        int rowNo = 1;
        for (UserImportRow row : rows) {
            rowNo++;
            try {
                if (row == null) {
                    continue;
                }
                String username = row.getUsername() == null ? "" : row.getUsername().trim();
                String nickname = row.getNickname() == null ? "" : row.getNickname().trim();
                String college = trimToNull(row.getCollege());
                String major = trimToNull(row.getMajor());
                String className = trimToNull(row.getClassName());
                String roleCode = row.getRoleCode() == null ? "" : row.getRoleCode().trim();
                String statusText = row.getStatus() == null ? "" : row.getStatus().trim();

                if (username.isEmpty()) {
                    result.getFailMessages().add("第 " + rowNo + " 行：用户名不能为空");
                    continue;
                }
                if (nickname.isEmpty()) {
                    result.getFailMessages().add("第 " + rowNo + " 行（" + username + "）：昵称不能为空");
                    continue;
                }
                if (roleCode.isEmpty()) {
                    result.getFailMessages().add("第 " + rowNo + " 行（" + username + "）：角色编码不能为空");
                    continue;
                }
                if (!roleMap.containsKey(roleCode)) {
                    result.getFailMessages().add("第 " + rowNo + " 行（" + username
                            + "）：角色编码「" + roleCode + "」不存在");
                    continue;
                }
                if (seenUsernames.contains(username)) {
                    result.getFailMessages().add("第 " + rowNo + " 行（" + username + "）：用户名已存在");
                    continue;
                }
                if (college == null || major == null || className == null) {
                    result.getFailMessages().add("第 " + rowNo + " 行（" + username
                            + "）：学院、专业、班级均不能为空");
                    continue;
                }
                if (!dictionaryService.collegeExists(college)) {
                    result.getFailMessages().add("第 " + rowNo + " 行（" + username
                            + "）：学院「" + college + "」不存在");
                    continue;
                }
                if (!dictionaryService.majorBelongsTo(college, major)) {
                    result.getFailMessages().add("第 " + rowNo + " 行（" + username
                            + "）：专业「" + major + "」不属于学院「" + college + "」");
                    continue;
                }
                if (!dictionaryService.classBelongsTo(college, major, className)) {
                    result.getFailMessages().add("第 " + rowNo + " 行（" + username
                            + "）：班级「" + className + "」不属于专业「" + major + "」");
                    continue;
                }

                int status = parseStatus(statusText);
                if (status < 0) {
                    result.getFailMessages().add("第 " + rowNo + " 行（" + username
                            + "）：状态只能是「启用」或「禁用」");
                    continue;
                }

                User user = new User();
                user.setUsername(username);
                user.setNickname(nickname);
                user.setCollege(college);
                user.setMajor(major);
                user.setClassName(className);
                user.setStatus(status);
                user.setPassword(passwordEncoder.encode(DEFAULT_PASSWORD));
                save(user);

                Role role = roleMap.get(roleCode);
                UserRole ur = new UserRole();
                ur.setUserId(user.getUserId());
                ur.setRoleId(role.getRoleId());
                userRoleMapper.insert(ur);

                seenUsernames.add(username);
                result.setSuccessCount(result.getSuccessCount() + 1);
            } catch (Exception e) {
                log.warn("第 {} 行导入失败: {}", rowNo, e.getMessage());
                result.getFailMessages().add("第 " + rowNo + " 行：导入失败，" + e.getMessage());
            }
        }
        // 失败条数 = 失败明细条数，避免两个数字对不上
        result.setFailCount(result.getFailMessages().size());
        return result;
    }

    /**
     * 解析状态文本：启用 / 禁用 / 1 / 0 / 空（默认启用）。
     *
     * @return 1=启用 0=禁用，-1=非法
     */
    private int parseStatus(String text) {
        if (text == null || text.isEmpty()) {
            return 1;
        }
        return switch (text) {
            case "启用", "正常", "1" -> 1;
            case "禁用", "停用", "0" -> 0;
            default -> -1;
        };
    }

    /** 去空格，空串归一为 null，便于学院 / 专业 / 班级等选填字段直接入库。 */
    private String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    /**
     * 校验用户名唯一。
     */
    private void checkUsernameUnique(String username, Long excludeUserId) {
        if (username == null || username.isBlank()) {
            throw new BusinessException("用户名不能为空");
        }
        LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<User>()
                .eq(User::getUsername, username.trim());
        if (excludeUserId != null) {
            wrapper.ne(User::getUserId, excludeUserId);
        }
        if (userMapper.selectCount(wrapper) > 0) {
            throw new BusinessException("用户名已存在: " + username.trim());
        }
    }

    /**
     * 解析角色编码列表，返回 roleCode → Role 的映射。
     */
    private Map<String, Role> resolveRoles(List<String> roleCodes) {
        if (roleCodes == null || roleCodes.isEmpty()) {
            throw new BusinessException("至少需要分配一个角色");
        }
        List<String> codes = roleCodes.stream()
                .filter(code -> code != null && !code.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
        if (codes.isEmpty()) {
            throw new BusinessException("至少需要分配一个角色");
        }
        // 一个用户只能有一个身份，防止绕过前端一次传入多个角色
        if (codes.size() > 1) {
            throw new BusinessException("一个用户只能选择一个角色");
        }
        List<Role> roles = roleMapper.selectList(new LambdaQueryWrapper<Role>()
                .in(Role::getRoleCode, codes));
        Map<String, Role> map = new HashMap<>();
        for (Role role : roles) {
            map.put(role.getRoleCode(), role);
        }
        for (String code : codes) {
            if (!map.containsKey(code)) {
                throw new BusinessException("角色不存在: " + code);
            }
            if (map.get(code).getStatus() != null && map.get(code).getStatus() == 0) {
                throw new BusinessException("角色已停用: " + code);
            }
        }
        return map;
    }

    /**
     * 重建用户的角色关联：先清空再写入，保证与传入的角色列表完全一致。
     */
    private void saveUserRoles(Long userId, Map<String, Role> roleMap, List<String> roleCodes) {
        clearUserRoles(userId);
        for (String code : roleCodes) {
            Role role = roleMap.get(code);
            if (role == null) {
                continue;
            }
            UserRole ur = new UserRole();
            ur.setUserId(userId);
            ur.setRoleId(role.getRoleId());
            userRoleMapper.insert(ur);
        }
    }

    /**
     * 清理用户的角色关联（逻辑删除）。
     */
    private void clearUserRoles(Long userId) {
        userRoleMapper.delete(new LambdaQueryWrapper<UserRole>()
                .eq(UserRole::getUserId, userId));
    }

    /**
     * 不允许操作当前登录账号自己。
     */
    private void checkNotSelf(Long userId, String username) {
        LoginUser login = LoginUser.current();
        if (login != null && userId != null && userId.equals(login.getUserId())) {
            throw new BusinessException("不能对当前登录账号执行此操作");
        }
    }

    /**
     * 用户分页结果填充角色信息（批量查，避免 N+1）。
     */
    private IPage<UserVO> fillUserVO(IPage<User> page) {
        Page<UserVO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        if (page.getRecords().isEmpty()) {
            result.setRecords(List.of());
            return result;
        }
        List<Long> userIds = page.getRecords().stream().map(User::getUserId).toList();
        Map<Long, List<String>> codeMap = new HashMap<>();
        Map<Long, List<String>> nameMap = new HashMap<>();
        for (UserRoleRow row : userMapper.listRoleRowsByUserIds(userIds)) {
            Long userId = row.getUserId();
            codeMap.computeIfAbsent(userId, k -> new ArrayList<>()).add(row.getRoleCode());
            nameMap.computeIfAbsent(userId, k -> new ArrayList<>()).add(row.getRoleName());
        }

        List<UserVO> records = page.getRecords().stream()
                .map(user -> {
                    UserVO vo = new UserVO();
                    vo.setUserId(user.getUserId());
                    vo.setUsername(user.getUsername());
                    vo.setNickname(user.getNickname());
                    vo.setCollege(user.getCollege());
                    vo.setMajor(user.getMajor());
                    vo.setClassName(user.getClassName());
                    vo.setAvatar(user.getAvatar());
                    vo.setStatus(user.getStatus());
                    vo.setLastLoginAt(user.getLastLoginAt());
                    vo.setCreatedAt(user.getCreatedAt());
                    vo.setRoleCodes(codeMap.getOrDefault(user.getUserId(), List.of()));
                    vo.setRoleNames(nameMap.getOrDefault(user.getUserId(), List.of()));
                    return vo;
                })
                .toList();
        result.setRecords(records);
        return result;
    }

    private UserVO toUserVO(User user, List<String> roleCodes, Map<String, Role> roleMap) {
        UserVO vo = new UserVO();
        vo.setUserId(user.getUserId());
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        vo.setCollege(user.getCollege());
        vo.setMajor(user.getMajor());
        vo.setClassName(user.getClassName());
        vo.setAvatar(user.getAvatar());
        vo.setStatus(user.getStatus());
        vo.setLastLoginAt(user.getLastLoginAt());
        vo.setCreatedAt(user.getCreatedAt());
        vo.setRoleCodes(roleCodes);
        vo.setRoleNames(roleCodes.stream()
                .map(code -> roleMap.containsKey(code) ? roleMap.get(code).getRoleName() : code)
                .toList());
        return vo;
    }

    private RoleVO toRoleVO(Role role) {
        RoleVO vo = new RoleVO();
        vo.setRoleId(role.getRoleId());
        vo.setRoleCode(role.getRoleCode());
        vo.setRoleName(role.getRoleName());
        vo.setDescription(role.getDescription());
        vo.setStatus(role.getStatus());
        return vo;
    }
}
