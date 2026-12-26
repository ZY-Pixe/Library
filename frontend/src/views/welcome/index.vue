<script setup lang="ts">
import { computed, onMounted, ref } from "vue";
import { ElMessage } from "element-plus";
import ReCol from "@/components/ReCol";
import { ReNormalCountTo } from "@/components/ReCountTo";
import BookingRules from "./components/BookingRules.vue";
import ChartSeatDistribution from "./components/charts/ChartSeatDistribution.vue";
import { getStatisticsOverview, type Statistics } from "@/api/booking";
import { http } from "@/utils/http";

import OfficeBuilding from "~icons/ri/building-line";
import Layers from "~icons/ri/stack-line";
import LayoutGrid from "~icons/ri/grid-line";
import Seat from "~icons/ri/armchair-line";

defineOptions({
  name: "Welcome"
});

const loading = ref(false);
const stats = ref<Statistics | null>(null);
const announcements = ref<any[]>([]);

/** 各楼栋座位分布 */
const buildingNames = computed(() =>
  (stats.value?.buildingStats ?? []).map(i => i.buildingName)
);
const buildingTotals = computed(() =>
  (stats.value?.buildingStats ?? []).map(i => i.seatCount)
);
const buildingAvailables = computed(() =>
  (stats.value?.buildingStats ?? []).map(i => i.availableCount)
);

/** 顶部统计卡片 */
const cards = computed(() => {
  const s = stats.value;
  return [
    {
      key: "building",
      name: "楼栋总数",
      value: s?.buildingCount ?? 0,
      icon: OfficeBuilding,
      bgColor: "#effaff",
      color: "#41b6ff"
    },
    {
      key: "floor",
      name: "楼层总数",
      value: s?.floorCount ?? 0,
      icon: Layers,
      bgColor: "#fff5f4",
      color: "#e85f33"
    },
    {
      key: "area",
      name: "区域总数",
      value: s?.areaCount ?? 0,
      icon: LayoutGrid,
      bgColor: "#eff8f4",
      color: "#26ce83"
    },
    {
      key: "seat",
      name: "座位总数",
      value: s?.seatCount ?? 0,
      icon: Seat,
      bgColor: "#f6f4fe",
      color: "#7846e5"
    }
  ];
});

/** 座位状态分布 */
const seatStatus = computed(() => {
  const s = stats.value;
  return [
    { name: "可用", value: s?.availableCount ?? 0, color: "#26ce83" },
    { name: "维修中", value: s?.repairingCount ?? 0, color: "#e6a23c" },
    { name: "已停用", value: s?.disabledCount ?? 0, color: "#909399" }
  ];
});

const totalStatus = computed(() =>
  seatStatus.value.reduce((sum, i) => sum + i.value, 0)
);

async function getOverview() {
  loading.value = true;
  try {
    const res = await getStatisticsOverview();
    if (res.code === 200) {
      stats.value = res.data;
    } else {
      ElMessage.error(res.message);
    }
  } catch (error) {
    ElMessage.error("统计数据加载失败，请确认后端服务已启动");
  } finally {
    loading.value = false;
  }
}

onMounted(getOverview);
onMounted(async () => {
  try {
    const res: any = await http.get("/api/engagement/announcements", {}, { skipErrorPage: true });
    announcements.value = res?.data ?? [];
  } catch { announcements.value = []; }
});
</script>

<template>
  <div v-loading="loading">
    <BookingRules />
    <el-card v-if="announcements.length" shadow="never" class="mb-4">
      <template #header>系统公告</template>
      <el-timeline><el-timeline-item v-for="item in announcements" :key="item.id" :timestamp="item.publishedAt"><b>{{ item.title }}</b><div>{{ item.content }}</div></el-timeline-item></el-timeline>
    </el-card>
    <!-- 顶部统计卡片 -->
    <el-row :gutter="24" justify="space-around">
      <re-col
        v-for="(item, index) in cards"
        :key="item.key"
        v-motion
        class="mb-4.5"
        :value="6"
        :md="12"
        :sm="12"
        :xs="24"
        :initial="{ opacity: 0, y: 100 }"
        :enter="{
          opacity: 1,
          y: 0,
          transition: { delay: 80 * (index + 1) }
        }"
      >
        <el-card shadow="never">
          <div class="flex justify-between">
            <span class="text-md font-medium">{{ item.name }}</span>
            <div
              class="size-8 flex-c rounded-md"
              :style="{ backgroundColor: item.bgColor }"
            >
              <IconifyIconOffline
                :icon="item.icon"
                :color="item.color"
                width="18"
                height="18"
              />
            </div>
          </div>
          <div class="mt-3">
            <ReNormalCountTo
              :duration="1600"
              :fontSize="'1.6em'"
              :startVal="0"
              :endVal="item.value"
            />
          </div>
        </el-card>
      </re-col>
    </el-row>

    <el-row :gutter="24" justify="space-around">
      <!-- 楼栋座位分布 -->
      <re-col
        v-motion
        class="mb-4.5"
        :value="16"
        :xs="24"
        :initial="{ opacity: 0, y: 100 }"
        :enter="{ opacity: 1, y: 0, transition: { delay: 400 } }"
      >
        <el-card shadow="never">
          <div class="flex justify-between">
            <span class="text-md font-medium">各楼栋座位分布</span>
          </div>
          <div class="mt-3">
            <ChartSeatDistribution
              :names="buildingNames"
              :totals="buildingTotals"
              :availables="buildingAvailables"
            />
          </div>
        </el-card>
      </re-col>

      <!-- 座位状态 -->
      <re-col
        v-motion
        class="mb-4.5"
        :value="8"
        :xs="24"
        :initial="{ opacity: 0, y: 100 }"
        :enter="{ opacity: 1, y: 0, transition: { delay: 480 } }"
      >
        <el-card shadow="never">
          <div class="flex justify-between">
            <span class="text-md font-medium">座位状态</span>
          </div>
          <el-scrollbar max-height="300" class="mt-3">
            <div
              v-for="item in seatStatus"
              :key="item.name"
              class="flex-bc mb-4"
            >
              <div class="flex items-center">
                <span
                  class="size-2.5 rounded-full mr-2"
                  :style="{ backgroundColor: item.color }"
                />
                <span class="text-text_color_regular text-sm">
                  {{ item.name }}
                </span>
              </div>
              <span class="font-medium">{{ item.value }}</span>
            </div>
          </el-scrollbar>
          <el-divider class="my-2!" />
          <div class="flex-bc">
            <span class="text-text_color_regular text-sm">座位使用率</span>
            <span class="font-medium text-green-500">
              {{ stats?.usageRate ?? 0 }}%
            </span>
          </div>
        </el-card>
      </re-col>
    </el-row>

    <!-- 楼栋明细 -->
    <el-row :gutter="24" justify="space-around">
      <re-col
        v-motion
        class="mb-4.5"
        :value="24"
        :xs="24"
        :initial="{ opacity: 0, y: 100 }"
        :enter="{ opacity: 1, y: 0, transition: { delay: 560 } }"
      >
        <el-card shadow="never">
          <div class="flex justify-between">
            <span class="text-md font-medium">楼栋座位明细</span>
            <span class="text-text_color_regular text-sm">
              共 {{ stats?.buildingStats?.length ?? 0 }} 座楼栋 ·
              {{ totalStatus }} 个座位
            </span>
          </div>
          <el-table :data="stats?.buildingStats ?? []" class="mt-3" border>
            <el-table-column
              prop="buildingName"
              label="楼栋名称"
              min-width="160"
            />
            <el-table-column prop="seatCount" label="座位总数" width="120" />
            <el-table-column
              prop="availableCount"
              label="可用座位"
              width="120"
            />
            <el-table-column label="使用率" min-width="160">
              <template #default="{ row }">
                <el-progress
                  :percentage="
                    row.seatCount
                      ? Math.round((row.availableCount / row.seatCount) * 100)
                      : 0
                  "
                  :stroke-width="14"
                  striped
                />
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </re-col>
    </el-row>
  </div>
</template>

<style lang="scss" scoped>
:deep(.el-card) {
  --el-card-border-color: none;

  /* 隐藏 el-scrollbar 滚动条 */
  .el-scrollbar__bar {
    display: none;
  }
}
</style>
