<template>
  <div class="page-wrap">
    <el-card shadow="never">
      <div class="toolbar">
        <el-button type="primary" v-permission="'workflow:form:add'" @click="openAdd">新增表单</el-button>
      </div>
      <el-table :data="rows" border v-loading="loading">
        <el-table-column prop="formName" label="表单名称" />
        <el-table-column prop="formKey" label="标识" />
        <el-table-column label="类型" width="110">
          <template #default="{ row }">{{ row.formType === 2 ? '业务表单' : '动态表单' }}</template>
        </el-table-column>
        <el-table-column prop="businessType" label="业务类型" width="140" />
        <el-table-column label="操作" width="160">
          <template #default="{ row }">
            <el-button link type="primary" v-permission="'workflow:form:edit'" @click="openEdit(row)">修改</el-button>
            <el-button link type="danger" v-permission="'workflow:form:remove'" @click="onDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination class="pager" background layout="total, prev, pager, next" :total="total"
        :current-page="query.pageNum" :page-size="query.pageSize"
        @current-change="(p) => { query.pageNum = p; load() }" />
    </el-card>
    <el-dialog v-model="dialog.visible" :title="dialog.id ? '修改表单' : '新增表单'" width="640px">
      <el-form :model="form" label-width="90px">
        <el-form-item label="表单名称"><el-input v-model="form.formName" /></el-form-item>
        <el-form-item label="表单标识"><el-input v-model="form.formKey" /></el-form-item>
        <el-form-item label="表单类型">
          <el-radio-group v-model="form.formType">
            <el-radio :value="1">动态表单</el-radio>
            <el-radio :value="2">业务表单</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="业务类型"><el-input v-model="form.businessType" placeholder="如 ROLE_APPLY" /></el-form-item>
        <el-form-item label="字段配置">
          <el-input v-model="form.schemaText" type="textarea" :rows="8" placeholder='{"fields":[{"fieldKey":"reason","label":"原因","type":"textarea","required":true}]}' />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submit">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { addForm, deleteForm, listForms, updateForm } from '@/api/workflow'

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const query = reactive({ pageNum: 1, pageSize: 10 })
const dialog = reactive({ visible: false, id: null })
const form = reactive({ formName: '', formKey: '', formType: 1, businessType: '', schemaText: '{"fields":[]}' })

async function load() {
  loading.value = true
  try {
    const data = await listForms(query)
    rows.value = data.rows || []
    total.value = data.total || 0
  } finally { loading.value = false }
}
function openAdd() {
  dialog.id = null
  Object.assign(form, { formName: '', formKey: '', formType: 1, businessType: '', schemaText: '{"fields":[]}' })
  dialog.visible = true
}
function openEdit(row) {
  dialog.id = row.id
  Object.assign(form, {
    formName: row.formName, formKey: row.formKey, formType: row.formType,
    businessType: row.businessType || '', schemaText: pretty(row.formSchema)
  })
  dialog.visible = true
}
function pretty(value) {
  if (!value) return '{"fields":[]}'
  if (typeof value === 'string') {
    try { return JSON.stringify(JSON.parse(value), null, 2) } catch { return value }
  }
  return JSON.stringify(value, null, 2)
}
async function submit() {
  let schema
  try { schema = JSON.parse(form.schemaText || '{}') } catch { ElMessage.error('字段配置不是合法 JSON'); return }
  const payload = { formName: form.formName, formKey: form.formKey, formType: form.formType, businessType: form.businessType, formSchema: schema, status: 0 }
  if (dialog.id) await updateForm(dialog.id, payload)
  else await addForm(payload)
  ElMessage.success('保存成功')
  dialog.visible = false
  load()
}
async function onDelete(row) {
  await ElMessageBox.confirm(`确定删除表单「${row.formName}」吗？`, '提示', { type: 'warning' })
  await deleteForm(row.id)
  load()
}
onMounted(load)
</script>
