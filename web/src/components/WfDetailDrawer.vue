<template>
  <el-drawer v-model="visible" :title="detail.instance?.title || '审批详情'" size="640px">
    <div v-loading="loading">
      <el-descriptions v-if="detail.instance" :column="1" border label-width="96px">
        <el-descriptions-item label="流程编号">{{ detail.instance.instanceNo }}</el-descriptions-item>
        <el-descriptions-item label="流程名称">{{ detail.instance.processName }}</el-descriptions-item>
        <el-descriptions-item label="发起人">{{ detail.instance.starterName }}</el-descriptions-item>
        <el-descriptions-item label="当前节点">{{ detail.instance.currentNodeName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="状态">{{ statusText(detail.instance.status) }}</el-descriptions-item>
        <el-descriptions-item label="业务处理">{{ bizText(detail.instance.businessStatus) }}</el-descriptions-item>
      </el-descriptions>

      <h4 class="block-title">申请内容</h4>
      <WfFormRenderer v-if="detail.formSchema" v-model="editForm" :schema="detail.formSchema" :field-access="detail.fieldAccess" />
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
        <el-input v-model="opinion" type="textarea" :rows="3" placeholder="审批意见，拒绝/退回时必填" />
        <div class="btns">
          <el-button v-if="detail.canReturn" @click="onReturn">退回</el-button>
          <el-button v-if="detail.canTransfer" @click="openTransfer">转办</el-button>
          <el-button v-if="detail.canAddSign" @click="openSign">加签</el-button>
          <el-button type="danger" @click="onReject">拒绝</el-button>
          <el-button type="primary" @click="onApprove">同意</el-button>
        </div>
      </div>
      <div v-else-if="detail.canResubmit" class="actions">
        <el-button type="primary" @click="onResubmit">修改后重新提交</el-button>
      </div>
      <div v-else-if="detail.canWithdraw || detail.canUrge" class="actions">
        <el-button v-if="detail.canUrge" @click="onUrge">催办</el-button>
        <el-button v-if="detail.canWithdraw" @click="onWithdraw">撤回申请</el-button>
      </div>
    </div>

    <el-dialog v-model="transfer.visible" title="转办" width="420px" append-to-body>
      <el-select v-model="transfer.userId" filterable placeholder="选择接收人" style="width: 100%">
        <el-option v-for="u in users" :key="u.id" :label="u.name" :value="u.id" />
      </el-select>
      <el-input v-model="transfer.reason" placeholder="转办原因" style="margin-top: 8px" />
      <template #footer>
        <el-button @click="transfer.visible = false">取消</el-button>
        <el-button type="primary" @click="onTransfer">确定</el-button>
      </template>
    </el-dialog>
    <el-dialog v-model="sign.visible" title="加签" width="420px" append-to-body>
      <el-radio-group v-model="sign.signType">
        <el-radio label="before">前加签</el-radio>
        <el-radio label="after">后加签</el-radio>
      </el-radio-group>
      <el-select v-model="sign.userIds" multiple filterable placeholder="选择加签人" style="width: 100%; margin-top: 8px">
        <el-option v-for="u in users" :key="u.id" :label="u.name" :value="u.id" />
      </el-select>
      <el-input v-model="sign.reason" placeholder="加签原因" style="margin-top: 8px" />
      <template #footer>
        <el-button @click="sign.visible = false">取消</el-button>
        <el-button type="primary" @click="onSign">确定</el-button>
      </template>
    </el-dialog>
  </el-drawer>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { formatDateTime } from '@/utils/date'
import {
  addSignTask, approveTask, instanceDetail, rejectTask, resubmitInstance, returnTask,
  transferTask, urgeInstance, withdrawInstance, workbenchUsers
} from '@/api/workflow'
import WfFormRenderer from '@/components/WfFormRenderer.vue'

const emit = defineEmits(['changed'])
const visible = ref(false)
const loading = ref(false)
const opinion = ref('')
const users = ref([])
const editForm = ref({})
const detail = reactive({
  instance: null, formData: {}, formSchema: null, fieldAccess: {}, histories: [],
  canApprove: false, canReturn: false, canTransfer: false, canAddSign: false, canWithdraw: false, canUrge: false, canResubmit: false, myTaskId: null, formRevision: 0
})
const transfer = reactive({ visible: false, userId: null, reason: '' })
const sign = reactive({ visible: false, signType: 'before', userIds: [], reason: '' })

function statusText(status) {
  return { 0: '草稿', 1: '审批中', 2: '已通过', 3: '已拒绝', 4: '已撤回', 5: '已退回', 6: '已终止', 7: '异常' }[status] || status
}
function bizText(status) {
  return { 0: '无需执行', 1: '等待执行', 2: '执行中', 3: '执行成功', 4: '执行失败' }[status] || '—'
}
function actionText(action) {
  return {
    START: '发起', APPROVE: '同意', REJECT: '拒绝', WITHDRAW: '撤回', RETURN: '退回',
    TRANSFER: '转办', ADD_SIGN: '加签', RESUBMIT: '重新提交', URGE: '催办',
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
    editForm.value = { ...(data.formData || {}) }
    users.value = []
  } finally {
    loading.value = false
  }
}

function patchPayload() {
  return { opinion: opinion.value, formRevision: detail.formRevision, formPatch: editablePatch() }
}
function editablePatch() {
  const patch = {}
  const access = detail.fieldAccess || {}
  Object.keys(access).forEach((key) => {
    if (access[key] === 'edit') patch[key] = editForm.value[key]
  })
  return patch
}

async function onApprove() {
  await approveTask(detail.myTaskId, patchPayload())
  ElMessage.success('已同意')
  visible.value = false
  emit('changed')
}
async function onReject() {
  if (!opinion.value.trim()) { ElMessage.warning('拒绝时请填写审批意见'); return }
  await rejectTask(detail.myTaskId, { opinion: opinion.value })
  ElMessage.success('已拒绝')
  visible.value = false
  emit('changed')
}
async function onReturn() {
  if (!opinion.value.trim()) { ElMessage.warning('退回时请填写原因'); return }
  await returnTask(detail.myTaskId, { reason: opinion.value, targetNodeId: 'start' })
  ElMessage.success('已退回发起人')
  visible.value = false
  emit('changed')
}
async function ensureUsers() {
  if (!users.value.length) users.value = (await workbenchUsers()) || []
}
async function openTransfer() {
  await ensureUsers()
  transfer.userId = null
  transfer.reason = ''
  transfer.visible = true
}
async function onTransfer() {
  await transferTask(detail.myTaskId, { targetUserId: transfer.userId, reason: transfer.reason })
  ElMessage.success('已转办')
  transfer.visible = false
  visible.value = false
  emit('changed')
}
async function openSign() {
  await ensureUsers()
  sign.userIds = []
  sign.reason = ''
  sign.signType = 'before'
  sign.visible = true
}
async function onSign() {
  await addSignTask(detail.myTaskId, { userIds: sign.userIds, signType: sign.signType, reason: sign.reason })
  ElMessage.success('已加签')
  sign.visible = false
  visible.value = false
  emit('changed')
}
async function onResubmit() {
  await resubmitInstance(detail.instance.id, { formRevision: detail.formRevision, formData: editForm.value })
  ElMessage.success('已重新提交')
  visible.value = false
  emit('changed')
}
async function onUrge() {
  await urgeInstance(detail.instance.id, { requestId: String(Date.now()) })
  ElMessage.success('已催办')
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
