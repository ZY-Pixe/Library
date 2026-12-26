<script setup lang="ts">
import { computed, onActivated, onDeactivated, onMounted, onUnmounted, ref, watch } from "vue";
import { useRoute } from "vue-router";
import dayjs from "dayjs";
import { ElMessage, ElMessageBox } from "element-plus";
import SeatCheckInDialog from "@/components/SeatCheckInDialog.vue";
import { actOperations } from "@/api/operations";
import { getUserInfo, hasPerms } from "@/utils/auth";
import { cancelReservation, reservationTabs } from "@/api/reservation";
import { useRecords } from "./useRecords";

defineOptions({ name: "BookingReservation" });

const route = useRoute();
const managementMode = computed(() => route.name === "BookingReservationManagement");
const isLibrarian = getUserInfo()?.roles?.includes("librarian") === true;
const canAssistCheckIn = isLibrarian && hasPerms("ops:assistedCheckin");
const canAssistCheckOut = isLibrarian && hasPerms("ops:assistedCheckout");

const checkInVisible = ref(false);
const checkInId = ref(0);
const scope = computed<"mine" | "all">(() => managementMode.value ? "all" : "mine");

const { activeTab, query, loading, total, rows, getList, search: onSearch, changePage } =
  useRecords(() => scope.value);

function onReset() {
  query.reserveDate = "";
  onSearch();
}

function handleSizeChange(size: number) {
  query.pageSize = size;
  onSearch();
}

async function onCancel(row: any) {
  const confirmed = await ElMessageBox.confirm(
    `确定取消 ${row.reserveDate} ${row.periodName} 的 ${row.seatCode} 预约吗？`,
    "取消预约",
    { type: "warning" }
  ).catch(() => false);
  if (!confirmed) return;
  const res = await cancelReservation(row.reservationId);
  res.code === 200
    ? ElMessage.success("已取消预约")
    : ElMessage.error(res.message);
  getList();
}

function onCheckIn(row: any) {
  checkInId.value = row.reservationId;
  checkInVisible.value = true;
}
async function sessionAction(action: string, row: any) {
  try {
    const res = await actOperations(action, { reservationId: row.reservationId });
    if (res.code !== 200) { ElMessage.error(res.message); return; }
    ElMessage.success("操作成功"); getList();
  } catch { ElMessage.error("操作失败"); }
}

async function assistCheckIn(row: any) {
  try {
    await ElMessageBox.confirm(
      `确认已核实 ${row.username} 到场，并为座位 ${row.seatCode} 代签到？`,
      "代签到", { type: "warning" }
    );
  } catch { return; }
  await sessionAction("assisted-checkin", row);
}

async function confirmCheckOut(row: any, assisted: boolean) {
  try {
    await ElMessageBox.confirm(
      `确认${assisted ? "为 " + row.username + " 代签退" : "签退"}座位 ${row.seatCode}？签退后座位将立即释放。`,
      assisted ? "代签退" : "签退", { type: "warning" }
    );
  } catch { return; }
  await sessionAction(assisted ? "assisted-checkout" : "checkout", row);
}

function statusTag(status: number, checkedInAt?: string | null, leftUntil?: string | null) {
  return leftUntil && status === 1 ? "warning" : status === 4 ? "danger" : checkedInAt ? "success" : status === 1 ? "warning" : status === 2 ? "info" : "primary";
}

function formatTime(value: string) {
  return value ? dayjs(value).format("YYYY-MM-DD HH:mm:ss") : "-";
}

let refreshTimer: ReturnType<typeof setInterval> | undefined;
function startRefresh() {
  if (!refreshTimer) refreshTimer = setInterval(() => {
    if (!loading.value && !document.hidden) getList();
  }, 15000);
}
function stopRefresh() {
  if (refreshTimer) clearInterval(refreshTimer);
  refreshTimer = undefined;
}
onMounted(() => { getList(); startRefresh(); });
onActivated(() => { if (!refreshTimer) { getList(); startRefresh(); } });
onDeactivated(stopRefresh);
onUnmounted(stopRefresh);
watch(() => route.name, name => {
  if (name !== "BookingReservation" && name !== "BookingReservationManagement") return;
  activeTab.value = "ALL";
  onReset();
});
</script>

<template>
  <el-card shadow="never">
    <div v-if="managementMode" class="mb-4 text-lg font-medium">全体预约管理</div>
    <el-alert
      v-if="managementMode && isLibrarian && !canAssistCheckIn"
      class="mb-3"
      type="warning"
      :closable="false"
      title="当前登录权限未包含代签到，请退出后重新登录。"
    />
    <el-tabs v-model="activeTab" @tab-change="onSearch">
      <el-tab-pane
        v-for="tab in reservationTabs"
        :key="tab.name"
        :name="tab.name"
        :label="tab.label"
      />
    </el-tabs>

    <div class="mb-4">
      <el-form :inline="true" :model="query">
        <el-form-item label="预约日期">
          <el-date-picker
            v-model="query.reserveDate"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="全部日期"
            clearable
            class="w-48!"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="onSearch">查询</el-button>
          <el-button @click="onReset">重置</el-button>
        </el-form-item>
      </el-form>
    </div>

    <el-table v-loading="loading" :data="rows" border row-key="reservationId">
      <el-table-column prop="reservationId" label="ID" width="70" />
      <el-table-column prop="seatCode" label="座位编码" width="130" />
      <el-table-column label="所在位置" min-width="200" show-overflow-tooltip>
        <template #default="{ row }">
          {{ row.buildingName }} / {{ row.floorName }} / {{ row.areaName }}
        </template>
      </el-table-column>
      <el-table-column prop="reserveDate" label="预约日期" width="120" />
      <el-table-column prop="periodName" label="预约范围" width="80" />
      <el-table-column label="状态" width="110">
        <template #default="{ row }">
          <el-tag :type="statusTag(row.status, row.checkedInAt, row.leftUntil)">{{ row.statusName }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="暂离截止" width="180">
        <template #default="{ row }">{{ row.leftUntil ? formatTime(row.leftUntil) : "-" }}</template>
      </el-table-column>
      <el-table-column
        v-if="scope === 'all'"
        prop="username"
        label="预约人"
        width="110"
      />
      <el-table-column
        prop="remark"
        label="备注"
        min-width="140"
        show-overflow-tooltip
      />
      <el-table-column label="创建时间" width="180">
        <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="240" fixed="right">
        <template #default="{ row }">
          <el-button
            v-if="scope === 'mine' && row.status === 1 && !row.checkedInAt"
            link type="primary" @click="onCheckIn(row)"
          >签到</el-button>
          <el-button
            v-if="managementMode && canAssistCheckIn && row.status === 1 && !row.checkedInAt"
            link type="primary" @click="assistCheckIn(row)"
          >代签到</el-button>
          <el-button
            v-if="managementMode && canAssistCheckOut && row.status === 1 && row.checkedInAt"
            link type="success" @click="confirmCheckOut(row, true)"
          >代签退并释放</el-button>
          <template v-if="!managementMode && row.status === 1 && row.checkedInAt">
            <el-button v-if="!row.leftUntil" link type="primary" @click="sessionAction('leave', row)">暂离</el-button>
            <el-button v-else-if="row.statusName === '暂离中'" link type="primary" @click="sessionAction('return', row)">返回</el-button>
            <el-button link type="success" @click="confirmCheckOut(row, false)">签退</el-button>
          </template>
          <el-button
            v-if="row.status === 1 && !row.checkedInAt && (!managementMode || hasPerms('reservation:cancelAny'))"
            v-perms="'reservation:cancel'"
            link
            type="danger"
            @click="onCancel(row)"
          >
            取消
          </el-button>
          <span v-if="row.status !== 1">-</span>
        </template>
      </el-table-column>
    </el-table>

    <div class="mt-4 flex justify-end">
      <el-pagination
        background
        layout="total, sizes, prev, pager, next, jumper"
        :current-page="query.pageNum"
        :page-size="query.pageSize"
        :page-sizes="[10, 20, 50]"
        :total="total"
        @size-change="handleSizeChange"
        @current-change="changePage"
      />
    </div>
  </el-card>
  <SeatCheckInDialog v-model="checkInVisible" :reservation-id="checkInId" @success="getList" />
</template>
