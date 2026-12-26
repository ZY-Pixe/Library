import { reactive, ref } from "vue";
import { ElMessage } from "element-plus";
import {
  getReservationRecords,
  type ReservationCategory,
  type ReservationVO
} from "@/api/reservation";

export function useRecords(scope: () => "mine" | "all") {
  const activeTab = ref<ReservationCategory>("ALL");
  const query = reactive({ pageNum: 1, pageSize: 10, reserveDate: "", userId: undefined as number | undefined });
  const loading = ref(false);
  const total = ref(0);
  const rows = ref<ReservationVO[]>([]);
  let latest = 0;

  async function getList() {
    const request = ++latest;
    loading.value = true;
    try {
      const res = await getReservationRecords({
        ...query,
        category: activeTab.value,
        reserveDate: query.reserveDate || undefined
      }, scope());
      if (request !== latest) return;
      if (res.code !== 200) {
        ElMessage.error(res.message);
        return;
      }
      total.value = res.data.total;
      if (query.pageNum > 1 && !res.data.records.length) {
        query.pageNum = Math.max(1, Math.ceil(total.value / query.pageSize));
        await getList();
        return;
      }
      rows.value = res.data.records;
    } catch {
      if (request === latest) ElMessage.error("加载预约记录失败，请稍后重试");
    } finally {
      if (request === latest) loading.value = false;
    }
  }

  function search() {
    query.pageNum = 1;
    rows.value = [];
    total.value = 0;
    getList();
  }

  function changePage(page: number) {
    query.pageNum = page;
    getList();
  }

  return { activeTab, query, loading, total, rows, getList, search, changePage };
}
