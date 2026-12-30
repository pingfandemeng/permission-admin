<template>
  <el-drawer v-model="visible" :title="detail.instance?.title || '审批详情'" size="560px">
    <div v-loading="loading">
      <el-descriptions v-if="detail.instance" :column="1" border>
        <el-descriptions-item label="流程编号">{{ detail.instance.instanceNo }}</el-descriptions-item>
        <el-descriptions-item label="流程名称">{{ detail.instance.processName }}</el-descriptions-item>
        <el-descriptions-item label="发起人">{{ detail.instance.starterName }}</el-descriptions-item>
        <el-descriptions-item label="当前节点">{{ detail.instance.currentNodeName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="状态">{{ statusText(detail.instance.status) }}</el-descriptions-item>
        <el-descriptions-item label="业务处理">{{ bizText(detail.instance.businessStatus) }}</el-descriptions-item>
      </el-descriptions>

      <h4 class="block-title">申请内容</h4>
      <el-descriptions v-if="formEntries.length" :column="1" border>
        <el-descriptions-item v-for="item in formEntries" :key="item.key" :label="item.label">
          {{ item.value }}
        </el-descriptions-item>
      </el-descriptions>
      <el-empty v-else description="暂无表单内容" />

      <h4 class="block-title">审批记录</h4>
      <el-timeline>
        <el-timeline-item v-for="item in detail.histories || []" :key="item.id" :timestamp="formatDateTime(item.operateTime)">
          {{ item.operatorName }} · {{ actionText(item.actionType) }}
          <span v-if="item.nodeName">（{{ item.nodeName }}）</span>
          <div v-if="item.opinion || item.reason" class="opinion">{{ item.opinion || item.reason }}</div>
        </el-timeline-item>
      </el-timeline>

      <div v-if="detail.canApprove" class="actions">
        <el-input v-model="opinion" type="textarea" :rows="3" placeholder="审批意见，拒绝时必填" />
        <div class="btns">
          <el-button type="danger" @click="onReject">拒绝</el-button>
          <el-button type="primary" @click="onApprove">同意</el-button>
        </div>
      </div>
      <div v-else-if="detail.canWithdraw" class="actions">
        <el-button @click="onWithdraw">撤回申请</el-button>
      </div>
    </div>
  </el-drawer>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { formatDateTime } from '@/utils/date'
import { approveTask, instanceDetail, rejectTask, withdrawInstance } from '@/api/workflow'

const emit = defineEmits(['changed'])
const visible = ref(false)
const loading = ref(false)
const opinion = ref('')
const detail = reactive({ instance: null, formData: {}, histories: [], canApprove: false, canWithdraw: false, myTaskId: null })

const labels = {
  roleId: '角色ID',
  roleName: '申请角色',
  reason: '申请原因',
  grantType: '授权类型',
  expireTime: '到期时间',
  highRisk: '是否高权限'
}

const formEntries = computed(() => {
  const data = detail.formData || {}
  return Object.keys(data).map((key) => ({
    key,
    label: labels[key] || key,
    value: formatValue(key, data[key])
  }))
})

function formatValue(key, value) {
  if (key === 'grantType') return Number(value) === 2 ? '临时授权' : '永久授权'
  if (key === 'highRisk') return value === true || value === 'true' ? '是' : '否'
  if (value === null || value === undefined || value === '') return '—'
  return String(value)
}

function statusText(status) {
  return { 0: '草稿', 1: '审批中', 2: '已通过', 3: '已拒绝', 4: '已撤回', 6: '已终止', 7: '异常' }[status] || status
}
function bizText(status) {
  return { 0: '无需执行', 1: '等待执行', 2: '执行中', 3: '执行成功', 4: '执行失败' }[status] || '—'
}
function actionText(action) {
  return {
    START: '发起', APPROVE: '同意', REJECT: '拒绝', WITHDRAW: '撤回',
    TERMINATE: '终止', FINISH: '结束', ERROR: '异常'
  }[action] || action
}

async function open(instanceId) {
  visible.value = true
  loading.value = true
  opinion.value = ''
  try {
    const data = await instanceDetail(instanceId)
    Object.assign(detail, data || {})
  } finally {
    loading.value = false
  }
}

async function onApprove() {
  await approveTask(detail.myTaskId, { opinion: opinion.value })
  ElMessage.success('已同意')
  visible.value = false
  emit('changed')
}

async function onReject() {
  if (!opinion.value.trim()) {
    ElMessage.warning('拒绝时请填写审批意见')
    return
  }
  await rejectTask(detail.myTaskId, { opinion: opinion.value })
  ElMessage.success('已拒绝')
  visible.value = false
  emit('changed')
}

async function onWithdraw() {
  await ElMessageBox.confirm('确定撤回该申请吗？', '提示', { type: 'warning' })
  await withdrawInstance(detail.instance.id, { reason: '发起人撤回' })
  ElMessage.success('已撤回')
  visible.value = false
  emit('changed')
}

defineExpose({ open })
</script>

<style scoped>
.block-title { margin: 16px 0 8px; font-size: 14px; }
.opinion { color: #606266; margin-top: 4px; }
.actions { margin-top: 16px; }
.btns { margin-top: 8px; text-align: right; }
</style>
