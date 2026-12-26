<script setup lang="ts">
import { onBeforeUnmount, ref, watch } from "vue";
import { ElMessage } from "element-plus";
import { actOperations } from "@/api/operations";

const props = defineProps<{ modelValue: boolean; reservationId: number }>();
const emit = defineEmits<{ "update:modelValue": [boolean]; success: [] }>();
const token = ref("");
const video = ref<HTMLVideoElement>();
let stream: MediaStream | undefined;
let timer: number | undefined;
function stop() {
  window.clearInterval(timer);
  stream?.getTracks().forEach(track => track.stop());
  stream = undefined;
}
async function scan() {
  const Detector = (window as any).BarcodeDetector;
  if (!Detector) { ElMessage.warning("此浏览器不支持扫码，请输入二维码中的签到码"); return; }
  try {
    stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: "environment" } });
    if (!video.value) { stop(); return; }
    video.value.srcObject = stream;
    await video.value.play();
    const detector = new Detector({ formats: ["qr_code"] });
    timer = window.setInterval(async () => {
      if (!video.value) return;
      try {
        const codes = await detector.detect(video.value);
        if (codes.length) { token.value = codes[0].rawValue; stop(); }
      } catch { /* Wait for the next frame. */ }
    }, 500);
  } catch { stop(); ElMessage.error("无法访问摄像头"); }
}
async function submit() {
  try {
    const res = await actOperations("checkin", { reservationId: props.reservationId, token: token.value });
    if (res.code !== 200) { ElMessage.error(res.message); return; }
    ElMessage.success("签到成功"); emit("success"); emit("update:modelValue", false);
  } catch { ElMessage.error("签到失败"); }
}
watch(() => props.modelValue, open => { if (!open) { stop(); token.value = ""; } });
onBeforeUnmount(stop);
</script>
<template>
  <el-dialog :model-value="modelValue" title="座位扫码签到" width="460px" @update:model-value="emit('update:modelValue', $event)">
    <p>扫描座位上的二维码，或输入二维码对应的签到码。</p>
    <video ref="video" class="w-full" muted playsinline />
    <el-button @click="scan">打开摄像头</el-button>
    <el-input v-model="token" class="mt-3" placeholder="签到码" />
    <template #footer><el-button type="primary" :disabled="!token" @click="submit">确认签到</el-button></template>
  </el-dialog>
</template>
