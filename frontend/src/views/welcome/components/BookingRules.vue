<script setup lang="ts">
import { onActivated, onMounted, ref } from "vue";
import Calendar from "~icons/ri/calendar-check-line";
import Clock from "~icons/ri/time-line";
import Queue from "~icons/ri/group-line";
import Shield from "~icons/ri/shield-check-line";
import { getOperationRules } from "@/api/operations";

const rules = ref<Record<string, number>>();
const loading = ref(false);

async function loadRules() {
  if (loading.value) return;
  loading.value = true;
  try {
    const res = await getOperationRules(true);
    rules.value = res.code === 200 ? res.data : undefined;
  } catch {
    rules.value = undefined;
  } finally {
    loading.value = false;
  }
}

onMounted(loadRules);
onActivated(loadRules);
</script>

<template>
  <el-card shadow="never" class="mb-4">
    <div class="heading">
      <h2>预约规则说明</h2>
      <el-button v-if="!rules && !loading" link type="primary" @click="loadRules">
        加载失败，点击重试
      </el-button>
    </div>
    <el-skeleton v-if="!rules && loading" :rows="2" animated />
    <div v-else class="rules">
      <section>
        <h3><Calendar />选座与取消</h3>
        <p>每人同时只能有一笔有效预约，跨日期也适用。开放时间以楼栋当日安排为准。签到前可取消，使用完毕请签退释放座位。</p>
      </section>
      <section>
        <h3><Clock />签到与暂离</h3>
        <p v-if="rules">
          预约成功后 <strong>{{ rules.checkinMinutes }} 分钟</strong>内扫码签到，也可请图书管理员代签。提前预约同样从创建时计时。暂离须在
          <strong>{{ rules.leaveMinutes }} 分钟</strong>内返回，逾期释放座位。
        </p>
        <p v-else>签到从预约成功时开始计时，提前预约也适用。请重试加载签到与暂离时限。</p>
      </section>
      <section>
        <h3><Queue />候补顺序</h3>
        <p>单座和全局候补按入队顺序匹配。分配成功后自动预约并发送通知，其他候补随即取消。请留意签到时间。</p>
      </section>
      <section>
        <h3><Shield />违约与信誉</h3>
        <p v-if="rules">
          超时未签到记为违约，扣 <strong>{{ rules.penalty }} 分</strong>。扣分后信誉低于
          <strong>{{ rules.blacklistThreshold }} 分</strong>，将限制预约和候补
          <strong>{{ rules.blacklistDays }} 天</strong>。有异议可在“我的违约”中申诉。
        </p>
        <p v-else>超时未签到会扣除信誉分，可能限制预约和候补。有异议可在“我的违约”中申诉。</p>
      </section>
    </div>
  </el-card>
</template>

<style scoped>
.heading, h3 {
  display: flex;
  align-items: center;
}
.heading {
  justify-content: space-between;
  margin-bottom: 14px;
}
h2, h3 {
  color: var(--el-text-color-primary);
  font-weight: 600;
}
h2 { font-size: 16px; }
h3 { gap: 7px; font-size: 14px; }
h3 svg, strong { color: var(--el-color-primary); }
h3 svg { font-size: 18px; }
.rules {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 20px;
}
p {
  margin: 6px 0 0;
  font-size: 14px;
  line-height: 1.75;
  color: var(--el-text-color-regular);
}
strong { white-space: nowrap; }
@media (max-width: 1200px) {
  .rules { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
@media (max-width: 680px) {
  .rules { grid-template-columns: 1fr; gap: 14px; }
}
</style>
