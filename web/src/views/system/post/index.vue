<template>
  <div class="page-wrap">
    <el-card shadow="never">
      <div class="toolbar">
        <el-button type="primary" v-permission="'system:post:add'" @click="openAdd">新增岗位</el-button>
      </div>
      <el-table :data="rows" border v-loading="loading">
        <el-table-column prop="postName" label="岗位名称" />
        <el-table-column prop="postCode" label="编码" />
        <el-table-column prop="sort" label="排序" width="80" />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">{{ row.status === 0 ? '正常' : '停用' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="160">
          <template #default="{ row }">
            <el-button link type="primary" v-permission="'system:post:edit'" @click="openEdit(row)">修改</el-button>
            <el-button link type="danger" v-permission="'system:post:remove'" @click="onDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
    <el-dialog v-model="dialog.visible" :title="dialog.id ? '修改岗位' : '新增岗位'" width="420px">
      <el-form :model="form" label-width="90px">
        <el-form-item label="岗位名称"><el-input v-model="form.postName" /></el-form-item>
        <el-form-item label="岗位编码"><el-input v-model="form.postCode" /></el-form-item>
        <el-form-item label="排序"><el-input-number v-model="form.sort" /></el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="form.status"><el-radio :label="0">正常</el-radio><el-radio :label="1">停用</el-radio></el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { addPost, deletePost, listPosts, updatePost } from '@/api/org'

const loading = ref(false)
const rows = ref([])
const dialog = reactive({ visible: false, id: null })
const form = reactive({ postName: '', postCode: '', sort: 0, status: 0 })

async function load() {
  loading.value = true
  try {
    const data = await listPosts({ pageNum: 1, pageSize: 50 })
    rows.value = data.rows || []
  } finally { loading.value = false }
}
function openAdd() {
  dialog.id = null
  Object.assign(form, { postName: '', postCode: '', sort: 0, status: 0 })
  dialog.visible = true
}
function openEdit(row) {
  dialog.id = row.id
  Object.assign(form, { postName: row.postName, postCode: row.postCode, sort: row.sort, status: row.status })
  dialog.visible = true
}
async function submit() {
  if (dialog.id) await updatePost(dialog.id, form)
  else await addPost(form)
  ElMessage.success('保存成功')
  dialog.visible = false
  load()
}
async function onDelete(row) {
  await ElMessageBox.confirm(`确定删除岗位「${row.postName}」吗？`, '提示', { type: 'warning' })
  await deletePost(row.id)
  load()
}
onMounted(load)
</script>
