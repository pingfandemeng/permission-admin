<template>
  <div class="page-wrap">
    <el-card shadow="never">
      <div class="toolbar">
        <el-button type="primary" v-permission="'workflow:category:add'" @click="openAdd">新增分类</el-button>
      </div>
      <el-table :data="rows" border v-loading="loading">
        <el-table-column prop="categoryName" label="分类名称" />
        <el-table-column prop="categoryCode" label="编码" />
        <el-table-column prop="sort" label="排序" width="80" />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">{{ row.status === 0 ? '正常' : '停用' }}</template>
        </el-table-column>
        <el-table-column prop="description" label="说明" show-overflow-tooltip />
        <el-table-column label="操作" width="160">
          <template #default="{ row }">
            <el-button link type="primary" v-permission="'workflow:category:edit'" @click="openEdit(row)">修改</el-button>
            <el-button link type="danger" v-permission="'workflow:category:remove'" @click="onDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
    <el-dialog v-model="dialog.visible" :title="dialog.id ? '修改分类' : '新增分类'" width="480px">
      <el-form :model="form" label-width="90px">
        <el-form-item label="分类名称"><el-input v-model="form.categoryName" /></el-form-item>
        <el-form-item label="分类编码"><el-input v-model="form.categoryCode" /></el-form-item>
        <el-form-item label="排序"><el-input-number v-model="form.sort" :min="0" /></el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="form.status">
            <el-radio :value="0">正常</el-radio>
            <el-radio :value="1">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="说明"><el-input v-model="form.description" /></el-form-item>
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
import { addCategory, deleteCategory, listCategories, updateCategory } from '@/api/workflow'

const loading = ref(false)
const rows = ref([])
const dialog = reactive({ visible: false, id: null })
const form = reactive({ categoryName: '', categoryCode: '', sort: 0, status: 0, description: '' })

async function load() {
  loading.value = true
  try { rows.value = (await listCategories()) || [] } finally { loading.value = false }
}
function openAdd() {
  dialog.id = null
  Object.assign(form, { categoryName: '', categoryCode: '', sort: 0, status: 0, description: '' })
  dialog.visible = true
}
function openEdit(row) {
  dialog.id = row.id
  Object.assign(form, row)
  dialog.visible = true
}
async function submit() {
  if (dialog.id) await updateCategory(dialog.id, form)
  else await addCategory(form)
  ElMessage.success('保存成功')
  dialog.visible = false
  load()
}
async function onDelete(row) {
  await ElMessageBox.confirm(`确定删除分类「${row.categoryName}」吗？`, '提示', { type: 'warning' })
  await deleteCategory(row.id)
  ElMessage.success('已删除')
  load()
}
onMounted(load)
</script>
