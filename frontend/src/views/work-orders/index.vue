<script setup lang="ts">
import { computed, onMounted, ref } from "vue";
import { ElMessage } from "element-plus";
import { http } from "@/utils/http";
import { actOperations } from "@/api/operations";
import { useUserStoreHook } from "@/store/modules/user";

const supervisor=computed(()=>useUserStoreHook().roles.includes("super_admin"));
const scope=ref("inbox"), kind=ref(""), rows=ref<any[]>([]), reports=ref<any[]>([]);
const events=ref<any[]>([]), detail=ref<any>(), visible=ref(false), busy=ref(false);
const page=ref(1), total=ref(0), size=20;
const action=ref(""), dialog=ref(false), content=ref(""), result=ref("approved"), reportId=ref(0);
const kindNames:Record<string,string>={message:"留言",repair:"维修",appeal:"违约申诉"};
const statusNames:Record<string,string>={open:"待受理",processing:"处理中",resolved:"已完成",approved:"已通过",rejected:"已驳回"};
const actionNames:Record<string,string>={claim:"受理",progress:"进度更新",finish:"处理完成",report:"向上汇报",response:"主管回复"};
const filtered=computed(()=>rows.value);
function checked(r:any) { if(r.code!==200) throw new Error(r.message || "操作失败"); return r.data; }
function error(e:unknown) { ElMessage.error(e instanceof Error ? e.message : "操作失败"); }
async function load() {
  busy.value=true;
  try {
    const params={page:page.value,size,scope:supervisor.value?"all":scope.value,kind:kind.value || undefined};
    const data=checked(await http.get(scope.value==="reports"?"/api/work-orders/reports":"/api/work-orders",{params}));
    if(scope.value==="reports") reports.value=data.rows ?? [];
    else rows.value=data.rows ?? [];
    total.value=data.total ?? 0;
  } catch(e) { error(e); } finally { busy.value=false; }
}
function changeScope() { page.value=1; kind.value=""; load(); }
async function show(row:any) {
  detail.value=row; events.value=[]; visible.value=true;
  try { events.value=checked(await http.get(`/api/work-orders/${row.kind}/${row.id}/events`)) ?? []; }
  catch(e) { error(e); }
}
async function claim(row:any) {
  try { checked(await http.post(`/api/work-orders/${row.kind}/${row.id}/claim`)); ElMessage.success("已受理"); await load(); }
  catch(e) { error(e); }
}
function open(key:string,row:any) {
  action.value=key; detail.value=row; content.value=""; result.value="approved"; reportId.value=row.id; dialog.value=true;
}
async function submit() {
  if(!content.value.trim()) { ElMessage.warning("请填写内容"); return; }
  const row=detail.value;
  try {
    if(action.value==="response") checked(await http.post(`/api/work-orders/reports/${reportId.value}/response`,{data:{content:content.value}}));
    else if(action.value==="progress" || action.value==="report")
      checked(await http.post(`/api/work-orders/${row.kind}/${row.id}/${action.value}`,{data:{content:content.value}}));
    else if(row.kind==="message") checked(await http.post(`/api/engagement/messages/${row.id}/reply`,{data:{reply:content.value}}));
    else if(row.kind==="repair") checked(await actOperations("resolve-repair",{id:row.id,resolution:content.value}));
    else checked(await actOperations("decide",{id:row.id,result:result.value,decision:content.value}));
    dialog.value=false; ElMessage.success("操作成功"); await load();
  } catch(e) { error(e); }
}
onMounted(()=>{ if(supervisor.value) scope.value="all"; load(); });
</script>

<template>
  <el-card shadow="never" v-loading="busy">
    <template #header><strong>{{ supervisor ? "诉求监督工作台" : "诉求处理工作台" }}</strong></template>
    <el-tabs v-model="scope" @tab-change="changeScope">
      <el-tab-pane v-if="!supervisor" label="待办与处理中" name="inbox"/>
      <el-tab-pane v-if="!supervisor" label="我的处理历史" name="history"/>
      <el-tab-pane v-if="supervisor" label="全部处理进度" name="all"/>
      <el-tab-pane :label="supervisor?'管理员汇报':'我的汇报'" name="reports"/>
    </el-tabs>
    <template v-if="scope!=='reports'">
      <el-select v-model="kind" clearable placeholder="全部诉求类型" class="mb-4 w-44!" @change="page=1; load()">
        <el-option v-for="(label,key) in kindNames" :key="key" :label="label" :value="key"/>
      </el-select>
      <el-table :data="filtered" border>
        <el-table-column label="类型" width="110"><template #default="{row}">{{ kindNames[row.kind] }}</template></el-table-column>
        <el-table-column prop="title" label="诉求" min-width="150" show-overflow-tooltip/>
        <el-table-column prop="username" label="提交人" width="110"/>
        <el-table-column label="状态" width="110"><template #default="{row}"><el-tag>{{ statusNames[row.status] ?? row.status }}</el-tag></template></el-table-column>
        <el-table-column prop="handlerName" label="处理人" width="110"/>
        <el-table-column prop="createdAt" label="提交时间" width="165"/>
        <el-table-column label="操作" min-width="240" fixed="right">
          <template #default="{row}">
            <el-button link type="primary" @click="show(row)">详情 / 进度</el-button>
            <template v-if="!supervisor && scope==='inbox'">
              <el-button v-if="row.status==='open'" link type="primary" @click="claim(row)">受理</el-button>
              <template v-else-if="row.status==='processing'">
                <el-button link @click="open('progress',row)">更新进度</el-button>
                <el-button link type="primary" @click="open('finish',row)">完成</el-button>
              </template>
            </template>
            <el-button v-if="!supervisor && row.handlerId" link @click="open('report',row)">汇报</el-button>
          </template>
        </el-table-column>
      </el-table>
    </template>
    <el-table v-else :data="reports" border>
      <el-table-column prop="librarian" label="图书管理员" width="120"/>
      <el-table-column label="关联诉求" width="135"><template #default="{row}">{{ kindNames[row.kind] }} #{{ row.itemId }}</template></el-table-column>
      <el-table-column prop="content" label="汇报内容" min-width="200"/>
      <el-table-column prop="createdAt" label="汇报时间" width="165"/>
      <el-table-column prop="response" label="主管回复" min-width="180"/>
      <el-table-column v-if="supervisor" label="操作" width="100"><template #default="{row}"><el-button v-if="!row.response" link @click="open('response',row)">回复</el-button></template></el-table-column>
    </el-table>
    <el-pagination v-model:current-page="page" :page-size="size" :total="total" layout="total, prev, pager, next" class="mt-4" @current-change="load"/>
    <el-drawer v-model="visible" title="诉求详情与处理记录" size="480px">
      <template v-if="detail">
        <h3>{{ detail.title }}</h3><p class="my-3 whitespace-pre-wrap">{{ detail.content }}</p>
        <p>状态 {{ statusNames[detail.status] }} · 处理人 {{ detail.handlerName || "待分配" }}</p>
        <p v-if="detail.outcome" class="mt-3 whitespace-pre-wrap">处理结果 {{ detail.outcome }}</p>
        <el-divider/>
        <el-timeline><el-timeline-item v-for="(e,i) in events" :key="i" :timestamp="e.createdAt">
          {{ actionNames[e.action] ?? e.action }} · {{ e.actor }}<div class="whitespace-pre-wrap">{{ e.note }}</div>
        </el-timeline-item></el-timeline>
        <el-empty v-if="!events.length" description="暂无详细处理记录"/>
      </template>
    </el-drawer>
    <el-dialog v-model="dialog" :title="({progress:'更新处理进度',finish:'完成处理',report:'向超级管理员汇报',response:'回复汇报'} as Record<string,string>)[action]" width="480px">
      <el-select v-if="action==='finish' && detail?.kind==='appeal'" v-model="result" class="mb-3">
        <el-option label="通过" value="approved"/><el-option label="驳回" value="rejected"/>
      </el-select>
      <el-input v-model="content" type="textarea" :rows="5" maxlength="3000" show-word-limit placeholder="填写说明"/>
      <template #footer><el-button @click="dialog=false">取消</el-button><el-button type="primary" @click="submit">确认</el-button></template>
    </el-dialog>
  </el-card>
</template>
