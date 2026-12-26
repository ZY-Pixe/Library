package com.lib;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.lib.common.BusinessException;
import com.lib.dto.UserImportRow;
import com.lib.dto.UserQuery;
import com.lib.dto.UserSaveRequest;
import com.lib.service.DictionaryService;
import com.lib.service.UserService;
import com.lib.vo.DictionaryVO;
import com.lib.vo.UserImportResult;
import com.lib.vo.UserVO;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 用户学院 / 专业 / 班级字段、字典级联与查询测试。
 *
 * <p>全部方法在事务中执行并回滚，不污染原始数据。</p>
 */
@SpringBootTest
@Transactional(rollbackFor = Exception.class)
class UserClassificationTest {

    @Autowired
    private UserService userService;
    @Autowired
    private DictionaryService dictionaryService;

    private UserSaveRequest request(String username, String college, String major, String className) {
        UserSaveRequest request = new UserSaveRequest();
        request.setUsername(username);
        request.setNickname("分类测试");
        request.setCollege(college);
        request.setMajor(major);
        request.setClassName(className);
        request.setStatus(1);
        request.setRoleCodes(List.of("student"));
        return request;
    }

    /** 字典级联树：学院 -> 专业 -> 班级，层级完整。 */
    @Test
    void dictionaryTreeIsHierarchical() {
        List<DictionaryVO> tree = dictionaryService.tree();
        Assertions.assertFalse(tree.isEmpty());
        DictionaryVO cs = tree.stream()
                .filter(v -> "计算机学院".equals(v.getName()))
                .findFirst().orElseThrow();
        Assertions.assertFalse(cs.getChildren().isEmpty());
        DictionaryVO se = cs.getChildren().stream()
                .filter(v -> "软件工程".equals(v.getName()))
                .findFirst().orElseThrow();
        Assertions.assertTrue(se.getChildren().stream()
                .anyMatch(v -> "软工2201".equals(v.getName())));

        Assertions.assertTrue(dictionaryService.listCollegeNames().contains("计算机学院"));
        Assertions.assertTrue(dictionaryService.listMajorNames("计算机学院").contains("软件工程"));
        Assertions.assertFalse(dictionaryService.listMajorNames("文学院").contains("软件工程"));
        Assertions.assertTrue(dictionaryService.listClassNames("计算机学院", "软件工程")
                .contains("软工2201"));
    }

    /** 新增时写入三字段，VO 正确回填。 */
    @Test
    void createUserPersistsClassification() {
        UserVO vo = userService.createUser(
                request("cls_create", "计算机学院", "软件工程", "软工2201"));
        Assertions.assertEquals("计算机学院", vo.getCollege());
        Assertions.assertEquals("软件工程", vo.getMajor());
        Assertions.assertEquals("软工2201", vo.getClassName());

        UserVO detail = userService.getUserDetail(vo.getUserId());
        Assertions.assertEquals("计算机学院", detail.getCollege());
        Assertions.assertEquals("软件工程", detail.getMajor());
        Assertions.assertEquals("软工2201", detail.getClassName());
    }

    /** 修改时能更新三字段（换成另一组合法归属）。 */
    @Test
    void updateUserUpdatesClassification() {
        UserVO created = userService.createUser(
                request("cls_update", "计算机学院", "软件工程", "软工2201"));
        UserSaveRequest update = request("cls_update", "文学院", "汉语言文学", "中文2201");
        update.setUserId(created.getUserId());
        userService.updateUser(update);

        UserVO detail = userService.getUserDetail(created.getUserId());
        Assertions.assertEquals("文学院", detail.getCollege());
        Assertions.assertEquals("汉语言文学", detail.getMajor());
        Assertions.assertEquals("中文2201", detail.getClassName());
    }

    /** 三字段必填：任一为空都被拒绝。 */
    @Test
    void classificationRequired() {
        Assertions.assertThrows(BusinessException.class,
                () -> userService.createUser(request("cls_null_college", null, "软件工程", "软工2201")));
        Assertions.assertThrows(BusinessException.class,
                () -> userService.createUser(request("cls_null_major", "计算机学院", null, "软工2201")));
        Assertions.assertThrows(BusinessException.class,
                () -> userService.createUser(request("cls_null_class", "计算机学院", "软件工程", null)));
    }

    /** 归属校验：专业须属于学院、班级须属于专业；跨组合法字典项混搭也被拒。 */
    @Test
    void classificationOwnershipEnforced() {
        Assertions.assertThrows(BusinessException.class,
                () -> userService.createUser(request("cls_wrong_major", "文学院", "软件工程", "软工2201")));
        Assertions.assertThrows(BusinessException.class,
                () -> userService.createUser(request("cls_wrong_class", "计算机学院", "软件工程", "中文2201")));
        Assertions.assertThrows(BusinessException.class,
                () -> userService.createUser(request("cls_no_college", "不存在的学院", "软件工程", "软工2201")));
    }

    /** 分页查询能按学院 / 专业 / 班级独立过滤，并叠加命中。 */
    @Test
    void pageUsersFiltersByClassification() {
        // 用文学院组合，避免与种子用户（均为计算机学院/软件工程/软工2201）冲突
        userService.createUser(request("cls_target", "文学院", "汉语言文学", "中文2201"));
        userService.createUser(request("cls_other", "理学院", "数学与应用数学", "数学2201"));

        Assertions.assertEquals(1L, countByCollege("文学院"));
        Assertions.assertEquals(1L, countByMajor("汉语言文学"));
        Assertions.assertEquals(1L, countByClassName("中文2201"));
        Assertions.assertEquals(1L, countByCollege("文学"));

        UserQuery query = new UserQuery();
        query.setCollege("文学院");
        query.setMajor("汉语言文学");
        query.setClassName("中文2201");
        IPage<UserVO> page = userService.pageUsers(query, 1L, 10L);
        Assertions.assertEquals(1L, page.getTotal());
        Assertions.assertEquals("cls_target", page.getRecords().get(0).getUsername());
    }

    private long countByCollege(String college) {
        UserQuery query = new UserQuery();
        query.setCollege(college);
        return userService.pageUsers(query, 1L, 10L).getTotal();
    }

    private long countByMajor(String major) {
        UserQuery query = new UserQuery();
        query.setMajor(major);
        return userService.pageUsers(query, 1L, 10L).getTotal();
    }

    private long countByClassName(String className) {
        UserQuery query = new UserQuery();
        query.setClassName(className);
        return userService.pageUsers(query, 1L, 10L).getTotal();
    }

    /** Excel 导入：合法行带三字段入库；缺字段或错归属进失败明细。 */
    @Test
    void importRowsCarryAndValidateClassification() {
        UserImportRow ok = row("cls_import", "计算机学院", "软件工程", "软工2201");
        UserImportRow noClass = row("cls_import_noclass", "计算机学院", "软件工程", null);
        UserImportRow wrongMajor = row("cls_import_wrong", "文学院", "软件工程", "软工2201");

        UserImportResult result = userService.parseImportRows(List.of(ok, noClass, wrongMajor));
        Assertions.assertEquals(1, result.getSuccessCount());
        Assertions.assertEquals(2, result.getFailCount());

        UserQuery query = new UserQuery();
        query.setKeyword("cls_import");
        IPage<UserVO> page = userService.pageUsers(query, 1L, 10L);
        Assertions.assertEquals(1L, page.getTotal());
        UserVO vo = page.getRecords().get(0);
        Assertions.assertEquals("计算机学院", vo.getCollege());
        Assertions.assertEquals("软件工程", vo.getMajor());
        Assertions.assertEquals("软工2201", vo.getClassName());
    }

    private UserImportRow row(String username, String college, String major, String className) {
        UserImportRow row = new UserImportRow();
        row.setUsername(username);
        row.setNickname("导入测试");
        row.setCollege(college);
        row.setMajor(major);
        row.setClassName(className);
        row.setRoleCode("student");
        row.setStatus("启用");
        return row;
    }
}
