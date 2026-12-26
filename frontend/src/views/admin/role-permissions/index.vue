<script setup lang="ts">
import { computed, onMounted, ref } from "vue";
import { ElMessage, ElMessageBox } from "element-plus";
import { http } from "@/utils/http";

type Role = {id:number; code:string; name:string};
type Permission = {code:string; name:string; module:string; type:string};
const roles=ref<Role[]>([]), permissions=ref<Permission[]>([]);
const grants=ref<{roleId:number;code:string}[]>([]);
const selectedRole=ref<number>();
const selected=ref<string[]>([]);
const loading=ref(false);
const role=computed(()=>roles.value.find(r=>r.id===selectedRole.value));
const names:Record<string,string>={
  building:"楼栋",floor:"楼层",area:"区域",seat:"座位",reservation:"预约与座位图",
  user:"用户",role:"角色授权",statistics:"统计",engagement:"留言与公告",
  operations:"运营与系统",system:"系统"
};
const groups=computed(()=>{
  const map=new Map<string,Permission[]>();
  for(const p of permissions.value) {
    const key=p.code.startsWith("ops:") ? ({
      "ops:repairs":"维修处理","ops:appeals":"申诉审核","ops:qr":"座位二维码",
      "ops:reports":"统计","ops:reputation":"信誉管理","ops:rules":"预约规则",
      "ops:calendar":"开放日历","ops:audit":"操作审计"
    } as Record<string,string>)[p.code] ?? "运营与系统"
      : p.code==="engagement:messages" ? "留言处理"
      : p.code==="engagement:publish" ? "公告管理" : p.module || "system";
    if(!map.has(key)) map.set(key,[]);
    map.get(key)!.push(p);
  }
  return Array.from(map,([key,items])=>({key,label:names[key] ?? key,items}));
});
const locked=(code:string)=>role.value?.code==="super_admin" || code==="*:*:*" || code.startsWith("role:") || code==="user:assignRole";
function selectRole() {
  selected.value=grants.value.filter(g=>g.roleId===selectedRole.value).map(g=>g.code);
}
async function load() {
  loading.value=true;
  try {
    const r:any=await http.get("/api/role-permissions");
    if(r.code!==200) { ElMessage.error(r.message); return; }
    roles.value=r.data.roles; permissions.value=r.data.permissions; grants.value=r.data.grants;
    selectedRole.value ??= roles.value[0]?.id;
    selectRole();
  } catch { ElMessage.error("权限加载失败"); }
  finally { loading.value=false; }
}
async function save() {
  if(!role.value || role.value.code==="super_admin") return;
  try {
    await ElMessageBox.confirm("保存后该角色的权限将立即生效，是否继续？","保存权限",{type:"warning"});
    loading.value=true;
    const r:any=await http.put(`/api/role-permissions/${selectedRole.value}`,{data:selected.value.filter(c=>!locked(c))});
    if(r.code!==200) { ElMessage.error(r.message); return; }
    ElMessage.success("权限已保存"); await load();
  } catch { /* 用户取消或请求失败 */ }
  finally { loading.value=false; }
}
onMounted(load);
</script>

<template>
  <el-card shadow="never" v-loading="loading">
    <template #header><strong>角色权限</strong></template>
    <div class="mb-4 flex flex-wrap items-center gap-3">
      <span>选择角色</span>
      <el-select v-model="selectedRole" class="w-44!" @change="selectRole">
        <el-option v-for="r in roles" :key="r.id" :label="r.name" :value="r.id"/>
      </el-select>
      <el-button v-if="role?.code!=='super_admin'" type="primary" @click="save">保存权限</el-button>
    </div>
    <el-alert v-if="role?.code==='super_admin'" title="超级管理员拥有全部权限，权限不可在此修改。" type="info" :closable="false" class="mb-4"/>
    <div class="permission-grid">
      <el-card v-for="group in groups" :key="group.key" shadow="never">
        <template #header><strong>{{ group.label }}</strong></template>
        <el-checkbox-group v-model="selected" class="permission-list">
          <el-checkbox v-for="p in group.items" :key="p.code" :value="p.code" :disabled="locked(p.code)">
            {{ p.name }} <small class="permission-code">{{ p.code }}</small>
          </el-checkbox>
        </el-checkbox-group>
      </el-card>
    </div>
  </el-card>
</template>
<style scoped>
.permission-grid { display:grid; grid-template-columns:repeat(auto-fit,minmax(260px,1fr)); gap:16px; }
.permission-list { display:flex; flex-direction:column; align-items:flex-start; }
.permission-code { color:var(--el-text-color-secondary); margin-left:6px; }
</style>
