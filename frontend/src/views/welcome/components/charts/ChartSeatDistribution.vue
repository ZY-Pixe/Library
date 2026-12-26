<script setup lang="ts">
import { computed, nextTick, ref, watch } from "vue";
import { useDark, useECharts } from "@pureadmin/utils";
import { type PropType } from "vue";

/**
 * 各楼栋座位分布柱状图。
 */
const props = defineProps({
  /** 楼栋名称列表 */
  names: {
    type: Array as PropType<Array<string>>,
    default: () => []
  },
  /** 各楼栋座位总数 */
  totals: {
    type: Array as PropType<Array<number>>,
    default: () => []
  },
  /** 各楼栋可用座位数 */
  availables: {
    type: Array as PropType<Array<number>>,
    default: () => []
  }
});

const { isDark } = useDark();
const theme = computed(() => (isDark.value ? "dark" : "light"));

const chartRef = ref();
const { setOptions } = useECharts(chartRef, { theme });

const render = async () => {
  await nextTick();
  setOptions({
    container: ".seat-distribution-chart",
    color: ["#41b6ff", "#26ce83"],
    tooltip: {
      trigger: "axis",
      axisPointer: { type: "shadow" }
    },
    legend: {
      data: ["座位总数", "可用座位"],
      right: 0,
      top: 0,
      textStyle: { color: isDark.value ? "#ccc" : "#606266" }
    },
    grid: {
      top: 40,
      left: 10,
      right: 10,
      bottom: 10,
      containLabel: true
    },
    xAxis: {
      type: "category",
      data: props.names,
      axisLine: { lineStyle: { color: isDark.value ? "#414243" : "#e0e6ef" } },
      axisLabel: { color: isDark.value ? "#ccc" : "#606266" }
    },
    yAxis: {
      type: "value",
      minInterval: 1,
      axisLabel: { color: isDark.value ? "#ccc" : "#606266" },
      splitLine: { lineStyle: { color: isDark.value ? "#414243" : "#ebeef5" } }
    },
    series: [
      {
        name: "座位总数",
        type: "bar",
        barWidth: 22,
        itemStyle: { borderRadius: [4, 4, 0, 0] },
        data: props.totals
      },
      {
        name: "可用座位",
        type: "bar",
        barWidth: 22,
        itemStyle: { borderRadius: [4, 4, 0, 0] },
        data: props.availables
      }
    ]
  });
};

watch(() => [props.names, props.totals, props.availables], render, {
  deep: true,
  immediate: true
});
</script>

<template>
  <div ref="chartRef" class="seat-distribution-chart h-75 w-full" />
</template>
