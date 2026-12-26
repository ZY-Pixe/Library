<script setup lang="ts">
import { onMounted, reactive, ref } from "vue";
import { ElMessage, ElMessageBox } from "element-plus";
import {
  createArea,
  deleteArea,
  getAreaPage,
  getBuildingPage,
  getFloorPage,
  updateArea
} from "@/api/booking";
import type { Area, Building, Floor } from "@/api/types";

defineOptions({ name: "BookingArea" });

const loading = ref(false);
const total = ref(0);
const rows = ref<Area[]>([]);
const buildings = ref<Building[]>([]);
const floors = ref<Floor[]>([]);
const dialogVisible = ref(false);
const isEdit = ref(false);
const formRef = ref();

const query = reactive({
  pageNum: 1,
  pageSize: 10,
  keyword: "",
  status: undefined as number | undefined,
  buildingId: undefined as number | undefined,
  floorId: undefined as number | undefined,
  areaType: undefined as number | undefined
});

const form = reactive<Partial<Area>>({
  areaId: undefined,
  floorId: undefined,
  areaCode: "",
  areaName: "",
  areaType: 1,
  planImage: "",
  status: 1,
  sort: 0
});

const rules = {
  floorId: [{ required: true, message: "请选择所属楼层", trigger: "change" }],
  areaCode: [{ required: true, message: "请输入区域编码", trigger: "blur" }],
  areaName: [{ required: true, message: "请输入区域名称", trigger: "blur" }]
};

const areaTypeOptions = [
  { label: "自习区", value: 1 },
  { label: "阅览区", value: 2 },
  { label: "电子阅览区", value: 3 },
  { label: "研讨室", value: 4 }
];

async function getList() {
  loading.value = true;
  try {
    const res = await getAreaPage(query);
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

async function getBuildings() {
  const res = await getBuildingPage({ pageNum: 1, pageSize: 200 });
  if (res.code === 200) {
    buildings.value = res.data.records;
  }
}

/** 加载楼层下拉选项 */
async function getFloors(buildingId?: number) {
  const res = await getFloorPage({
    pageNum: 1,
    pageSize: 200,
    buildingId
  });
  if (res.code === 200) {
    floors.value = res.data.records;
  }
}

/** 查询条件里切换楼栋时，联动刷新楼层 */
function onBuildingChange(buildingId: number | undefined) {
  query.floorId = undefined;
  getFloors(buildingId);
}

function onSearch() {
  query.pageNum = 1;
  getList();
}

function onReset() {
  query.keyword = "";
  query.status = undefined;
  query.floorId = undefined;
  query.areaType = undefined;
  query.pageNum = 1;
  getFloors();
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
    areaId: undefined,
    floorId: query.floorId,
    areaCode: "",
    areaName: "",
    areaType: 1,
    planImage: "",
    status: 1,
    sort: 0
  });
  dialogVisible.value = true;
}

function onEdit(row: any) {
  const r = row as Area;
  isEdit.value = true;
  Object.assign(form, r);
  dialogVisible.value = true;
}

async function onSubmit() {
  await formRef.value?.validate();
  const res = isEdit.value
    ? await updateArea(form.areaId!, { ...form })
    : await createArea({ ...form });
  res.code === 200
    ? ElMessage.success(isEdit.value ? "更新成功" : "新增成功")
    : ElMessage.error(res.message);
  dialogVisible.value = false;
  getList();
}

async function onDelete(row: any) {
  const r = row as Area;
  await ElMessageBox.confirm(
    `确定要删除区域「${r.areaName}」吗？其下的座位会一并软删除。`,
    "删除确认",
    { type: "warning", confirmButtonText: "确定删除", cancelButtonText: "取消" }
  ).catch(() => Promise.reject());
  const res = await deleteArea(r.areaId);
  res.code === 200
    ? ElMessage.success("删除成功")
    : ElMessage.error(res.message);
  getList();
}

onMounted(() => {
  getBuildings();
  getFloors();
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
            class="w-44!"
            @change="onBuildingChange"
          >
            <el-option
              v-for="item in buildings"
              :key="item.buildingId"
              :label="item.buildingName"
              :value="item.buildingId"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="所属楼层">
          <el-select
            v-model="query.floorId"
            placeholder="全部"
            clearable
            class="w-44!"
          >
            <el-option
              v-for="item in floors"
              :key="item.floorId"
              :label="item.floorName"
              :value="item.floorId"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="区域类型">
          <el-select
            v-model="query.areaType"
            placeholder="全部"
            clearable
            class="w-36!"
          >
            <el-option
              v-for="item in areaTypeOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="关键字">
          <el-input
            v-model="query.keyword"
            placeholder="区域名称/编码"
            clearable
            class="w-44!"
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
      <el-button v-perms="'area:add'" type="primary" @click="onAdd"
        >新增区域</el-button
      >
    </div>

    <el-table v-loading="loading" :data="rows" border row-key="areaId">
      <el-table-column prop="areaId" label="ID" width="70" />
      <el-table-column prop="floorId" label="楼层ID" width="90" />
      <el-table-column prop="areaCode" label="区域编码" width="100" />
      <el-table-column prop="areaName" label="区域名称" min-width="140" />
      <el-table-column label="区域类型" width="120">
        <template #default="{ row }">
          <el-tag>{{
            areaTypeOptions.find(t => t.value === row.areaType)?.label ?? "-"
          }}</el-tag>
        </template>
      </el-table-column>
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
            v-perms="'area:edit'"
            link
            type="primary"
            @click="onEdit(row)"
            >编辑</el-button
          >
          <el-button
            v-perms="'area:delete'"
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
      :title="isEdit ? '编辑区域' : '新增区域'"
      width="560px"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="所属楼层" prop="floorId">
          <el-select v-model="form.floorId" placeholder="请选择" class="w-full">
            <el-option
              v-for="item in floors"
              :key="item.floorId"
              :label="`${item.floorName} (${item.floorCode})`"
              :value="item.floorId"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="区域编码" prop="areaCode">
          <el-input v-model="form.areaCode" placeholder="如 A" />
        </el-form-item>
        <el-form-item label="区域名称" prop="areaName">
          <el-input v-model="form.areaName" placeholder="如 自习区A" />
        </el-form-item>
        <el-form-item label="区域类型">
          <el-select v-model="form.areaType" class="w-full">
            <el-option
              v-for="item in areaTypeOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="平面图">
          <el-input v-model="form.planImage" placeholder="图片URL，选填" />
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
