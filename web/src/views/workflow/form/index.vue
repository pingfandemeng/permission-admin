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
        <el-table-column prop="formVersion" label="版本" width="80" />
        <el-table-column label="操作" width="220">
          <template #default="{ row }">
            <el-button link type="primary" v-permission="'workflow:form:edit'" @click="openDesigner(row)">设计</el-button>
            <el-button link type="primary" v-permission="'workflow:form:edit'" @click="openEdit(row)">修改</el-button>
            <el-button link type="danger" v-permission="'workflow:form:remove'" @click="onDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="dialog.visible" :title="dialog.id ? '修改表单' : '新增表单'" width="520px">
      <el-form :model="form" label-width="90px">
        <el-form-item label="表单名称"><el-input v-model="form.formName" /></el-form-item>
        <el-form-item label="表单标识"><el-input v-model="form.formKey" :disabled="!!dialog.id" /></el-form-item>
        <el-form-item label="表单类型">
          <el-radio-group v-model="form.formType">
            <el-radio :label="1">动态表单</el-radio>
            <el-radio :label="2">业务表单</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="业务类型"><el-input v-model="form.businessType" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submitMeta">确定</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="designer.visible" title="拖拽式表单设计器" width="1100px" top="4vh">
      <div class="designer">
        <div class="palette">
          <div class="palette-title">组件库</div>
          <div v-for="item in palette" :key="item.type" class="palette-item" draggable="true" @dragstart="onDragStart(item)">
            {{ item.label }}
          </div>
        </div>
        <div class="canvas" @dragover.prevent @drop="onDrop">
          <div class="canvas-title">表单画布（拖入组件，点击字段编辑属性）</div>
          <div
            v-for="(field, index) in fields"
            :key="field.fieldKey"
            class="canvas-item"
            :class="{ active: selectedIndex === index }"
            draggable="true"
            @click="selectedIndex = index"
            @dragstart="dragIndex = index"
            @dragover.prevent
            @drop.stop="onReorder(index)"
          >
            <span>{{ field.label }} <small>{{ field.fieldKey }}</small></span>
            <el-button link type="danger" @click.stop="removeField(index)">删除</el-button>
          </div>
          <el-empty v-if="!fields.length" description="从左侧拖入组件" />
        </div>
        <div class="props">
          <div class="palette-title">字段属性</div>
          <el-form v-if="selected" label-width="80px" size="small">
            <el-form-item label="标题"><el-input v-model="selected.label" /></el-form-item>
            <el-form-item label="标识"><el-input v-model="selected.fieldKey" /></el-form-item>
            <el-form-item label="必填"><el-switch v-model="selected.required" /></el-form-item>
            <el-form-item label="条件字段"><el-switch v-model="selected.conditionEnabled" /></el-form-item>
            <el-form-item v-if="['select','radio','checkbox'].includes(selected.type)" label="选项">
              <el-input v-model="optionText" type="textarea" :rows="4" placeholder="每行：显示名=值" />
            </el-form-item>
          </el-form>
          <el-empty v-else description="选择一个字段" />
          <div class="preview-title">预览</div>
          <WfFormRenderer :schema="{ fields }" :model-value="previewModel" />
        </div>
      </div>
      <template #footer>
        <el-button @click="designer.visible = false">取消</el-button>
        <el-button type="primary" @click="saveDesigner">保存设计</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { addForm, deleteForm, getForm, listForms, updateForm } from '@/api/workflow'
import WfFormRenderer from '@/components/WfFormRenderer.vue'

const palette = [
  { type: 'input', label: '单行文本' }, { type: 'textarea', label: '多行文本' },
  { type: 'number', label: '数字' }, { type: 'date', label: '日期' },
  { type: 'datetime', label: '日期时间' }, { type: 'select', label: '下拉选择' },
  { type: 'radio', label: '单选' }, { type: 'checkbox', label: '多选' },
  { type: 'switch', label: '开关' }, { type: 'user', label: '人员' },
  { type: 'dept', label: '部门' }, { type: 'post', label: '岗位' },
  { type: 'role', label: '角色' }, { type: 'group', label: '分组说明' }
]
const loading = ref(false)
const rows = ref([])
const dialog = reactive({ visible: false, id: null })
const designer = reactive({ visible: false, id: null, meta: null })
const form = reactive({ formName: '', formKey: '', formType: 1, businessType: '' })
const fields = ref([])
const selectedIndex = ref(-1)
const dragItem = ref(null)
const dragIndex = ref(-1)
const previewModel = reactive({})
const optionText = ref('')
const selected = computed(() => fields.value[selectedIndex.value] || null)

watch(selected, (field) => {
  optionText.value = (field?.options || []).map((o) => `${o.label}=${o.value}`).join('\n')
})
watch(optionText, (text) => {
  if (!selected.value) return
  selected.value.options = text.split('\n').map((line) => line.trim()).filter(Boolean).map((line) => {
    const [label, value] = line.split('=')
    return { label: label || value, value: value || label }
  })
})

async function load() {
  loading.value = true
  try {
    const data = await listForms({ pageNum: 1, pageSize: 50 })
    rows.value = data.rows || []
  } finally { loading.value = false }
}
function openAdd() {
  dialog.id = null
  Object.assign(form, { formName: '', formKey: '', formType: 1, businessType: '' })
  dialog.visible = true
}
function openEdit(row) {
  dialog.id = row.id
  Object.assign(form, { formName: row.formName, formKey: row.formKey, formType: row.formType, businessType: row.businessType || '' })
  dialog.visible = true
}
async function submitMeta() {
  const payload = { ...form, formSchema: { schemaVersion: 2, fields: [] }, status: 0 }
  if (dialog.id) {
    const detail = await getForm(dialog.id)
    payload.formSchema = parseSchema(detail.formSchema)
    await updateForm(dialog.id, payload)
  } else {
    await addForm(payload)
  }
  ElMessage.success('保存成功')
  dialog.visible = false
  load()
}
async function openDesigner(row) {
  const detail = await getForm(row.id)
  designer.id = row.id
  designer.meta = detail
  fields.value = parseSchema(detail.formSchema).fields || []
  selectedIndex.value = fields.value.length ? 0 : -1
  designer.visible = true
}
function parseSchema(raw) {
  if (!raw) return { fields: [] }
  if (typeof raw === 'string') {
    try { return JSON.parse(raw) } catch { return { fields: [] } }
  }
  return raw
}
function onDragStart(item) { dragItem.value = item }
function onDrop() {
  if (!dragItem.value) return
  const key = dragItem.value.type + Date.now().toString().slice(-6)
  fields.value.push({ fieldKey: key, label: dragItem.value.label, type: dragItem.value.type, required: false, span: 24, options: [] })
  selectedIndex.value = fields.value.length - 1
  dragItem.value = null
}
function onReorder(index) {
  if (dragIndex.value < 0 || dragIndex.value === index) return
  const moved = fields.value.splice(dragIndex.value, 1)[0]
  fields.value.splice(index, 0, moved)
  selectedIndex.value = index
  dragIndex.value = -1
}
function removeField(index) {
  fields.value.splice(index, 1)
  selectedIndex.value = Math.min(index, fields.value.length - 1)
}
async function saveDesigner() {
  const meta = designer.meta
  await updateForm(designer.id, {
    formName: meta.formName, formKey: meta.formKey, formType: meta.formType,
    businessType: meta.businessType, formSchema: { schemaVersion: 2, fields: fields.value }, status: meta.status
  })
  ElMessage.success('表单设计已保存')
  designer.visible = false
  load()
}
async function onDelete(row) {
  await ElMessageBox.confirm(`确定删除表单「${row.formName}」吗？`, '提示', { type: 'warning' })
  await deleteForm(row.id)
  load()
}
onMounted(load)
</script>

<style scoped>
.designer { display: grid; grid-template-columns: 160px 1fr 280px; gap: 12px; min-height: 520px; }
.palette, .canvas, .props { border: 1px solid #ebeef5; border-radius: 6px; padding: 10px; }
.palette-title, .canvas-title, .preview-title { font-weight: 600; margin-bottom: 8px; }
.palette-item, .canvas-item { padding: 8px; margin-bottom: 6px; background: #f5f7fa; border-radius: 4px; cursor: grab; display: flex; justify-content: space-between; }
.canvas-item.active { outline: 2px solid #409eff; }
.canvas-item small { color: #909399; margin-left: 6px; }
</style>
