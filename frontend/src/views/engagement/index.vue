<script setup lang="ts">
import { computed, onMounted, reactive, ref } from "vue";
import { ElMessage } from "element-plus";
import { http } from "@/utils/http";
import { hasPerms } from "@/utils/auth";

const staff = computed(() => hasPerms("engagement:messages"));
const canPublish = computed(() => hasPerms("engagement:publish"));
const announcements = ref<any[]>([]);
const messages = ref<any[]>([]);
const category = ref("");
const messageForm = reactive({ recipientRole: "librarian", category: "suggestion", subject: "", content: "" });
const announcementForm = reactive({ title: "", content: "" });
const replyText = ref<Record<number, string>>({});
const checkResult = (result: any) => {
  if (result.code !== 200) throw new Error(result.message || "操作失败");
};
const showError = (error: unknown) => ElMessage.error(error instanceof Error ? error.message : "操作失败");
const load = async () => {
  try {
    const [a, m]: any[] = await Promise.all([
      http.get("/api/engagement/announcements"),
      http.get("/api/engagement/messages", { params: { category: category.value || undefined } })
    ]);
    checkResult(a); checkResult(m);
    announcements.value = a.data ?? [];
    messages.value = m.data ?? [];
  } catch (error) { showError(error); }
};
const submitMessage = async () => {
  try { checkResult(await http.post("/api/engagement/messages", { data: messageForm })); ElMessage.success("已提交"); messageForm.subject = ""; messageForm.content = ""; await load(); }
  catch (error) { showError(error); }
};
const publish = async () => {
  try { checkResult(await http.post("/api/engagement/announcements", { data: announcementForm })); ElMessage.success("公告已发布并通知用户"); announcementForm.title = ""; announcementForm.content = ""; await load(); }
  catch (error) { showError(error); }
};
const reply = async (row: any) => {
  try { checkResult(await http.post(`/api/engagement/messages/${row.id}/reply`, { data: { reply: replyText.value[row.id] } })); ElMessage.success("已回复"); await load(); }
  catch (error) { showError(error); }
};
onMounted(load);
</script>

<template>
  <div class="space-y-4">
    <el-card shadow="never">
      <template #header><span>首页公告</span></template>
      <el-form v-if="canPublish" inline :model="announcementForm">
        <el-form-item label="标题"><el-input v-model="announcementForm.title" maxlength="200" /></el-form-item>
        <el-form-item label="内容"><el-input v-model="announcementForm.content" maxlength="3000" /></el-form-item>
        <el-button type="primary" @click="publish">发布公告</el-button>
      </el-form>
      <el-empty v-if="!announcements.length" description="暂无公告" />
      <el-timeline v-else><el-timeline-item v-for="a in announcements" :key="a.id" :timestamp="a.publishedAt"><b>{{ a.title }}</b><div>{{ a.content }}</div></el-timeline-item></el-timeline>
    </el-card>

    <el-card v-if="!staff" shadow="never">
      <template #header><span>提交建议或投诉</span></template>
      <el-form label-width="90px" :model="messageForm">
        <el-form-item label="接收人">图书管理员</el-form-item>
        <el-form-item label="类型"><el-select v-model="messageForm.category"><el-option label="建议" value="suggestion"/><el-option label="投诉" value="complaint"/><el-option label="预约问题" value="reservation"/><el-option label="设施问题" value="facility"/><el-option label="其他" value="other"/></el-select></el-form-item>
        <el-form-item label="标题"><el-input v-model="messageForm.subject" maxlength="200"/></el-form-item>
        <el-form-item label="内容"><el-input v-model="messageForm.content" type="textarea" maxlength="3000"/></el-form-item>
        <el-button type="primary" @click="submitMessage">提交</el-button>
      </el-form>
    </el-card>

    <el-card v-if="staff" shadow="never">
      <template #header>诉求处理</template>
      <el-button type="primary" @click="$router.push('/work-orders')">进入诉求工作台</el-button>
    </el-card>
    <el-card v-if="!staff" shadow="never">
      <template #header><div class="flex items-center justify-between"><span>{{ staff ? '学生与教师留言' : '我的留言' }}</span><el-select v-if="staff" v-model="category" clearable placeholder="全部类型" @change="load"><el-option label="建议" value="suggestion"/><el-option label="投诉" value="complaint"/><el-option label="预约问题" value="reservation"/><el-option label="设施问题" value="facility"/><el-option label="其他" value="other"/></el-select></div></template>
      <el-table :data="messages" border>
        <el-table-column v-if="staff" prop="username" label="提交人" width="120"/>
        <el-table-column prop="recipientRole" label="收件人" width="120"/>
        <el-table-column prop="category" label="类型" width="120"/>
        <el-table-column prop="subject" label="标题" width="180"/>
        <el-table-column prop="content" label="内容" min-width="220"/>
        <el-table-column prop="status" label="状态" width="100"/>
        <el-table-column label="回复" min-width="220"><template #default="{ row }"><template v-if="staff && row.status === 'open'"><el-input v-model="replyText[row.id]" placeholder="回复内容"/><el-button link type="primary" @click="reply(row)">处理并回复</el-button></template><span v-else>{{ row.reply || '—' }}</span></template></el-table-column>
      </el-table>
    </el-card>
  </div>
</template>
