<script setup lang="ts">
import { onMounted, reactive, ref } from "vue";
import { ElMessage, ElMessageBox } from "element-plus";
import {
  createFloor,
  deleteFloor,
  getBuildingPage,
  getFloorPage,
  updateFloor
} from "@/api/booking";
import type { Building, Floor } from "@/api/types";

defineOptions({ name: "BookingFloor" });

const loading = ref(false);
const total = ref(0);
const rows = ref<Floor[]>([]);
const buildings = ref<Building[]>([]);
const dialogVisible = ref(false);
const isEdit = ref(false);
const formRef = ref();

const query = reactive({
  pageNum: 1,
  pageSize: 10,
  keyword: "",
  status: undefined as number | undefined,
  buildingId: undefined as number | undefined
});

const form = reactive<Partial<Floor>>({
  floorId: undefined,
  buildingId: undefined,
  floorCode: "",
  floorName: "",
  status: 1,
  sort: 0
});

const rules = {
  buildingId: [
    { required: true, message: "请选择所属楼栋", trigger: "change" }
  ],
  floorCode: [{ required: true, message: "请输入楼层编码", trigger: "blur" }],
  floorName: [{ required: true, message: "请输入楼层名称", trigger: "blur" }]
};

async function getList() {
  loading.value = true;
  try {
    const res = await getFloorPage(query);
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

/** 加载楼栋下拉选项 */
async function getBuildings() {
  const res = await getBuildingPage({ pageNum: 1, pageSize: 200 });
  if (res.code === 200) {
    buildings.value = res.data.records;
  }
}

function onSearch() {
  query.pageNum = 1;
  getList();
}

function onReset() {
  query.keyword = "";
  query.status = undefined;
  query.buildingId = undefined;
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

function onAdd() {
  isEdit.value = false;
  Object.assign(form, {
    floorId: undefined,
    buildingId: query.buildingId,
    floorCode: "",
    floorName: "",
    status: 1,
    sort: 0
  });
  dialogVisible.value = true;
}

function onEdit(row: any) {
  const r = row as Floor;
  isEdit.value = true;
  Object.assign(form, r);
  dialogVisible.value = true;
}

async function onSubmit() {
  await formRef.value?.validate();
  const res = isEdit.value
    ? await updateFloor(form.floorId!, { ...form })
    : await createFloor({ ...form });
  res.code === 200
    ? ElMessage.success(isEdit.value ? "更新成功" : "新增成功")
    : ElMessage.error(res.message);
  dialogVisible.value = false;
  getList();
}

async function onDelete(row: any) {
  const r = row as Floor;
  await ElMessageBox.confirm(
    `确定要删除楼层「${r.floorName}」吗？其下的区域、座位会一并软删除。`,
    "删除确认",
    { type: "warning", confirmButtonText: "确定删除", cancelButtonText: "取消" }
  ).catch(() => Promise.reject());
  const res = await deleteFloor(r.floorId);
  res.code === 200
    ? ElMessage.success("删除成功")
    : ElMessage.error(res.message);
  getList();
}

onMounted(() => {
  getBuildings();
  getList();
});
</script>

<template>
  <el-card shadow="never">
    <div class="mb-4">
      <el-form :inline="true" :model="query">
        <el-form-item label="所属楼栋">
          <el-select
            v-model="query.buildingId"
            placeholder="全部"
            clearable
            class="w-48!"
          >
            <el-option
              v-for="item in buildings"
              :key="item.buildingId"
              :label="item.buildingName"
              :value="item.buildingId"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="关键字">
          <el-input
            v-model="query.keyword"
            placeholder="楼层名称/编码"
            clearable
            class="w-52!"
            @keyup.enter="onSearch"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="onSearch">查询</el-button>
          <el-button @click="onReset">重置</el-button>
        </el-form-item>
      </el-form>
    </div>

    <div class="mb-4">
      <el-button v-perms="'floor:add'" type="primary" @click="onAdd"
        >新增楼层</el-button
      >
    </div>

    <el-table v-loading="loading" :data="rows" border row-key="floorId">
      <el-table-column prop="floorId" label="ID" width="70" />
      <el-table-column prop="buildingId" label="楼栋ID" width="90" />
      <el-table-column prop="floorCode" label="楼层编码" width="130" />
      <el-table-column prop="floorName" label="楼层名称" min-width="130" />
      <el-table-column label="开放时间" width="170">
        <template #default="{ row }">
          {{ row.openTime ?? "不限" }} - {{ row.closeTime ?? "不限" }}
        </template>
      </el-table-column>
      <el-table-column prop="sort" label="排序" width="80" />
      <el-table-column label="状态" width="140">
        <template #default="{ row }">
          <el-tooltip
            v-if="row.effectiveStatus === 0"
            :content="row.closedReason || '已关闭'"
            placement="top"
          >
            <el-tag type="info">已关闭</el-tag>
          </el-tooltip>
          <el-tag v-else :type="row.status === 1 ? 'success' : 'info'">
            {{ row.status === 1 ? "开放" : "停用" }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="updatedAt" label="更新时间" width="180" />
      <el-table-column label="操作" width="160" fixed="right">
        <template #default="{ row }">
          <el-button
            v-perms="'floor:edit'"
            link
            type="primary"
            @click="onEdit(row)"
            >编辑</el-button
          >
          <el-button
            v-perms="'floor:delete'"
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
      :title="isEdit ? '编辑楼层' : '新增楼层'"
      width="560px"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="所属楼栋" prop="buildingId">
          <el-select
            v-model="form.buildingId"
            placeholder="请选择"
            class="w-full"
          >
            <el-option
              v-for="item in buildings"
              :key="item.buildingId"
              :label="item.buildingName"
              :value="item.buildingId"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="楼层编码" prop="floorCode">
          <el-input v-model="form.floorCode" placeholder="如 floor1" />
        </el-form-item>
        <el-form-item label="楼层名称" prop="floorName">
          <el-input v-model="form.floorName" placeholder="如 一楼" />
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
