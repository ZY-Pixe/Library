<script setup lang="ts">
import { computed, onActivated, onBeforeUnmount, onMounted, ref, watch } from "vue";
import { ElMessage, ElMessageBox } from "element-plus";
import { useRoute } from "vue-router";
import QRCode from "qrcode";
import { hasPerms } from "@/utils/auth";
import { useUserStoreHook } from "@/store/modules/user";
import { actOperations, getOperationRules, listOperations } from "@/api/operations";
import { http } from "@/utils/http";
import { getMyActiveReservation, type ReservationVO } from "@/api/reservation";

const can = (permission:string) => hasPerms(permission);
const canHandle = computed(() => useUserStoreHook().roles.includes("librarian"));
const myActive = ref<ReservationVO | null>(null);
const activeLoaded = ref(false);
const submitting = ref(false);
let activeRequest = 0;
let listRequest = 0;
async function refreshMyActive() {
  if (!can("reservation:create")) return;
  const request = ++activeRequest;
  try {
    const res=await getMyActiveReservation();
    if (request !== activeRequest) return;
    myActive.value=res.code === 200 ? res.data : null;
    activeLoaded.value=res.code === 200;
  } catch { if (request === activeRequest) activeLoaded.value=false; }
}
const groups = computed(() => [
  {label:"座位与预约", items:[["board","实时座位"],["waitlist","我的候补"],["qr","座位二维码","ops:qr"]]},
  {label:"个人服务", items:[["notices","通知中心"],["my-reputation","我的信誉"],["violations","我的违约"]]},
  {label:"申报与处理", items:[["appeals",can("ops:appeals")?"违约申诉审核":"我的申诉"],["repairs",can("ops:repairs")?"维修申报处理":"维修申报"]]},
  {label:"运营管理", items:[["reports","统计报表","ops:reports"],["reputation","信誉管理","ops:reputation"],["announcements","公告管理","engagement:publish"]]},
  {label:"系统配置", items:[["calendar","开放日历","ops:calendar"],["rules","预约规则","ops:rules"],["audit","操作审计","ops:audit"]]}
].map(group=>({...group,items:group.items.filter(item=>!item[2] || can(item[2]))})).filter(group=>group.items.length));
const route = useRoute();
const active = ref(route.query.tab === "notices" || route.query.tab === "waitlist" ? route.query.tab : "board");
watch(() => route.query.tab, tab => {
  if (tab === "notices" || tab === "waitlist") { active.value = tab; load(); }
});
const rows = ref<Record<string, any>[]>([]);
const loading = ref(false), dialog = ref(false);
const action = ref(""), form = ref<Record<string, any>>({});
const qrImage = ref(""), qrToken = ref("");
const buildings = ref<Record<string, any>[]>([]);
const repairReservations = ref<Record<string, any>[]>([]);
const appealReservations = ref<Record<string, any>[]>([]);
type Field = [string, string, string?];
const fields: Record<string, Field[]> = {
  qr: [["seatId","座位 ID","number"]],
  appeal: [["reservationId","违约历史记录","violation"],["reason","申诉原因","textarea"]],
  repair: [["reservationId","我的预约座位","reservation"],["description","故障描述","textarea"]],
  decide: [["id","申诉 ID","number"],["result","审核结果","result"],["decision","审核说明","textarea"]],
  "resolve-repair": [["id","申报 ID","number"],["resolution","处理说明","textarea"],["seatStatus","座位状态 1可用 2维修 3停用","number"]],
  reputation: [["userId","用户 ID","number"],["score","信誉分","number"],["reason","调整原因"]],
  calendar: [["buildingId","楼栋","building"],["date","日期","date"],["closed","闭馆","boolean"],["openTime","开放时间","time"],["closeTime","关闭时间","time"],["reason","原因"]],
  "delete-calendar": [["buildingId","楼栋","building"],["date","日期","date"]],
  "wait-global": [["date","候补日期","date"]],
  rules: [["checkinMinutes","签到期限","number"],["penalty","违约扣分","number"],["blacklistThreshold","黑名单阈值","number"],["blacklistDays","黑名单天数","number"],["leaveMinutes","暂离期限","number"]],
  announcement: [["id","公告 ID","number"],["withdraw","撤回","boolean"],["title","标题"],["content","内容","textarea"]]
};
const actions: Record<string, [string,string][]> = {
  waitlist: [["wait-global","加入全局候补"]],
  qr: [["qr","生成二维码"]], violations: [["appeal","提交申诉"]],
  repairs: [["repair","提交维修申报"]],
  appeals: [],
  reputation: [["reputation","调整信誉"]], calendar: [["calendar","设置开放时间"],["delete-calendar","删除例外"]],
  rules: [["rules","修改规则"]], announcements: [["announcement","编辑或撤回"]]
};
async function load(silent = false) {
  const request = ++listRequest;
  const tab = active.value;
  if (!silent) { loading.value=true; rows.value=[]; }
  try {
    if (tab === "qr") return;
    let data: Record<string, any>[];
    if (tab === "notices") { const r:any=await http.get("/api/engagement/notices"); data=r.data ?? []; }
    else if (tab === "my-reputation") { const r:any=await http.get("/api/engagement/reputation"); data=[r.data]; }
    else if (tab === "rules") { const r=await getOperationRules(); data=[r.data]; }
    else if (tab === "announcements") { const r:any=await http.get("/api/engagement/announcements"); data=r.data ?? []; }
    else {
      const r=await listOperations(tab);
      if (r.code!==200) { if (!silent) ElMessage.error(r.message); return; }
      data=r.data;
    }
    if (request === listRequest && tab === active.value) rows.value=data;
  } catch { if (!silent) ElMessage.error("加载失败"); }
  finally { if (request === listRequest) loading.value=false; }
}
async function open(key:string, row?:Record<string,any>) {
  if (key === "wait-global") {
    await refreshMyActive();
    if (!activeLoaded.value) { ElMessage.warning("无法确认当前预约状态，请刷新后重试"); return; }
    if (myActive.value) { ElMessage.warning("已有有效预约，请先取消或签退"); return; }
  }
  action.value=key; form.value=row ? {...row} : {};
  if (key === "wait-global" && typeof route.query.date === "string") form.value.date=route.query.date;
  if(key==="appeal") {
    try {
      const r=await listOperations("violations");
      if (r.code !== 200) { ElMessage.error(r.message); return; }
      appealReservations.value=r.data.filter(item=>!item.appealId);
      if(!appealReservations.value.length) { ElMessage.info("暂无可申诉的违约记录"); return; }
      const selected=appealReservations.value.find(item=>item.reservationId===row?.reservationId);
      form.value={reservationId:(selected ?? appealReservations.value[0]).reservationId,reason:""};
    } catch { ElMessage.error("违约历史加载失败"); return; }
  }
  if(key==="repair") {
    try {
      const r=await listOperations("repair-reservations");
      if (r.code !== 200) { ElMessage.error(r.message); return; }
      repairReservations.value=r.data;
      if(!r.data.length) { ElMessage.warning("暂无可用于申报的预约记录"); return; }
      form.value={reservationId:r.data[0].reservationId};
    } catch { ElMessage.error("预约记录加载失败"); return; }
  }
  if(key==="rules") form.value={...rows.value[0]};
  if(key.includes("calendar")) {
    try { const r=await listOperations("buildings"); buildings.value=r.data; }
    catch { ElMessage.error("楼栋加载失败"); return; }
  }
  dialog.value=true;
}
function reservationLabel(r:Record<string,any>) {
  const period=({morning:"上午",afternoon:"下午",evening:"晚上"} as Record<string,string>)[r.period] ?? r.period;
  return `${r.buildingName} / ${r.floorName} / ${r.areaName} / ${r.seatCode} · ${r.reserveDate} ${period}${r.status===1?"（当前预约）":""}`;
}
function violationLabel(r:Record<string,any>) {
  const period=({morning:"上午",afternoon:"下午",evening:"晚上"} as Record<string,string>)[r.period] ?? r.period;
  return `${r.reserveDate} · ${period} · ${r.seatCode} · 预约 #${r.reservationId}`;
}
async function submit() {
  if (submitting.value) return;
  submitting.value = true;
  try { await submitAction(); }
  finally { submitting.value = false; }
}
async function submitAction() {
  if (action.value === "wait-global") {
    await refreshMyActive();
    if (!activeLoaded.value || myActive.value) {
      ElMessage.warning(myActive.value ? "已有有效预约，请先取消或签退" : "无法确认当前预约状态，请刷新后重试");
      return;
    }
  }
  try {
    const r=await actOperations(action.value,form.value);
    if (r.code !== 200 || (action.value === "wait-global" && r.data?.status === "cancelled")) {
      ElMessage.warning(r.code !== 200 ? r.message : "候补已取消，请查看通知");
      if (action.value === "wait-global") await Promise.all([refreshMyActive(), load()]);
      return;
    }
    if(action.value==="qr") { qrToken.value=r.data.token; qrImage.value=await QRCode.toDataURL(qrToken.value,{width:240}); }
    dialog.value=false;
    ElMessage.success(action.value === "wait-global"
      ? (r.data?.status === "claimed" ? "已自动预约座位" : "已加入全局候补") : "操作成功");
    await refreshMyActive();
    await load();
  } catch { ElMessage.error("操作失败"); }
}
async function quick(key:string,row:Record<string,any>) {
  if(key==="read") {
    try { await http.post(`/api/engagement/notices/${row.id}/read`); await load(); }
    catch { ElMessage.error("操作失败"); }
    return;
  }
  if(key!=="unwait") { await open(key,row); return; }
  if (submitting.value) return;
  submitting.value = true;
  try {
    const r=await actOperations(key,{id:row.id});
    if (r.code !== 200) ElMessage.warning(r.message);
  } catch { ElMessage.error("操作失败"); }
  finally {
    await Promise.all([load(), refreshMyActive()]);
    submitting.value = false;
  }
}
function exportCsv() {
  if(!rows.value.length) return;
  const keys=Object.keys(rows.value[0]);
  const esc=(v:unknown) => { let s=String(v??""); if(/^[=+\-@\t\r]/.test(s)) s="'"+s; return '"'+s.replaceAll('"','""')+'"'; };
  const csv="\uFEFF"+[keys.map(esc).join(","),...rows.value.map(r=>keys.map(k=>esc(r[k])).join(","))].join("\r\n");
  const url=URL.createObjectURL(new Blob([csv],{type:"text/csv;charset=utf-8"}));
  const a=document.createElement("a"); a.href=url; a.download="预约统计.csv"; a.click(); URL.revokeObjectURL(url);
}
function displayValue(key: string, value: unknown) {
  if (key === "status" && active.value === "waitlist")
    return ({ waiting: "候补中", notified: "候补中", claimed: "已自动预约", cancelled: "已取消", expired: "已超时" } as Record<string,string>)[String(value)] ?? value;
  if (key === "period" && value === "allday") return "全天";
  return value;
}
const labels:Record<string,string>={requestedSeat:"候补范围",assignedSeat:"分配座位",reservationId:"预约 ID",id:"ID",seatId:"座位 ID",seatCode:"座位",buildingName:"楼栋",floorName:"楼层",areaName:"区域",status:"状态",checkedInAt:"签到时间",userId:"用户 ID",username:"账号",reserveDate:"预约日期",period:"时段",reason:"原因",decision:"审核说明",description:"描述",resolution:"处理说明",createdAt:"创建时间",score:"信誉分",blacklistedUntil:"黑名单截止",date:"日期",total:"预约数",violations:"违约数",checkins:"签到数",completed:"完成数",openDate:"日期",closed:"闭馆",openTime:"开放时间",closeTime:"关闭时间",action:"操作",detail:"详情",title:"标题",content:"内容",publishedAt:"发布时间",checkinMinutes:"签到分钟",penalty:"扣分",blacklistThreshold:"黑名单阈值",blacklistDays:"黑名单天数",leaveMinutes:"暂离分钟"};
const columns=computed(()=>active.value === "waitlist"
  ? ["requestedSeat","assignedSeat","reserveDate","status"]
  : rows.value.length ? Object.keys(rows.value[0]).filter(k=>k!=="buildingId" &&
  !(active.value==="violations" && ["appealId","appealStatus","status"].includes(k))) : []);
let poll: number;
onMounted(() => {
  load();
  refreshMyActive();
  poll=window.setInterval(() => {
    if(active.value==="board" && !loading.value) load();
    if (active.value==="waitlist" && !loading.value && !submitting.value) {
      refreshMyActive();
      load(true);
    }
  },30000);
});
onActivated(refreshMyActive);
onBeforeUnmount(() => window.clearInterval(poll));
</script>
<template>
  <el-card shadow="never">
    <template #header>座位服务中心</template>
    <div class="service-layout">
    <el-menu :default-active="active" class="service-menu" @select="(key:string) => { active=key; load(); }">
      <el-menu-item-group v-for="group in groups" :key="group.label" :title="group.label">
        <el-menu-item v-for="[key,label] in group.items" :key="key" :index="key">{{ label }}</el-menu-item>
      </el-menu-item-group>
    </el-menu>
    <div class="service-content">
    <h3 class="mb-4">{{ groups.flatMap(g=>g.items).find(item=>item[0]===active)?.[1] }}</h3>
    <el-alert v-if="active==='waitlist' && myActive" class="mb-3" type="warning" :closable="false"
      title="你已有有效预约，请先取消或签退后再加入候补。" />
    <div class="mb-4 flex flex-wrap gap-2">
      <el-button @click="load()">刷新</el-button>
      <template v-for="[key,label] in actions[active] ?? []" :key="key">
        <el-button v-if="key !== 'wait-global' || (can('reservation:create') && activeLoaded && !myActive)"
          type="primary" @click="open(key)">{{ label }}</el-button>
      </template>
      <el-button v-if="active==='reports'" @click="exportCsv">导出 CSV</el-button>
    </div>
    <div v-if="active==='qr' && qrImage"><img :src="qrImage" alt="座位二维码"/><div>签到码 {{ qrToken }}</div><a :href="qrImage" download="seat-qr.png">下载二维码</a></div>
    <el-table v-if="active!=='qr'" v-loading="loading" :data="rows" border>
      <el-table-column v-for="key in columns" :key="key" :prop="key" :label="labels[key] ?? key" min-width="115" show-overflow-tooltip>
        <template #default="{ row }">{{ displayValue(key, row[key]) }}</template>
      </el-table-column>
      <el-table-column v-if="['notices','waitlist','violations','appeals','repairs','reputation','calendar','announcements'].includes(active)" label="操作" width="145" fixed="right">
        <template #default="{row}">
          <el-button v-if="active==='notices' && !row.readAt" link @click="quick('read',row)">标为已读</el-button>
          <el-button v-if="active==='waitlist' && ['waiting','notified'].includes(row.status)" link :disabled="submitting" @click="quick('unwait',row)">取消候补</el-button>
          <el-button v-if="active==='violations' && !row.appealId" link @click="quick('appeal',row)">申诉</el-button>
          <el-tag v-if="active==='violations' && row.appealId" type="info">已申诉</el-tag>
          <el-button v-if="active==='appeals' && canHandle && can('ops:appeals') && row.status==='open'" link @click="quick('decide',row)">审核</el-button>
          <el-button v-if="active==='repairs' && canHandle && can('ops:repairs') && row.status==='open'" link @click="quick('resolve-repair',row)">处理</el-button>
          <el-button v-if="active==='reputation'" link @click="quick('reputation',row)">调整</el-button>
          <el-button v-if="active==='calendar'" link @click="quick('delete-calendar',{buildingId:row.buildingId,date:row.openDate})">删除</el-button>
          <el-button v-if="active==='announcements'" link @click="quick('announcement',row)">编辑 / 撤回</el-button>
        </template>
      </el-table-column>
    </el-table>
    </div>
    </div>
    <el-dialog v-model="dialog" title="操作详情" width="500px">
      <el-form label-width="125px">
        <template v-for="[key,label,type] in fields[action] ?? []" :key="key">
          <el-form-item v-if="!(action==='calendar' && form.closed && ['openTime','closeTime'].includes(key)) && !(action==='announcement' && form.withdraw && ['title','content'].includes(key))" :label="label">
            <el-input-number v-if="type==='number'" v-model="form[key]" :min="0"/>
            <el-date-picker v-else-if="type==='date'" v-model="form[key]" type="date" value-format="YYYY-MM-DD"/>
            <el-time-picker v-else-if="type==='time'" v-model="form[key]" value-format="HH:mm:ss"/>
            <el-switch v-else-if="type==='boolean'" v-model="form[key]"/>
            <el-select v-else-if="type==='building'" v-model="form[key]"><el-option v-for="b in buildings" :key="b.id" :label="b.name" :value="b.id"/></el-select>
            <el-select v-else-if="type==='reservation'" v-model="form[key]" filterable placeholder="选择自己的预约记录">
              <el-option v-for="r in repairReservations" :key="r.reservationId" :label="reservationLabel(r)" :value="r.reservationId"/>
            </el-select>
            <el-select v-else-if="type==='violation'" v-model="form[key]" filterable placeholder="选择本人违约历史">
              <el-option v-for="r in appealReservations" :key="r.reservationId" :label="violationLabel(r)" :value="r.reservationId"/>
            </el-select>
            <el-select v-else-if="type==='result'" v-model="form[key]"><el-option label="通过" value="approved"/><el-option label="驳回" value="rejected"/></el-select>
            <el-input v-else v-model="form[key]" :type="type==='textarea'?'textarea':'text'"/>
          </el-form-item>
        </template>
      </el-form>
      <template #footer><el-button @click="dialog=false">取消</el-button><el-button type="primary" :loading="submitting" @click="submit">确认</el-button></template>
    </el-dialog>
  </el-card>
</template>
<style scoped>
.service-layout { display:flex; gap:24px; align-items:flex-start; }
.service-menu { width:180px; flex-shrink:0; border-right:1px solid var(--el-border-color-light); }
.service-menu :deep(.el-menu-item) { height:38px; line-height:38px; }
.service-content { flex:1; min-width:0; }
@media (max-width:800px) {
  .service-layout { flex-direction:column; gap:12px; }
  .service-menu { width:100%; max-height:230px; overflow:auto; }
  .service-content { width:100%; }
}
</style>
