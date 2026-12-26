<script setup lang="ts">
import { onMounted, reactive, ref } from "vue";
import { ElMessage, ElMessageBox } from "element-plus";
import {
  createSeat,
  deleteSeat,
  getAreaPage,
  getBuildingPage,
  getFloorPage,
  getSeatDetailList,
  updateSeat
} from "@/api/booking";
import type { Area, Building, Floor, SeatDetail } from "@/api/types";

defineOptions({ name: "BookingSeat" });

const loading = ref(false);
const rows = ref<SeatDetail[]>([]);
const buildings = ref<Building[]>([]);
const floors = ref<Floor[]>([]);
const areas = ref<Area[]>([]);
const dialogVisible = ref(false);
const isEdit = ref(false);
const formRef = ref();

const query = reactive({
  keyword: "",
  status: undefined as number | undefined,
  buildingId: undefined as number | undefined,
  floorId: undefined as number | undefined,
  areaId: undefined as number | undefined
});

const form = reactive({
  seatId: undefined as number | undefined,
  areaId: undefined as number | undefined,
  colLetter: "",
  rowNum: 1,
  seatNo: "",
  seatCode: "",
  status: 1,
  remark: ""
});

const rules = {
  areaId: [{ required: true, message: "请选择所属区域", trigger: "change" }],
  colLetter: [{ required: true, message: "请输入列号字母", trigger: "blur" }],
  rowNum: [{ required: true, message: "请输入行号", trigger: "blur" }],
  seatNo: [{ required: true, message: "请输入座位编号", trigger: "blur" }],
  seatCode: [{ required: true, message: "请输入座位编码", trigger: "blur" }]
};

const statusOptions = [
  { label: "可用", value: 1 },
  { label: "维修", value: 2 },
  { label: "停用", value: 3 }
];

async function getList() {
  loading.value = true;
  try {
    const res = await getSeatDetailList(query);
    if (res.code === 200) {
      rows.value = res.data;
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

async function getAreas(floorId?: number) {
  const res = await getAreaPage({ pageNum: 1, pageSize: 200, floorId });
  if (res.code === 200) {
    areas.value = res.data.records;
  }
}

function onBuildingChange(buildingId: number | undefined) {
  query.floorId = undefined;
  query.areaId = undefined;
  getFloors(buildingId);
  getAreas();
}

function onFloorChange(floorId: number | undefined) {
  query.areaId = undefined;
  getAreas(floorId);
}

function onSearch() {
  getList();
}

function onReset() {
  query.keyword = "";
  query.status = undefined;
  query.buildingId = undefined;
  query.floorId = undefined;
  query.areaId = undefined;
  getFloors();
  getAreas();
  getList();
}

function onAdd() {
  isEdit.value = false;
  Object.assign(form, {
    seatId: undefined,
    areaId: query.areaId,
    colLetter: "",
    rowNum: 1,
    seatNo: "",
    seatCode: "",
    status: 1,
    remark: ""
  });
  dialogVisible.value = true;
}

function onEdit(row: any) {
  const r = row as SeatDetail;
  isEdit.value = true;
  Object.assign(form, {
    seatId: r.seatId,
    areaId: r.areaId,
    colLetter: r.colLetter,
    rowNum: r.rowNum,
    seatNo: r.seatNo,
    seatCode: r.seatCode,
    status: r.status,
    remark: r.remark ?? ""
  });
  dialogVisible.value = true;
}

async function onSubmit() {
  await formRef.value?.validate();
  const res = isEdit.value
    ? await updateSeat(form.seatId!, { ...form })
    : await createSeat({ ...form });
  res.code === 200
    ? ElMessage.success(isEdit.value ? "更新成功" : "新增成功")
    : ElMessage.error(res.message);
  dialogVisible.value = false;
  getList();
}

async function onDelete(row: any) {
  const r = row as SeatDetail;
  await ElMessageBox.confirm(
    `确定要删除座位「${r.seatCode}」吗？`,
    "删除确认",
    { type: "warning", confirmButtonText: "确定删除", cancelButtonText: "取消" }
  ).catch(() => Promise.reject());
  const res = await deleteSeat(r.seatId);
  res.code === 200
    ? ElMessage.success("删除成功")
    : ElMessage.error(res.message);
  getList();
}

onMounted(() => {
  getBuildings();
  getFloors();
  getAreas();
  getList();
});
</script>

<template>
  <el-card shadow="never">
    <div class="mb-4">
      <el-form :inline="true" :model="query">
        <el-form-item label="楼栋">
          <el-select
            v-model="query.buildingId"
            placeholder="全部"
            clearable
            class="w-40!"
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
        <el-form-item label="楼层">
          <el-select
            v-model="query.floorId"
            placeholder="全部"
            clearable
            class="w-40!"
            @change="onFloorChange"
          >
            <el-option
              v-for="item in floors"
              :key="item.floorId"
              :label="item.floorName"
              :value="item.floorId"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="区域">
          <el-select
            v-model="query.areaId"
            placeholder="全部"
            clearable
            class="w-44!"
          >
            <el-option
              v-for="item in areas"
              :key="item.areaId"
              :label="item.areaName"
              :value="item.areaId"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select
            v-model="query.status"
            placeholder="全部"
            clearable
            class="w-30!"
          >
            <el-option
              v-for="item in statusOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="关键字">
          <el-input
            v-model="query.keyword"
            placeholder="座位编码/编号"
            clearable
            class="w-48!"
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
      <el-button v-perms="'seat:add'" type="primary" @click="onAdd"
        >新增座位</el-button
      >
    </div>

    <el-table v-loading="loading" :data="rows" border row-key="seatId">
      <el-table-column prop="seatId" label="ID" width="70" />
      <el-table-column prop="buildingName" label="楼栋" width="110" />
      <el-table-column prop="floorName" label="楼层" width="100" />
      <el-table-column prop="areaName" label="区域" width="120" />
      <el-table-column prop="colLetter" label="列" width="70" />
      <el-table-column prop="rowNum" label="行" width="70" />
      <el-table-column prop="seatNo" label="座位号" width="100" />
      <el-table-column
        prop="seatCode"
        label="座位编码"
        min-width="200"
        show-overflow-tooltip
      />
      <el-table-column label="开放时间" width="170">
        <template #default="{ row }">
          {{ row.openTime ?? "不限" }} - {{ row.closeTime ?? "不限" }}
        </template>
      </el-table-column>
      <el-table-column label="状态" width="140">
        <template #default="{ row }">
          <el-tooltip
            v-if="row.effectiveStatus === 0"
            :content="row.closedReason || '已关闭'"
            placement="top"
          >
            <el-tag type="info">已关闭</el-tag>
          </el-tooltip>
          <el-tag v-else :type="row.status === 1 ? 'success' : 'warning'">
            {{ statusOptions.find(t => t.value === row.status)?.label ?? "-" }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column
        prop="remark"
        label="备注"
        min-width="120"
        show-overflow-tooltip
      />
      <el-table-column prop="updatedAt" label="更新时间" width="180" />
      <el-table-column label="操作" width="160" fixed="right">
        <template #default="{ row }">
          <el-button
            v-perms="'seat:edit'"
            link
            type="primary"
            @click="onEdit(row)"
            >编辑</el-button
          >
          <el-button
            v-perms="'seat:delete'"
            link
            type="danger"
            @click="onDelete(row)"
            >删除</el-button
          >
        </template>
      </el-table-column>
    </el-table>

    <el-dialog
      v-model="dialogVisible"
      :title="isEdit ? '编辑座位' : '新增座位'"
      width="560px"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="所属区域" prop="areaId">
          <el-select v-model="form.areaId" placeholder="请选择" class="w-full">
            <el-option
              v-for="item in areas"
              :key="item.areaId"
              :label="`${item.areaName} (${item.areaCode})`"
              :value="item.areaId"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="列号" prop="colLetter">
          <el-input v-model="form.colLetter" placeholder="小写字母，如 a" />
        </el-form-item>
        <el-form-item label="行号" prop="rowNum">
          <el-input-number v-model="form.rowNum" :min="1" />
        </el-form-item>
        <el-form-item label="座位编号" prop="seatNo">
          <el-input v-model="form.seatNo" placeholder="如 a1" />
        </el-form-item>
        <el-form-item label="座位编码" prop="seatCode">
          <el-input
            v-model="form.seatCode"
            placeholder="楼栋/楼层/区域/座位号，如 building1/floor1/A/a1"
          />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="form.status" class="w-full">
            <el-option
              v-for="item in statusOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="onSubmit">确定</el-button>
      </template>
    </el-dialog>
  </el-card>
</template>
