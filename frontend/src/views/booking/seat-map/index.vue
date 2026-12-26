<script setup lang="ts">
import { computed, onActivated, onDeactivated, onMounted, onUnmounted, reactive, ref } from "vue";
import dayjs from "dayjs";
import { ElMessage, ElMessageBox } from "element-plus";
import { useRouter } from "vue-router";
import type { Area } from "@/api/types";
import {
  createReservation,
  getMyActiveReservation,
  getSeatMap,
  getBookingAreas,
  type ReservationVO,
  type SeatCellVO,
  type SeatMapVO
} from "@/api/reservation";
import { hasPerms } from "@/utils/auth";
import { actOperations } from "@/api/operations";

defineOptions({ name: "BookingSeatMap" });

const areas = ref<Area[]>([]);
const loading = ref(false);
const submitting = ref(false);
let mapRequest = 0;
let activeRequest = 0;
const mapData = ref<SeatMapVO | null>(null);
const dialogVisible = ref(false);
const selected = ref<SeatCellVO | null>(null);
const remark = ref("");
/** 当前用户已生效的预约（一个用户同时只能预约一个座位） */
const myActive = ref<ReservationVO | null>(null);
const activeLoaded = ref(false);

const query = reactive({
  areaId: undefined as number | undefined,
  date: dayjs().format("YYYY-MM-DD")
});

const canCreate = hasPerms("reservation:create");
const router = useRouter();

/** 按「列-行」建索引，网格渲染时 O(1) 取格子 */
const cellMap = computed(() => {
  const m = new Map<string, SeatCellVO>();
  (mapData.value?.seats ?? []).forEach(cell => {
    m.set(`${cell.colLetter}-${cell.rowNum}`, cell);
  });
  return m;
});

/** 楼栋的开放 / 关闭时间（楼层、区域、座位继承楼栋，始终一致） */
const openHoursText = computed(() => {
  const open = mapData.value?.openTime;
  const close = mapData.value?.closeTime;
  if (!open && !close) return "不限";
  return `${open ?? "不限"} - ${close ?? "不限"}`;
});

/** 区域是否因楼栋 / 楼层关闭而整体关闭 */
const areaClosed = computed(() => mapData.value?.closed === true);

const clock = ref(dayjs());
let clockTimer: ReturnType<typeof setInterval> | undefined;
function startClock() {
  clock.value = dayjs();
  if (!clockTimer) clockTimer = setInterval(() => {
    clock.value = dayjs();
    if (query.areaId && !loading.value) loadSeatMap(true);
    if (canCreate) loadMyActive();
  }, 15000);
}
function stopClock() {
  if (clockTimer) clearInterval(clockTimer);
  clockTimer = undefined;
}
onMounted(startClock);
onActivated(startClock);
onDeactivated(stopClock);
onUnmounted(stopClock);

const canBookDate = computed(() => {
  const close = mapData.value?.closeTime;
  return !!close && !areaClosed.value &&
    clock.value.isBefore(dayjs(`${query.date}T${close}`));
});
const selectedOccupied = computed(() => !!selected.value?.occupiedPeriods.length);

/** 区域下拉里，把已关闭的区域标注出来 */
const areaOptions = computed(() =>
  areas.value.map(item => ({
    ...item,
    label:
      item.effectiveStatus === 0 ? `${item.areaName}（已关闭）` : item.areaName
  }))
);

function cellAt(col: string, row: number): SeatCellVO | undefined {
  return cellMap.value.get(`${col}-${row}`);
}

async function loadAreas() {
  try {
    const res = await getBookingAreas();
    if (res.code === 200) {
      areas.value = res.data.records;
      if (!areas.value.some(a=>a.areaId===query.areaId)) query.areaId=areas.value[0]?.areaId;
    } else {
      ElMessage.error(res.message);
    }
  } catch { ElMessage.error("区域加载失败，请重新登录或联系管理员检查座位图权限"); }
}

async function loadSeatMap(silent = false) {
  if (!query.areaId) return;
  const request = ++mapRequest;
  if (!silent) loading.value = true;
  try {
    const res = await getSeatMap(query.areaId, query.date);
    if (request !== mapRequest) return;
    if (res.code === 200) {
      mapData.value = res.data;
    } else {
      ElMessage.error(res.message);
    }
  } catch {
    if (!silent && request === mapRequest) ElMessage.error("加载座位图失败，请确认后端服务已启动");
  } finally {
    if (request === mapRequest) loading.value = false;
  }
}

function onQueryChange() {
  loadSeatMap();
}
async function refreshAreas() {
  await loadAreas();
  await loadSeatMap();
}

/** 拉取当前用户已生效的预约，用于预约前拦截 */
async function loadMyActive() {
  const request = ++activeRequest;
  try {
    const res = await getMyActiveReservation();
    if (request !== activeRequest) return;
    myActive.value = res.code === 200 ? res.data : null;
    activeLoaded.value = res.code === 200;
  } catch {
    if (request !== activeRequest) return;
    myActive.value = null;
    activeLoaded.value = false;
    return;
  }
}

function seatClass(cell?: SeatCellVO) {
  if (!cell) return "seat-empty";
  // 上级关闭或当天已闭馆时，座位置灰
  if (cell.bookable === false) return "seat-closed";
  if (cell.status === 2) return "seat-repair";
  if (cell.status === 3) return "seat-disabled";
  if (!canBookDate.value) return "seat-closed";
  if (cell.occupiedPeriods.length) return "seat-occupied";
  return "seat-free";
}

function onSeatClick(cell?: SeatCellVO) {
  if (!cell) return;
  clock.value = dayjs();
  if (!canBookDate.value) {
    ElMessage.warning("当前日期没有可预约的开放时间");
    return;
  }
  if (cell.bookable === false) {
    ElMessage.warning(cell.unavailableReason || "该座位当前不可预约");
    return;
  }
  if (cell.status !== 1) return;
  if (!canCreate) {
    ElMessage.warning("当前账号没有预约权限");
    return;
  }
  // 一个用户同时只能预约一个座位，已有生效预约时直接拦下，
  // 换座位必须先去「我的预约」取消当前预约，不做自动切换
  if (myActive.value) {
    ElMessageBox.confirm(
      `你已经预约了座位了（${myActive.value.reserveDate} ${myActive.value.periodName} · ${myActive.value.seatCode}），如需要重新预约座位，请先在我的预约中取消当前座位的预约。是否现在去「我的预约」取消？`,
      "已有预约",
      {
        type: "warning",
        confirmButtonText: "去我的预约取消",
        cancelButtonText: "知道了"
      }
    )
      .then(() => router.push("/booking/reservation"))
      .catch(() => {});
    return;
  }
  selected.value = cell;
  remark.value = "";
  dialogVisible.value = true;
}

async function onSubmit() {
  if (!selected.value || submitting.value) return;
  // 提交前再校验一次：区域可能已关闭
  if (areaClosed.value) {
    ElMessage.warning(mapData.value?.closedReason || "该区域已关闭，不可预约");
    dialogVisible.value = false;
    return;
  }
  clock.value = dayjs();
  if (!canBookDate.value) {
    ElMessage.warning("该日期已结束开放");
    return;
  }
  submitting.value = true;
  const seatId = selected.value.seatId;
  try {
    if (selectedOccupied.value) {
      const r = await actOperations("wait", { seatId, date: query.date });
      if (r.code !== 200) ElMessage.warning(r.message);
      else if (r.data?.status === "cancelled") ElMessage.warning("候补已取消，请查看通知");
      else ElMessage.success(r.data?.status === "claimed" ? "候补已自动预约成功" : "已加入候补");
    } else {
      const res = await createReservation({
        seatId,
        reserveDate: query.date,
        remark: remark.value || undefined
      });
      if (res.code === 200) ElMessage.success("预约成功");
      else ElMessage.warning(res.message);
    }
  } catch {
    ElMessage.warning("提交结果未确认，请先查看我的预约和候补记录");
  } finally {
    dialogVisible.value = false;
    await Promise.all([loadSeatMap(), loadMyActive()]);
    submitting.value = false;
  }
}

onMounted(async () => {
  await loadAreas();
  await loadSeatMap();
  await loadMyActive();
});

// 项目开启了 KeepAlive，从「我的预约」取消后返回本页时 onMounted 不会重跑，
// 必须用 onActivated 重新拉一次，否则 myActive 会一直是旧值，把用户误拦在门外
onActivated(async () => {
  await loadSeatMap();
  await loadMyActive();
});
</script>

<template>
  <el-card v-loading="loading" shadow="never">
    <div class="mb-4">
      <el-form :inline="true" :model="query">
        <el-form-item label="区域">
          <el-select
            v-model="query.areaId"
            placeholder="请选择区域"
            class="w-56!"
            @change="onQueryChange"
          >
            <el-option
              v-for="item in areaOptions"
              :key="item.areaId"
              :label="item.label"
              :value="item.areaId"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="日期">
          <el-date-picker
            v-model="query.date"
            type="date"
            value-format="YYYY-MM-DD"
            :clearable="false"
            class="w-44!"
            @change="onQueryChange"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="refreshAreas">刷新</el-button>
          <el-button v-if="canCreate && activeLoaded && !myActive" @click="router.push({ path: '/booking/operations', query: { tab: 'waitlist', date: query.date } })">全局候补</el-button>
        </el-form-item>
      </el-form>
    </div>

    <el-alert
      v-if="areaClosed"
      class="mb-3"
      type="error"
      show-icon
      :closable="false"
      title="该区域已关闭"
      :description="
        mapData?.closedReason || '上一级已关闭，本区域及其座位均不可预约。'
      "
    />

    <el-alert
      v-else-if="mapData && !canBookDate"
      class="mb-3"
      type="warning"
      show-icon
      :closable="false"
      title="当前日期已无可预约的开放时间"
    />

    <el-alert
      v-if="myActive"
      class="mb-3"
      type="warning"
      show-icon
      :closable="false"
      title="您已有生效的预约"
      :description="`${myActive.reserveDate} ${myActive.periodName} · ${myActive.buildingName || ''} ${myActive.areaName || ''} ${myActive.seatCode}。你已经预约了座位了，如需要重新预约座位，请先在我的预约中取消当前座位的预约。`"
    >
      <el-button
        class="mt-2"
        size="small"
        type="warning"
        @click="router.push('/booking/reservation')"
      >
        去「我的预约」取消
      </el-button>
    </el-alert>

    <div v-if="mapData" class="mb-3 text-sm text-gray-500">
      {{ mapData.buildingName }} / {{ mapData.floorName }} /
      {{ mapData.areaName }} —— 共 {{ mapData.seats.length }} 个座位， 开放时间
      {{ openHoursText }}
    </div>

    <div class="mb-4 flex flex-wrap gap-4 text-sm">
      <span><i class="legend seat-free" />可预约</span>
      <span><i class="legend seat-occupied" />已被预约</span>
      <span><i class="legend seat-repair" />维修中</span>
      <span><i class="legend seat-disabled" />已停用</span>
      <span><i class="legend seat-closed" />已关闭不可约</span>
    </div>

    <div v-if="mapData && mapData.columns.length" class="seat-grid-wrap">
      <div
        class="seat-grid"
        :style="{
          gridTemplateColumns: `repeat(${mapData.columns.length}, 76px)`
        }"
      >
        <div class="seat-corner" />
        <div
          v-for="col in mapData.columns"
          :key="`head-${col}`"
          class="seat-head"
        >
          {{ col.toUpperCase() }}
        </div>
        <template v-for="row in mapData.rows" :key="`row-${row}`">
          <div class="seat-head">{{ row }}</div>
          <div
            v-for="col in mapData.columns"
            :key="`${col}-${row}`"
            :class="['seat', seatClass(cellAt(col, row))]"
            :title="cellAt(col, row)?.unavailableReason || ''"
            @click="onSeatClick(cellAt(col, row))"
          >
            <template v-if="cellAt(col, row)">
              <span class="seat-no">{{ cellAt(col, row).seatNo }}</span>
              <span class="seat-sub">
                {{
                  cellAt(col, row).bookable === false
                    ? "关闭"
                    : cellAt(col, row).occupiedPeriods.length > 0
                      ? "已约"
                      : ""
                }}
              </span>
            </template>
          </div>
        </template>
      </div>
    </div>
    <el-empty v-else-if="!loading" description="暂无座位数据" />

    <el-dialog v-model="dialogVisible" title="确认预约" width="420px">
      <el-descriptions :column="1" border>
        <el-descriptions-item label="座位">
          {{ selected?.seatCode }}（{{ selected?.seatNo }}）
        </el-descriptions-item>
        <el-descriptions-item label="日期">{{
          query.date
        }}</el-descriptions-item>
        <el-descriptions-item label="开放时间">
          {{ openHoursText }}
        </el-descriptions-item>
      </el-descriptions>
      <el-input
        v-model="remark"
        class="mt-4"
        type="textarea"
        :rows="2"
        placeholder="备注（选填）"
      />
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button
          v-perms="'reservation:create'"
          type="primary"
          :loading="submitting"
          @click="onSubmit"
        >
          {{ selectedOccupied ? "加入候补" : "确认预约" }}
        </el-button>
      </template>
    </el-dialog>
  </el-card>
</template>

<style scoped>
.seat-grid-wrap {
  overflow-x: auto;
}
.seat-grid {
  display: grid;
  gap: 8px;
  width: max-content;
}
.seat-corner,
.seat-head {
  height: 28px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  color: #909399;
}
.seat {
  height: 62px;
  border-radius: 6px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  border: 1px solid transparent;
  user-select: none;
}
.seat-no {
  font-weight: 600;
}
.seat-sub {
  font-size: 11px;
  opacity: 0.8;
}
.seat-free {
  background: #ecf5ff;
  border-color: #b3d8ff;
  color: #409eff;
  cursor: pointer;
}
.seat-free:hover {
  background: #409eff;
  color: #fff;
}
.seat-occupied {
  background: #fef0f0;
  border-color: #fbc4c4;
  color: #f56c6c;
}
.seat-repair {
  background: #fdf6ec;
  border-color: #f5dab1;
  color: #e6a23c;
}
.seat-disabled,
.seat-empty,
.seat-closed {
  background: #f4f4f5;
  border-color: #e9e9eb;
  color: #c0c4cc;
}
.seat-closed {
  cursor: not-allowed;
  background: repeating-linear-gradient(
    45deg,
    #f4f4f5,
    #f4f4f5 6px,
    #ebebef 6px,
    #ebebef 12px
  );
}
.legend {
  display: inline-block;
  width: 14px;
  height: 14px;
  border-radius: 3px;
  vertical-align: -2px;
  margin-right: 4px;
  border: 1px solid transparent;
}
</style>
