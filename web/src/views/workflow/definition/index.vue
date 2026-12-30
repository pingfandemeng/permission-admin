<template>
  <div class="page-wrap">
    <el-card shadow="never">
      <div class="toolbar">
        <el-button type="primary" v-permission="'workflow:definition:add'" @click="openAdd">新增流程</el-button>
      </div>
      <el-table :data="rows" border v-loading="loading">
        <el-table-column prop="processName" label="流程名称" min-width="140" />
        <el-table-column prop="processKey" label="标识" width="140" />
        <el-table-column prop="businessType" label="业务类型" width="130" />
        <el-table-column label="发布" width="120">
          <template #default="{ row }">{{ publishText(row.publishStatus) }}</template>
        </el-table-column>
        <el-table-column prop="currentVersion" label="版本" width="70" />
        <el-table-column label="操作" width="240" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" v-permission="'workflow:definition:edit'" @click="openEdit(row)">设计</el-button>
            <el-button link type="success" v-permission="'workflow:definition:publish'" @click="onPublish(row)">发布</el-button>
            <el-button link type="danger" v-permission="'workflow:definition:remove'" @click="onDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="dialog.visible" :title="dialog.id ? '流程设计' : '新增流程'" width="860px">
      <el-form :model="form" label-width="100px">
        <el-form-item label="流程名称"><el-input v-model="form.processName" /></el-form-item>
        <el-form-item label="流程标识"><el-input v-model="form.processKey" :disabled="!!dialog.id" /></el-form-item>
        <el-form-item label="所属分类">
          <el-select v-model="form.categoryId" style="width: 100%">
            <el-option v-for="c in categories" :key="c.id" :label="c.categoryName" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="关联表单">
          <el-select v-model="form.formId" clearable style="width: 100%">
            <el-option v-for="f in forms" :key="f.id" :label="f.formName" :value="f.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="业务类型"><el-input v-model="form.businessType" /></el-form-item>
        <el-form-item label="流程说明"><el-input v-model="form.description" /></el-form-item>
      </el-form>

      <div class="node-toolbar">
        <span>审批节点</span>
        <el-button size="small" @click="addApprove">添加审批</el-button>
        <el-button size="small" @click="addCondition">添加条件</el-button>
        <el-button size="small" @click="addCc">添加抄送</el-button>
      </div>
      <el-table :data="nodes" border size="small">
        <el-table-column prop="name" label="节点" width="140" />
        <el-table-column label="类型" width="90">
          <template #default="{ row }">{{ typeText(row.type) }}</template>
        </el-table-column>
        <el-table-column label="配置" min-width="280">
          <template #default="{ row }">
            <template v-if="row.type === 'approve'">
              <el-select v-model="row.assigneeType" size="small" style="width: 90px">
                <el-option label="用户" value="user" />
                <el-option label="角色" value="role" />
              </el-select>
              <el-select v-model="row.assigneeIds" multiple size="small" style="width: 180px; margin-left: 6px">
                <el-option v-for="opt in row.assigneeType === 'role' ? roles : users" :key="opt.id" :label="opt.name" :value="opt.id" />
              </el-select>
              <el-select v-model="row.approvalMode" size="small" style="width: 90px; margin-left: 6px">
                <el-option label="或签" value="or" />
                <el-option label="会签" value="and" />
                <el-option label="依次" value="seq" />
              </el-select>
            </template>
            <template v-else-if="row.type === 'condition'">
              <el-input v-model="row.field" size="small" placeholder="字段" style="width: 90px" />
              <el-select v-model="row.op" size="small" style="width: 80px; margin-left: 6px">
                <el-option label="等于" value="eq" />
                <el-option label="大于" value="gt" />
              </el-select>
              <el-input v-model="row.value" size="small" placeholder="值" style="width: 80px; margin-left: 6px" />
            </template>
            <span v-else class="muted">系统节点</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="80">
          <template #default="{ row, $index }">
            <el-button v-if="row.type !== 'start' && row.type !== 'end'" link type="danger" @click="nodes.splice($index, 1)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <template #footer>
        <el-button @click="dialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submit">保存草稿</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  addDefinition, deleteDefinition, designerRoles, designerUsers, getDefinition,
  listCategories, listDefinitions, listForms, publishDefinition, updateDefinition
} from '@/api/workflow'

const loading = ref(false)
const rows = ref([])
const categories = ref([])
const forms = ref([])
const users = ref([])
const roles = ref([])
const nodes = ref([])
const dialog = reactive({ visible: false, id: null })
const form = reactive({ processName: '', processKey: '', categoryId: null, formId: null, businessType: '', description: '', formType: 2, startScope: 1 })

function publishText(status) {
  return { 0: '未发布', 1: '已发布', 2: '有修改' }[status] || status
}
function typeText(type) {
  return { start: '开始', approve: '审批', condition: '条件', cc: '抄送', end: '结束' }[type] || type
}

async function load() {
  loading.value = true
  try {
    const data = await listDefinitions({ pageNum: 1, pageSize: 50 })
    rows.value = data.rows || []
  } finally { loading.value = false }
}

async function loadOptions() {
  categories.value = (await listCategories()) || []
  const formPage = await listForms({ pageNum: 1, pageSize: 100 })
  forms.value = formPage.rows || []
  users.value = (await designerUsers()) || []
  roles.value = (await designerRoles()) || []
}

function defaultNodes() {
  return [
    { id: 'start', type: 'start', name: '发起' },
    { id: 'approve1', type: 'approve', name: '审批', assigneeType: 'role', assigneeIds: [1], approvalMode: 'or' },
    { id: 'end', type: 'end', name: '结束' }
  ]
}

function openAdd() {
  dialog.id = null
  Object.assign(form, { processName: '', processKey: '', categoryId: categories.value[0]?.id || null, formId: null, businessType: '', description: '', formType: 2, startScope: 1 })
  nodes.value = defaultNodes()
  dialog.visible = true
}

async function openEdit(row) {
  const data = await getDefinition(row.id)
  dialog.id = data.id
  Object.assign(form, {
    processName: data.processName, processKey: data.processKey, categoryId: data.categoryId,
    formId: data.formId, businessType: data.businessType || '', description: data.description || '',
    formType: data.formType || 2, startScope: data.startScope || 1
  })
  nodes.value = fromConfig(data.draftConfig)
  dialog.visible = true
}

function fromConfig(raw) {
  let config = raw
  if (typeof raw === 'string') {
    try { config = JSON.parse(raw) } catch { config = null }
  }
  const list = config?.nodes || []
  if (!list.length) return defaultNodes()
  return list.map((n) => {
    const item = { ...n, assigneeIds: n.assigneeIds || [], approvalMode: n.approvalMode || 'or', assigneeType: n.assigneeType || 'user' }
    if (n.type === 'condition') {
      const branch = (n.branches || []).find((b) => !b.defaultBranch) || {}
      const cond = (branch.conditions || [])[0] || {}
      item.field = cond.field || 'highRisk'
      item.op = cond.op || 'eq'
      item.value = cond.value === undefined ? 'true' : String(cond.value)
      item.trueNext = branch.next
      item.falseNext = ((n.branches || []).find((b) => b.defaultBranch) || {}).next
    }
    return item
  })
}

function addApprove() {
  nodes.value.splice(nodes.value.length - 1, 0, {
    id: 'approve' + Date.now(), type: 'approve', name: '审批节点', assigneeType: 'user', assigneeIds: [], approvalMode: 'or'
  })
}
function addCondition() {
  nodes.value.splice(nodes.value.length - 1, 0, {
    id: 'cond' + Date.now(), type: 'condition', name: '条件分支', field: 'highRisk', op: 'eq', value: 'true'
  })
}
function addCc() {
  nodes.value.splice(nodes.value.length - 1, 0, { id: 'cc' + Date.now(), type: 'cc', name: '抄送', ccUserIds: [] })
}

function toConfig() {
  const list = nodes.value
  const result = []
  for (let i = 0; i < list.length; i++) {
    const n = list[i]
    const next = list[i + 1]?.id
    if (n.type === 'condition') {
      const value = n.value === 'true' ? true : n.value === 'false' ? false : n.value
      const hitNext = list[i + 1]?.id
      const missNext = list[i + 2]?.id || hitNext
      result.push({
        id: n.id, type: 'condition', name: n.name,
        branches: [
          { id: n.id + '_yes', name: '满足', priority: 1, defaultBranch: false, logic: 'and', conditions: [{ field: n.field, op: n.op, value }], next: hitNext },
          { id: n.id + '_no', name: '默认', priority: 99, defaultBranch: true, conditions: [], next: missNext }
        ]
      })
    } else if (n.type === 'approve') {
      result.push({ id: n.id, type: 'approve', name: n.name, assigneeType: n.assigneeType, assigneeIds: n.assigneeIds, approvalMode: n.approvalMode, next })
    } else if (n.type === 'cc') {
      result.push({ id: n.id, type: 'cc', name: n.name, ccUserIds: n.ccUserIds || [], next })
    } else if (n.type === 'start') {
      result.push({ id: n.id, type: 'start', name: n.name, next })
    } else {
      result.push({ id: n.id, type: 'end', name: n.name })
    }
  }
  return { nodes: result }
}

async function submit() {
  const payload = { ...form, draftConfig: toConfig(), advancedConfig: { allowWithdraw: true, forbidSelfApprove: form.businessType === 'ROLE_APPLY' }, startScopeConfig: { scope: 1 } }
  if (dialog.id) await updateDefinition(dialog.id, payload)
  else await addDefinition(payload)
  ElMessage.success('草稿已保存，发布后才会生效')
  dialog.visible = false
  load()
}

async function onPublish(row) {
  await publishDefinition(row.id, { versionDesc: '页面发布' })
  ElMessage.success('已发布')
  load()
}
async function onDelete(row) {
  await ElMessageBox.confirm(`确定删除流程「${row.processName}」吗？`, '提示', { type: 'warning' })
  await deleteDefinition(row.id)
  load()
}

onMounted(async () => {
  await loadOptions()
  await load()
})
</script>

<style scoped>
.node-toolbar { display: flex; gap: 8px; align-items: center; margin: 8px 0; }
.muted { color: #909399; }
</style>
