<script setup lang="ts">
import { onMounted, reactive, ref } from "vue";
import { ElMessage } from "element-plus";
import { getOperationLogs, type UserOperationLog } from "@/api/user-admin";

defineOptions({ name: "AdminOperationLog" });

const loading = ref(false);
const rows = ref<UserOperationLog[]>([]);
const total = ref(0);
const query = reactive({ pageNum: 1, pageSize: 10 });

async function getList() {
  loading.value = true;
  try {
    const res = await getOperationLogs(query);
    if (res.code === 200) {
      rows.value = res.data.records;
      total.value = res.data.total;
    } else {
      ElMessage.error(res.message);
    }
  } catch {
    ElMessage.error("加载操作日志失败，请确认后端服务已启动");
  } finally {
    loading.value = false;
  }
}

function onSizeChange(size: number) {
  query.pageSize = size;
  query.pageNum = 1;
  getList();
}

function onCurrentChange(page: number) {
  query.pageNum = page;
  getList();
}

onMounted(getList);
</script>

<template>
  <el-card shadow="never">
    <el-alert
      class="mb-4"
      type="info"
      show-icon
      :closable="false"
      title="用户操作日志为审计记录，只增不改不删。本页面仅提供查询，无法修改或删除。"
    />

    <el-table v-loading="loading" :data="rows" border row-key="id">
      <el-table-column prop="id" label="ID" width="90" />
      <el-table-column
        prop="operateTime"
        label="操作时间"
        min-width="220"
        show-overflow-tooltip
      />
      <el-table-column
        prop="operation"
        label="具体操作"
        min-width="560"
        show-overflow-tooltip
      />
    </el-table>

    <div class="mt-4 flex justify-end">
      <el-pagination
        background
        layout="total, sizes, prev, pager, next, jumper"
        :current-page="query.pageNum"
        :page-size="query.pageSize"
        :page-sizes="[10, 20, 50, 100]"
        :total="total"
        @size-change="onSizeChange"
        @current-change="onCurrentChange"
      />
    </div>
  </el-card>
</template>
