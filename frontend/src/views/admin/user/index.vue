<script setup lang="ts">
import { computed, onMounted, reactive, ref } from "vue";
import { ElMessage, ElMessageBox } from "element-plus";
import type { UploadFile } from "element-plus";
import { reservationTabs } from "@/api/reservation";
import { useRecords } from "@/views/booking/reservation/useRecords";
import {
  batchDeleteUsers,
  createUser,
  deleteUser,
  getDictionaryTree,
  getRoleList,
  getUserPage,
  importUsersFromExcel,
  resetUserPassword,
  updateUser,
  type DictionaryVO,
  type RoleVO,
  type UserVO
} from "@/api/user-admin";

defineOptions({ name: "AdminUser" });

const loading = ref(false);
const total = ref(0);
const rows = ref<UserVO[]>([]);
const roles = ref<RoleVO[]>([]);
const dialogVisible = ref(false);
const isEdit = ref(false);
const formRef = ref();
/** 表格多选，用于批量删除 */
const selectedIds = ref<number[]>([]);
const importDialogVisible = ref(false);
const importing = ref(false);
const historyVisible = ref(false);
const {
  activeTab: historyTab, query: historyQuery, loading: historyLoading,
  rows: historyRows, total: historyTotal, search: searchHistory, changePage: changeHistoryPage
} = useRecords(() => "all");
const historyUser = ref("");
/** 导入结果明细 */
const importResult = ref<{
  successCount: number;
  failCount: number;
  failMessages: string[];
} | null>(null);

/** 学院 -> 专业 -> 班级 字典树 */
const dictTree = ref<DictionaryVO[]>([]);
const collegeOptions = computed(() => dictTree.value.map(c => c.name));
/** 按所选学院取专业选项 */
function majorOptions(college: string): string[] {
  return (
    dictTree.value.find(c => c.name === college)?.children.map(m => m.name) ??
    []
  );
}
/** 按所选学院 + 专业取班级选项 */
function classOptions(college: string, major: string): string[] {
  return (
    dictTree.value
      .find(c => c.name === college)
      ?.children.find(m => m.name === major)
      ?.children.map(cl => cl.name) ?? []
  );
}

const query = reactive({
  pageNum: 1,
  pageSize: 10,
  keyword: "",
  college: undefined as string | undefined,
  major: undefined as string | undefined,
  className: undefined as string | undefined,
  status: undefined as number | undefined,
  roleCode: undefined as string | undefined
});

const form = reactive({
  userId: undefined as number | undefined,
  username: "",
  nickname: "",
  college: undefined as string | undefined,
  major: undefined as string | undefined,
  className: undefined as string | undefined,
  avatar: "",
  status: 1,
  password: "",
  roleCode: undefined as string | undefined
});

const rules = {
  username: [{ required: true, message: "请输入用户名", trigger: "blur" }],
  nickname: [{ required: true, message: "请输入昵称", trigger: "blur" }],
  college: [{ required: true, message: "请选择学院", trigger: "change" }],
  major: [{ required: true, message: "请选择专业", trigger: "change" }],
  className: [{ required: true, message: "请选择班级", trigger: "change" }],
  roleCode: [{ required: true, message: "请选择一个角色", trigger: "change" }]
};

const statusOptions = [
  { label: "启用", value: 1 },
  { label: "禁用", value: 0 }
];

/** 加载用户列表 */
async function getList() {
  loading.value = true;
  try {
    const res = await getUserPage(query);
    if (res.code === 200) {
      rows.value = res.data.records;
      total.value = res.data.total;
    } else {
      ElMessage.error(res.message);
    }
  } catch {
    ElMessage.error("加载失败，请确认后端服务已启动");
  } finally {
    loading.value = false;
  }
}

function onViewReservationHistory(userId: number, nickname: string, username: string) {
  historyUser.value = `${nickname} (${username})`;
  historyVisible.value = true;
  historyQuery.userId = userId;
  historyTab.value = "ALL";
  searchHistory();
}

/** 加载角色下拉与字典树 */
async function getOptions() {
  const [roleRes, dictRes] = await Promise.all([
    getRoleList(),
    getDictionaryTree()
  ]);
  if (roleRes.code === 200) roles.value = roleRes.data;
  if (dictRes.code === 200) dictTree.value = dictRes.data;
}

function onSearch() {
  query.pageNum = 1;
  getList();
}

function onReset() {
  query.keyword = "";
  query.college = undefined;
  query.major = undefined;
  query.className = undefined;
  query.status = undefined;
  query.roleCode = undefined;
  query.pageNum = 1;
  getList();
}

// 查询区级联：上级变化时清空下级
function onQueryCollegeChange() {
  query.major = undefined;
  query.className = undefined;
}
function onQueryMajorChange() {
  query.className = undefined;
}

function handleSizeChange(size: number) {
  query.pageSize = size;
  getList();
}

function handleCurrentChange(page: number) {
  query.pageNum = page;
  getList();
}

/** 多选变化 */
function onSelectionChange(selection: UserVO[]) {
  selectedIds.value = selection.map(item => item.userId);
}

function onAdd() {
  isEdit.value = false;
  Object.assign(form, {
    userId: undefined,
    username: "",
    nickname: "",
    college: undefined,
    major: undefined,
    className: undefined,
    avatar: "",
    status: 1,
    password: "",
    roleCode: undefined
  });
  dialogVisible.value = true;
}

function onEdit(row: any) {
  const r = row as UserVO;
  isEdit.value = true;
  Object.assign(form, {
    userId: r.userId,
    username: r.username,
    nickname: r.nickname,
    college: r.college || undefined,
    major: r.major || undefined,
    className: r.className || undefined,
    avatar: r.avatar ?? "",
    status: r.status,
    password: "",
    roleCode: r.roleCodes[0]
  });
  dialogVisible.value = true;
}

// 表单级联：上级变化时清空下级
function onFormCollegeChange() {
  form.major = undefined;
  form.className = undefined;
}
function onFormMajorChange() {
  form.className = undefined;
}

async function onSubmit() {
  await formRef.value?.validate();
  const payload = {
    username: form.username,
    nickname: form.nickname,
    college: form.college,
    major: form.major,
    className: form.className,
    avatar: form.avatar,
    status: form.status,
    password: form.password || undefined,
    roleCodes: form.roleCode ? [form.roleCode] : []
  };
  const res = isEdit.value
    ? await updateUser(form.userId!, payload)
    : await createUser(payload);
  if (res.code === 200) {
    ElMessage.success(isEdit.value ? "修改成功" : "新增成功");
    dialogVisible.value = false;
    getList();
  } else {
    ElMessage.error(res.message);
  }
}

/** 删除单个用户 */
async function onDelete(row: any) {
  const r = row as UserVO;
  await ElMessageBox.confirm(
    `确定删除用户「${r.username}」吗？删除后该账号将无法登录。`,
    "删除用户",
    { type: "warning" }
  ).catch(() => Promise.reject());
  const res = await deleteUser(r.userId);
  if (res.code === 200) {
    ElMessage.success("删除成功");
    getList();
  } else {
    ElMessage.error(res.message);
  }
}

/** 批量删除 */
async function onBatchDelete() {
  if (!selectedIds.value.length) {
    ElMessage.warning("请先勾选要删除的用户");
    return;
  }
  await ElMessageBox.confirm(
    `确定批量删除选中的 ${selectedIds.value.length} 个用户吗？`,
    "批量删除",
    { type: "warning" }
  ).catch(() => Promise.reject());
  const res = await batchDeleteUsers(selectedIds.value);
  if (res.code === 200) {
    ElMessage.success(res.message || "批量删除成功");
    selectedIds.value = [];
    getList();
  } else {
    ElMessage.error(res.message);
  }
}

/** 重置密码 */
async function onResetPwd(row: any) {
  const r = row as UserVO;
  await ElMessageBox.confirm(
    `确定将用户「${r.username}」的密码重置为初始密码 a12345678 吗？`,
    "重置密码",
    { type: "warning" }
  ).catch(() => Promise.reject());
  const res = await resetUserPassword(r.userId);
  res.code === 200
    ? ElMessage.success("密码已重置为 a12345678")
    : ElMessage.error(res.message);
}

/** 打开导入弹窗 */
function onImport() {
  importResult.value = null;
  importDialogVisible.value = true;
}

/** 选择文件后立即上传 */
async function onFileChange(uploadFile: UploadFile) {
  const raw = uploadFile.raw;
  if (!raw) {
    ElMessage.warning("未读取到文件内容，请重新选择");
    return;
  }
  importing.value = true;
  importResult.value = null;
  try {
    const res = await importUsersFromExcel(raw);
    if (res.code === 200) {
      importResult.value = res.data;
      ElMessage.success(res.message || "导入完成");
      getList();
    } else {
      ElMessage.error(res.message);
    }
  } catch {
    ElMessage.error("导入失败，请确认文件格式与后端服务状态");
  } finally {
    importing.value = false;
  }
}

onMounted(async () => {
  await getOptions();
  await getList();
});
</script>

<template>
  <el-card shadow="never">
    <div class="mb-4">
      <el-form :inline="true" :model="query">
        <el-form-item label="关键字">
          <el-input
            v-model="query.keyword"
            placeholder="用户名 / 昵称"
            clearable
            class="w-48!"
            @keyup.enter="onSearch"
          />
        </el-form-item>
        <el-form-item label="学院">
          <el-select
            v-model="query.college"
            placeholder="全部学院"
            clearable
            class="w-36!"
            @change="onQueryCollegeChange"
          >
            <el-option
              v-for="name in collegeOptions"
              :key="name"
              :label="name"
              :value="name"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="专业">
          <el-select
            v-model="query.major"
            placeholder="全部专业"
            clearable
            class="w-40!"
            :disabled="!query.college"
            @change="onQueryMajorChange"
          >
            <el-option
              v-for="name in majorOptions(query.college ?? '')"
              :key="name"
              :label="name"
              :value="name"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="班级">
          <el-select
            v-model="query.className"
            placeholder="全部班级"
            clearable
            class="w-32!"
            :disabled="!query.major"
          >
            <el-option
              v-for="name in classOptions(
                query.college ?? '',
                query.major ?? ''
              )"
              :key="name"
              :label="name"
              :value="name"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="角色">
          <el-select
            v-model="query.roleCode"
            placeholder="全部角色"
            clearable
            class="w-36!"
            @change="onSearch"
          >
            <el-option
              v-for="item in roles"
              :key="item.roleCode"
              :label="item.roleName"
              :value="item.roleCode"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select
            v-model="query.status"
            placeholder="全部状态"
            clearable
            class="w-32!"
            @change="onSearch"
          >
            <el-option
              v-for="item in statusOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="onSearch">查询</el-button>
          <el-button @click="onReset">重置</el-button>
        </el-form-item>
      </el-form>
    </div>

    <div class="mb-4 flex flex-wrap gap-2">
      <el-button v-perms="'user:add'" type="primary" @click="onAdd"
        >新增用户</el-button
      >
      <el-button v-perms="'user:import'" type="success" @click="onImport"
        >Excel 导入</el-button
      >
      <el-button
        v-perms="'user:batchDelete'"
        type="danger"
        :disabled="!selectedIds.length"
        @click="onBatchDelete"
      >
        批量删除{{ selectedIds.length ? ` (${selectedIds.length})` : "" }}
      </el-button>
    </div>

    <el-table
      v-loading="loading"
      :data="rows"
      border
      row-key="userId"
      @selection-change="onSelectionChange"
    >
      <el-table-column type="selection" width="50" />
      <el-table-column prop="userId" label="ID" width="70" />
      <el-table-column prop="username" label="用户名" width="140" />
      <el-table-column prop="nickname" label="昵称" width="120" />
      <el-table-column
        prop="college"
        label="学院"
        min-width="120"
        show-overflow-tooltip
      />
      <el-table-column
        prop="major"
        label="专业"
        min-width="130"
        show-overflow-tooltip
      />
      <el-table-column
        prop="className"
        label="班级"
        min-width="110"
        show-overflow-tooltip
      />
      <el-table-column label="角色" min-width="160">
        <template #default="{ row }">
          <el-tag
            v-for="(name, index) in row.roleNames"
            :key="index"
            class="mr-1"
            type="primary"
            size="small"
          >
            {{ name }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="85">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'info'">
            {{ row.status === 1 ? "启用" : "禁用" }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="320" fixed="right">
        <template #default="{ row }">
          <el-button
            v-perms="'reservation:listAll'"
            link
            type="success"
            @click="onViewReservationHistory(row.userId, row.nickname, row.username)"
          >预约记录</el-button>
          <el-button
            v-perms="'user:edit'"
            link
            type="primary"
            @click="onEdit(row)"
            >编辑</el-button
          >
          <el-button
            v-perms="'user:resetPwd'"
            link
            type="warning"
            @click="onResetPwd(row)"
          >
            重置密码
          </el-button>
          <el-button
            v-perms="'user:delete'"
            link
            type="danger"
            @click="onDelete(row)"
            >删除</el-button
          >
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="historyVisible" :title="`${historyUser}：预约记录`" width="900px">
      <el-tabs v-model="historyTab" @tab-change="searchHistory">
      <el-tab-pane
        v-for="tab in reservationTabs"
        :key="tab.name"
        :name="tab.name"
        :label="tab.label"
      />
      </el-tabs>
      <el-table v-loading="historyLoading" :data="historyRows" border>
        <el-table-column prop="reserveDate" label="预约日期" width="120" />
        <el-table-column prop="periodName" label="预约范围" width="90" />
        <el-table-column prop="seatCode" label="座位" width="130" />
        <el-table-column label="位置" min-width="180"><template #default="{ row }">{{ row.buildingName }} / {{ row.floorName }} / {{ row.areaName }}</template></el-table-column>
        <el-table-column label="状态" width="110"><template #default="{ row }"><el-tag :type="row.status === 4 ? 'danger' : row.checkedInAt ? 'success' : row.status === 2 ? 'info' : 'primary'">{{ row.statusName }}</el-tag></template></el-table-column>
        <el-table-column prop="createdAt" label="预约时间" width="180" />
      </el-table>
      <el-pagination
        class="mt-4 justify-end"
        layout="total, prev, pager, next"
        :current-page="historyQuery.pageNum"
        :page-size="historyQuery.pageSize"
        :total="historyTotal"
        @current-change="changeHistoryPage"
      />
    </el-dialog>

    <div class="mt-4 flex justify-end">
      <el-pagination
        background
        layout="total, sizes, prev, pager, next, jumper"
        :current-page="query.pageNum"
        :page-size="query.pageSize"
        :page-sizes="[10, 20, 50, 100]"
        :total="total"
        @size-change="handleSizeChange"
        @current-change="handleCurrentChange"
      />
    </div>

    <!-- 新增 / 编辑弹窗 -->
    <el-dialog
      v-model="dialogVisible"
      :title="isEdit ? '编辑用户' : '新增用户'"
      width="520px"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="用户名" prop="username">
          <el-input v-model="form.username" placeholder="登录账号" />
        </el-form-item>
        <el-form-item label="昵称" prop="nickname">
          <el-input v-model="form.nickname" placeholder="显示名称" />
        </el-form-item>
        <el-form-item label="学院" prop="college">
          <el-select
            v-model="form.college"
            placeholder="请选择学院"
            class="w-full"
            @change="onFormCollegeChange"
          >
            <el-option
              v-for="name in collegeOptions"
              :key="name"
              :label="name"
              :value="name"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="专业" prop="major">
          <el-select
            v-model="form.major"
            placeholder="请先选择学院"
            class="w-full"
            :disabled="!form.college"
            @change="onFormMajorChange"
          >
            <el-option
              v-for="name in majorOptions(form.college ?? '')"
              :key="name"
              :label="name"
              :value="name"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="班级" prop="className">
          <el-select
            v-model="form.className"
            placeholder="请先选择专业"
            class="w-full"
            :disabled="!form.major"
          >
            <el-option
              v-for="name in classOptions(form.college ?? '', form.major ?? '')"
              :key="name"
              :label="name"
              :value="name"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="角色" prop="roleCode">
          <el-select
            v-model="form.roleCode"
            placeholder="请选择角色"
            class="w-full"
          >
            <el-option
              v-for="item in roles"
              :key="item.roleCode"
              :label="`${item.roleName} (${item.roleCode})`"
              :value="item.roleCode"
            />
          </el-select>
          <div class="mt-1 text-xs text-gray-500">
            一个用户只能选择一个角色；图书管理员本身已包含教师、学生的预约权限。
          </div>
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="form.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">禁用</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item :label="isEdit ? '重置密码' : '初始密码'">
          <el-input
            v-model="form.password"
            type="password"
            show-password
            :placeholder="isEdit ? '留空表示不修改' : '留空则使用 a12345678'"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="onSubmit">确定</el-button>
      </template>
    </el-dialog>

    <!-- Excel 导入弹窗 -->
    <el-dialog
      v-model="importDialogVisible"
      title="Excel 批量导入用户"
      width="560px"
    >
      <el-alert
        class="mb-3"
        type="info"
        show-icon
        :closable="false"
        title="导入模板说明"
        description="Excel 表头需为：用户名、昵称、学院、专业、班级、角色编码、状态。学院 / 专业 / 班级必填，且必须是系统中已有且层级匹配的学院、专业、班级（如 计算机学院 → 软件工程 → 软工2201）；角色编码必填，填 teacher（教师）、student（学生）、librarian（图书管理员）或 super_admin（超级管理员）；状态填「启用」或「禁用」，留空默认为启用。密码统一为初始密码 a12345678。"
      />

      <el-upload
        drag
        :auto-upload="false"
        :limit="1"
        accept=".xlsx,.xls"
        :on-change="onFileChange"
        :show-file-list="false"
      >
        <el-icon class="el-icon--upload"><upload-filled /></el-icon>
        <div class="el-upload__text">点击或拖拽 Excel 文件到此处</div>
        <template #tip>
          <div class="el-upload__tip">仅支持 .xlsx / .xls 格式</div>
        </template>
      </el-upload>

      <div v-if="importing" class="mt-4 text-center text-sm text-gray-500">
        正在导入，请稍候…
      </div>

      <div v-if="importResult" class="mt-4">
        <el-alert
          :type="importResult.failCount ? 'warning' : 'success'"
          show-icon
          :closable="false"
          :title="`导入完成：成功 ${importResult.successCount} 条，失败 ${importResult.failCount} 条`"
        />
        <div
          v-if="importResult.failMessages.length"
          class="mt-2 max-h-40 overflow-auto text-sm text-red-500"
        >
          <div v-for="(msg, index) in importResult.failMessages" :key="index">
            {{ msg }}
          </div>
        </div>
      </div>

      <template #footer>
        <el-button @click="importDialogVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </el-card>
</template>
