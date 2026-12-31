<template>
  <div class="page-wrap">
    <el-card shadow="never">
      <div class="toolbar">
        <el-button type="primary" v-permission="'workflow:definition:add'" @click="openAdd">新增流程</el-button>
      </div>
      <el-table :data="rows" border v-loading="loading">
        <el-table-column prop="processName" label="流程名称" min-width="140" />
        <el-table-column prop="processKey" label="标识" width="160" />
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

    <el-dialog v-model="dialog.visible" :title="dialog.id ? '流程设计' : '新增流程'" width="980px">
      <el-form :model="form" label-width="100px">
        <el-form-item label="流程名称"><el-input v-model="form.processName" /></el-form-item>
        <el-form-item label="流程标识"><el-input v-model="form.processKey" :disabled="!!dialog.id" /></el-form-item>
        <el-form-item label="所属分类">
          <el-select v-model="form.categoryId" style="width: 100%">
            <el-option v-for="c in categories" :key="c.id" :label="c.categoryName" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="关联表单">
          <el-select v-model="form.formId" clearable style="width: 100%" @change="onFormChange">
            <el-option v-for="f in forms" :key="f.id" :label="f.formName" :value="f.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="业务类型"><el-input v-model="form.businessType" /></el-form-item>
        <el-form-item label="流程说明"><el-input v-model="form.description" /></el-form-item>
      </el-form>

      <div class="node-toolbar">
        <span>流程节点</span>
        <el-button size="small" @click="addApprove">添加审批</el-button>
        <el-button size="small" @click="addCondition">添加条件</el-button>
        <el-button size="small" @click="addCc">添加抄送</el-button>
      </div>
      <el-table :data="nodes" border size="small">
        <el-table-column label="节点" width="140">
          <template #default="{ row }"><el-input v-model="row.name" size="small" /></template>
        </el-table-column>
        <el-table-column label="类型" width="80">
          <template #default="{ row }">{{ typeText(row.type) }}</template>
        </el-table-column>
        <el-table-column label="配置" min-width="420">
          <template #default="{ row }">
            <template v-if="row.type === 'approve'">
              <el-select v-model="row.assigneeType" size="small" style="width: 140px">
                <el-option label="指定用户" value="user" />
                <el-option label="指定角色" value="role" />
                <el-option label="部门负责人" value="deptLeader" />
                <el-option label="上级负责人" value="parentLeader" />
                <el-option label="上N级负责人" value="nLevelLeader" />
                <el-option label="指定部门负责人" value="specifiedDeptLeader" />
                <el-option label="部门岗位" value="deptPost" />
              </el-select>
              <el-select v-if="row.assigneeType === 'user' || row.assigneeType === 'role'" v-model="row.assigneeIds" multiple size="small" style="width: 180px; margin-left: 6px">
                <el-option v-for="opt in row.assigneeType === 'role' ? roles : users" :key="opt.id" :label="opt.name" :value="opt.id" />
              </el-select>
              <el-select v-if="row.assigneeType === 'specifiedDeptLeader' || row.assigneeType === 'deptPost'" v-model="row.deptId" size="small" style="width: 120px; margin-left: 6px">
                <el-option v-for="d in depts" :key="d.id" :label="d.deptName" :value="d.id" />
              </el-select>
              <el-select v-if="row.assigneeType === 'deptPost'" v-model="row.postId" size="small" style="width: 120px; margin-left: 6px">
                <el-option v-for="p in posts" :key="p.id" :label="p.postName" :value="p.id" />
              </el-select>
              <el-input-number v-if="row.assigneeType === 'nLevelLeader'" v-model="row.leaderLevel" :min="1" size="small" style="margin-left: 6px" />
              <el-select v-model="row.approvalMode" size="small" style="width: 80px; margin-left: 6px">
                <el-option label="或签" value="or" /><el-option label="会签" value="and" /><el-option label="依次" value="seq" />
              </el-select>
              <el-input-number v-model="row.dueHours" :min="1" size="small" style="margin-left: 6px" />
              <el-button size="small" style="margin-left: 6px" @click="preview(row)">预览审批人</el-button>
              <div class="field-access">
                <span v-for="f in formFields" :key="f.fieldKey" class="access-item">
                  {{ f.label }}
                  <el-select v-model="row.fieldAccess[f.fieldKey]" size="small" style="width: 90px">
                    <el-option label="隐藏" value="hidden" /><el-option label="只读" value="readonly" /><el-option label="可编辑" value="edit" />
                  </el-select>
                </span>
              </div>
            </template>
            <template v-else-if="row.type === 'condition'">
              <el-select v-model="row.field" size="small" style="width: 120px">
                <el-option v-for="f in formFields" :key="f.fieldKey" :label="f.label" :value="f.fieldKey" />
              </el-select>
              <el-select v-model="row.op" size="small" style="width: 80px; margin-left: 6px">
                <el-option label="等于" value="eq" /><el-option label="大于等于" value="gte" /><el-option label="大于" value="gt" />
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
  addDefinition, deleteDefinition, designerRoles, designerUsers, getDefinition, getForm,
  listCategories, listDefinitions, listForms, previewAssignees, publishDefinition, updateDefinition
} from '@/api/workflow'
import { deptOptions, postOptions } from '@/api/org'

const loading = ref(false)
const rows = ref([])
const categories = ref([])
const forms = ref([])
const users = ref([])
const roles = ref([])
const depts = ref([])
const posts = ref([])
const nodes = ref([])
const formFields = ref([])
const dialog = reactive({ visible: false, id: null })
const form = reactive({ processName: '', processKey: '', categoryId: null, formId: null, businessType: '', description: '', formType: 1, startScope: 1 })

function publishText(status) { return { 0: '未发布', 1: '已发布', 2: '有修改' }[status] || status }
function typeText(type) { return { start: '开始', approve: '审批', condition: '条件', cc: '抄送', end: '结束' }[type] || type }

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
  depts.value = (await deptOptions()) || []
  posts.value = (await postOptions()) || []
}
async function onFormChange(id) {
  if (!id) { formFields.value = []; return }
  const detail = await getForm(id)
  const schema = typeof detail.formSchema === 'string' ? JSON.parse(detail.formSchema || '{}') : (detail.formSchema || {})
  formFields.value = schema.fields || []
}
function defaultAccess() {
  const access = {}
  formFields.value.forEach((f) => { access[f.fieldKey] = 'readonly' })
  return access
}
function defaultNodes() {
  return [
    { id: 'start', type: 'start', name: '发起', fieldAccess: defaultAccess() },
    { id: 'approve1', type: 'approve', name: '审批', assigneeType: 'deptLeader', assigneeIds: [], approvalMode: 'or', dueHours: 24, allowReturn: true, allowTransfer: true, allowAddSign: true, allowDelegate: true, fieldAccess: defaultAccess() },
    { id: 'end', type: 'end', name: '结束' }
  ]
}
function openAdd() {
  dialog.id = null
  Object.assign(form, { processName: '', processKey: '', categoryId: categories.value[0]?.id || null, formId: null, businessType: '', description: '', formType: 1, startScope: 1 })
  formFields.value = []
  nodes.value = defaultNodes()
  dialog.visible = true
}
async function openEdit(row) {
  const data = await getDefinition(row.id)
  dialog.id = data.id
  Object.assign(form, {
    processName: data.processName, processKey: data.processKey, categoryId: data.categoryId,
    formId: data.formId, businessType: data.businessType || '', description: data.description || '',
    formType: data.formType || 1, startScope: data.startScope || 1
  })
  await onFormChange(data.formId)
  nodes.value = fromConfig(data.draftConfig)
  dialog.visible = true
}
function fromConfig(raw) {
  let config = raw
  if (typeof raw === 'string') { try { config = JSON.parse(raw) } catch { config = null } }
  const list = config?.nodes || []
  if (!list.length) return defaultNodes()
  return list.map((n) => {
    const item = { ...n, assigneeIds: n.assigneeIds || [], approvalMode: n.approvalMode || 'or', assigneeType: n.assigneeType || 'user', fieldAccess: n.fieldAccess || defaultAccess(), dueHours: n.dueHours || 24 }
    if (n.type === 'condition') {
      const branch = (n.branches || []).find((b) => !b.defaultBranch) || {}
      const cond = (branch.conditions || [])[0] || {}
      item.field = cond.field || ''
      item.op = cond.op || 'eq'
      item.value = cond.value === undefined ? '' : String(cond.value)
    }
    return item
  })
}
function addApprove() {
  nodes.value.splice(nodes.value.length - 1, 0, {
    id: 'approve' + Date.now(), type: 'approve', name: '审批节点', assigneeType: 'deptLeader', assigneeIds: [], approvalMode: 'or', dueHours: 24, allowReturn: true, allowTransfer: true, allowAddSign: true, allowDelegate: true, fieldAccess: defaultAccess()
  })
}
function addCondition() {
  nodes.value.splice(nodes.value.length - 1, 0, { id: 'cond' + Date.now(), type: 'condition', name: '条件分支', field: formFields.value[0]?.fieldKey || '', op: 'eq', value: '' })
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
      const value = n.value === 'true' ? true : n.value === 'false' ? false : (isNaN(Number(n.value)) ? n.value : Number(n.value))
      result.push({
        id: n.id, type: 'condition', name: n.name,
        branches: [
          { id: n.id + '_yes', name: '满足', priority: 1, defaultBranch: false, logic: 'and', conditions: [{ field: n.field, op: n.op, value }], next: list[i + 1]?.id },
          { id: n.id + '_no', name: '默认', priority: 99, defaultBranch: true, conditions: [], next: list[i + 2]?.id || list[i + 1]?.id }
        ]
      })
    } else if (n.type === 'approve') {
      result.push({
        id: n.id, type: 'approve', name: n.name, assigneeType: n.assigneeType, assigneeIds: n.assigneeIds,
        deptId: n.deptId, postId: n.postId, leaderLevel: n.leaderLevel, approvalMode: n.approvalMode,
        allowReturn: n.allowReturn !== false, allowTransfer: n.allowTransfer !== false, allowAddSign: n.allowAddSign !== false,
        allowDelegate: n.allowDelegate !== false, dueHours: n.dueHours || 24, remindBeforeHours: 2, escalateAfterHours: 24,
        fieldAccess: n.fieldAccess || {}, next
      })
    } else if (n.type === 'cc') {
      result.push({ id: n.id, type: 'cc', name: n.name, ccUserIds: n.ccUserIds || [], next })
    } else if (n.type === 'start') {
      result.push({ id: n.id, type: 'start', name: n.name, fieldAccess: n.fieldAccess || defaultAccess(), next })
    } else {
      result.push({ id: n.id, type: 'end', name: n.name })
    }
  }
  return { nodes: result }
}
async function preview(row) {
  const usersFound = await previewAssignees({ assigneeType: row.assigneeType, deptId: row.deptId, postId: row.postId, leaderLevel: row.leaderLevel, starterId: 1 })
  ElMessage.success((usersFound || []).map((u) => u.name).join('、') || '当前没有解析到审批人')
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
onMounted(async () => { await loadOptions(); await load() })
</script>

<style scoped>
.node-toolbar { display: flex; gap: 8px; align-items: center; margin: 8px 0; }
.muted { color: #909399; }
.field-access { margin-top: 6px; display: flex; flex-wrap: wrap; gap: 6px; }
.access-item { font-size: 12px; color: #606266; }
</style>
