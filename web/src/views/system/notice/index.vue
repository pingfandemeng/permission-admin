<template>
  <div class="page-wrap">
    <el-card class="layout-query" shadow="never">
    <el-form :inline="true" :model="query" @submit.prevent>
      <el-form-item label="公告标题">
        <el-input v-model="query.title" placeholder="公告标题" clearable style="width: 180px" />
      </el-form-item>
      <el-form-item label="类型">
        <el-select v-model="query.noticeType" placeholder="全部" clearable style="width: 130px">
          <el-option v-for="d in typeOptions" :key="d.value" :label="d.label" :value="Number(d.value)" />
        </el-select>
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="query.status" placeholder="全部" clearable style="width: 120px">
          <el-option label="正常" :value="0" />
          <el-option label="关闭" :value="1" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="load">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>
    </el-card>

    <el-card shadow="never">
    <div class="toolbar">
      <el-button type="primary" v-permission="'system:notice:add'" @click="openAdd">新增公告</el-button>
    </div>

    <el-table :data="rows" border v-loading="loading">
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column prop="title" label="标题" min-width="200" show-overflow-tooltip />
      <el-table-column label="类型" width="100">
        <template #default="{ row }">
          <el-tag :type="row.noticeType === 1 ? 'success' : 'info'" size="small">
            {{ row.noticeType === 1 ? '通知' : '公告' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="row.status === 0 ? 'primary' : 'danger'" size="small">
            {{ row.status === 0 ? '正常' : '关闭' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createBy" label="发布人" width="120" />
      <el-table-column label="创建时间" width="170">
        <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="200" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openView(row)">查看</el-button>
          <el-button link type="primary" v-permission="'system:notice:edit'" @click="openEdit(row)">修改</el-button>
          <el-button link type="danger" v-permission="'system:notice:remove'" @click="onDelete(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      class="pager"
      background
      layout="total, sizes, prev, pager, next"
      :total="total"
      :current-page="query.pageNum"
      :page-size="query.pageSize"
      :page-sizes="[10, 20, 50]"
      @current-change="(p) => { query.pageNum = p; load() }"
      @size-change="(s) => { query.pageSize = s; query.pageNum = 1; load() }"
    />
    </el-card>


    <!-- 新增/编辑 -->
    <el-dialog v-model="dialog.visible" :title="dialog.isEdit ? '修改公告' : '新增公告'" width="620px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="公告标题" prop="title">
          <el-input v-model="form.title" maxlength="100" show-word-limit placeholder="请输入标题" />
        </el-form-item>
        <el-form-item label="类型" prop="noticeType">
          <el-radio-group v-model="form.noticeType">
            <el-radio :value="1">通知</el-radio>
            <el-radio :value="2">公告</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="form.status">
            <el-radio :value="0">正常</el-radio>
            <el-radio :value="1">关闭</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="内容" prop="content">
          <el-input v-model="form.content" type="textarea" :rows="6" maxlength="2000" show-word-limit placeholder="请输入公告内容" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">确定</el-button>
      </template>
    </el-dialog>

    <!-- 查看 -->
    <el-dialog v-model="view.visible" :title="view.title" width="620px">
      <div class="view-meta">
        <el-tag size="small" :type="view.noticeType === 1 ? 'success' : 'info'">{{ view.noticeType === 1 ? '通知' : '公告' }}</el-tag>
        <span>{{ view.createBy }}</span>
        <span>{{ view.createTime }}</span>
      </div>
      <div class="view-content">{{ view.content }}</div>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { formatDateTime } from '@/utils/date'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listNotices, getNotice, addNotice, updateNotice, deleteNotices } from '@/api/notice'

const loading = ref(false)
const submitting = ref(false)
const rows = ref([])
const total = ref(0)
const typeOptions = ref([
  { label: '通知', value: '1' },
  { label: '公告', value: '2' }
])
const query = reactive({ pageNum: 1, pageSize: 10, title: '', noticeType: undefined, status: undefined })
const dialog = reactive({ visible: false, isEdit: false, id: null })
const formRef = ref()
const form = reactive({ title: '', noticeType: 1, status: 0, content: '' })
const rules = {
  title: [{ required: true, message: '请输入标题', trigger: 'blur' }],
  noticeType: [{ required: true, message: '请选择类型', trigger: 'change' }],
  content: [{ required: true, message: '请输入内容', trigger: 'blur' }]
}
const view = reactive({ visible: false, title: '', noticeType: 1, createBy: '', createTime: '', content: '' })

async function load() {
  loading.value = true
  try {
    const params = { ...query }
    Object.keys(params).forEach((k) => {
      if (params[k] === '' || params[k] === undefined || params[k] === null) delete params[k]
    })
    const data = await listNotices(params)
    rows.value = data.rows || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}
function resetQuery() {
  Object.assign(query, { pageNum: 1, title: '', noticeType: undefined, status: undefined })
  load()
}
function openAdd() {
  Object.assign(form, { title: '', noticeType: 1, status: 0, content: '' })
  dialog.isEdit = false
  dialog.id = null
  dialog.visible = true
}
async function openEdit(row) {
  const data = await getNotice(row.id)
  Object.assign(form, {
    title: data.title,
    noticeType: data.noticeType,
    status: data.status,
    content: data.content
  })
  dialog.isEdit = true
  dialog.id = row.id
  dialog.visible = true
}
async function openView(row) {
  const data = await getNotice(row.id)
  Object.assign(view, {
    visible: true,
    title: data.title,
    noticeType: data.noticeType,
    createBy: data.createBy || '-',
    createTime: formatDateTime(data.createTime || ''),
    content: data.content
  })
}
async function submit() {
  try {
    await formRef.value.validate()
  } catch {
    return
  }
  submitting.value = true
  try {
    if (dialog.isEdit) {
      await updateNotice(dialog.id, { ...form })
      ElMessage.success('修改成功')
    } else {
      await addNotice({ ...form })
      ElMessage.success('新增成功')
    }
    dialog.visible = false
    load()
  } finally {
    submitting.value = false
  }
}
async function onDelete(row) {
  try {
    await ElMessageBox.confirm(`确定删除公告「${row.title}」吗？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  await deleteNotices(row.id)
  ElMessage.success('删除成功')
  load()
}

onMounted(load)
</script>

<style scoped>
.toolbar {
  margin-bottom: 12px;
}
.pager {
  margin-top: 14px;
  justify-content: flex-end;
}
.view-meta {
  display: flex;
  align-items: center;
  gap: 12px;
  color: #909399;
  font-size: 13px;
  margin-bottom: 12px;
}
.view-content {
  white-space: pre-wrap;
  line-height: 1.7;
  color: #303133;
  padding: 12px;
  background: #f5f7fa;
  border-radius: 6px;
  min-height: 80px;
}
</style>
