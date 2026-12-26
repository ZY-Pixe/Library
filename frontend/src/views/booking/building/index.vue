<script setup lang="ts">
import { computed, onMounted, reactive, ref } from "vue";
import { ElMessage, ElMessageBox } from "element-plus";
import {
  createBuilding,
  deleteBuilding,
  getBuildingPage,
  updateBuilding
} from "@/api/booking";
import type { Building } from "@/api/types";

defineOptions({ name: "BookingBuilding" });

const loading = ref(false);
const total = ref(0);
const rows = ref<Building[]>([]);
const dialogVisible = ref(false);
const isEdit = ref(false);
const formRef = ref();

const query = reactive({
  pageNum: 1,
  pageSize: 10,
  keyword: "",
  status: undefined as number | undefined
});

const form = reactive<Partial<Building>>({
  buildingId: undefined,
  buildingCode: "",
  buildingName: "",
  address: "",
  openTime: "08:00:00",
  closeTime: "22:00:00",
  status: 1,
  sort: 0
});

const rules = {
  buildingCode: [
    { required: true, message: "请输入楼栋编码", trigger: "blur" }
  ],
  buildingName: [{ required: true, message: "请输入楼栋名称", trigger: "blur" }]
};

const statusOptions = [
  { label: "开放", value: 1 },
  { label: "停用", value: 0 }
];

/** 加载楼栋列表 */
async function getList() {
  loading.value = true;
  try {
    const res = await getBuildingPage(query);
    if (res.code === 200) {
      rows.value = res.data.records;
      total.value = res.data.total;
    } else {
      ElMessage.error(res.message);
    }
  } catch (error) {
    ElMessage.error("加载失败，请确认后端服务已启动");
  } finally {
    loading.value = false;
  }
}

/** 查询 */
function onSearch() {
  query.pageNum = 1;
  getList();
}

/** 重置 */
function onReset() {
  query.keyword = "";
  query.status = undefined;
  query.pageNum = 1;
  getList();
}

function handleSizeChange(size: number) {
  query.pageSize = size;
  getList();
}

function handleCurrentChange(page: number) {
  query.pageNum = page;
  getList();
}

/** 打开新增弹窗 */
function onAdd() {
  isEdit.value = false;
  Object.assign(form, {
    buildingId: undefined,
    buildingCode: "",
    buildingName: "",
    address: "",
    openTime: "08:00:00",
    closeTime: "22:00:00",
    status: 1,
    sort: 0
  });
  dialogVisible.value = true;
}

/** 打开编辑弹窗 */
function onEdit(row: any) {
  const r = row as Building;
  isEdit.value = true;
  Object.assign(form, r);
  dialogVisible.value = true;
}

/** 提交表单 */
async function onSubmit() {
  await formRef.value?.validate();
  if (isEdit.value) {
    const res = await updateBuilding(form.buildingId!, { ...form });
    res.code === 200
      ? ElMessage.success("更新成功")
      : ElMessage.error(res.message);
  } else {
    const res = await createBuilding({ ...form });
    res.code === 200
      ? ElMessage.success("新增成功")
      : ElMessage.error(res.message);
  }
  dialogVisible.value = false;
  getList();
}

/** 删除 */
async function onDelete(row: any) {
  const r = row as Building;
  await ElMessageBox.confirm(
    `确定要删除楼栋「${r.buildingName}」吗？其下的楼层、区域、座位会一并软删除。`,
    "删除确认",
    { type: "warning", confirmButtonText: "确定删除", cancelButtonText: "取消" }
  ).catch(() => Promise.reject());
  const res = await deleteBuilding(r.buildingId);
  res.code === 200
    ? ElMessage.success("删除成功")
    : ElMessage.error(res.message);
  getList();
}

onMounted(getList);
</script>

<template>
  <el-card shadow="never">
    <div class="mb-4">
      <el-form :inline="true" :model="query">
        <el-form-item label="关键字">
          <el-input
            v-model="query.keyword"
            placeholder="楼栋名称/编码"
            clearable
            class="w-56!"
            @keyup.enter="onSearch"
          />
        </el-form-item>
        <el-form-item label="状态">
          <el-select
            v-model="query.status"
            placeholder="全部"
            clearable
            class="w-40!"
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

    <div class="mb-4">
      <el-button v-perms="'building:add'" type="primary" @click="onAdd"
        >新增楼栋</el-button
      >
    </div>

    <el-table v-loading="loading" :data="rows" border row-key="buildingId">
      <el-table-column prop="buildingId" label="ID" width="70" />
      <el-table-column prop="buildingCode" label="楼栋编码" width="130" />
      <el-table-column prop="buildingName" label="楼栋名称" min-width="140" />
      <el-table-column
        prop="address"
        label="地址"
        min-width="160"
        show-overflow-tooltip
      />
      <el-table-column prop="openTime" label="开放时间" width="110" />
      <el-table-column prop="closeTime" label="关闭时间" width="110" />
      <el-table-column prop="sort" label="排序" width="80" />
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'info'">
            {{ row.status === 1 ? "开放" : "停用" }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="updatedAt" label="更新时间" width="180" />
      <el-table-column label="操作" width="160" fixed="right">
        <template #default="{ row }">
          <el-button
            v-perms="'building:edit'"
            link
            type="primary"
            @click="onEdit(row)"
            >编辑</el-button
          >
          <el-button
            v-perms="'building:delete'"
            link
            type="danger"
            @click="onDelete(row)"
            >删除</el-button
          >
        </template>
      </el-table-column>
    </el-table>

    <div class="mt-4 flex justify-end">
      <el-pagination
        v-model:current-page="query.pageNum"
        v-model:page-size="query.pageSize"
        :page-sizes="[10, 20, 50, 100]"
        :total="total"
        layout="total, sizes, prev, pager, next, jumper"
        @size-change="handleSizeChange"
        @current-change="handleCurrentChange"
      />
    </div>

    <el-dialog
      v-model="dialogVisible"
      :title="isEdit ? '编辑楼栋' : '新增楼栋'"
      width="560px"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="楼栋编码" prop="buildingCode">
          <el-input v-model="form.buildingCode" placeholder="如 building1" />
        </el-form-item>
        <el-form-item label="楼栋名称" prop="buildingName">
          <el-input v-model="form.buildingName" placeholder="如 总馆" />
        </el-form-item>
        <el-form-item label="地址">
          <el-input v-model="form.address" placeholder="选填" />
        </el-form-item>
        <el-form-item label="开放时间">
          <el-time-select
            v-model="form.openTime"
            start="00:00"
            step="00:30"
            end="23:30"
            class="w-40!"
          />
        </el-form-item>
        <el-form-item label="关闭时间">
          <el-time-select
            v-model="form.closeTime"
            start="00:30"
            step="00:30"
            end="23:30"
            class="w-40!"
          />
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="form.status">
            <el-radio :value="1">开放</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="form.sort" :min="0" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="onSubmit">确定</el-button>
      </template>
    </el-dialog>
  </el-card>
</template>
