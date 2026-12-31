<template>
  <div class="page-wrap">
    <el-card shadow="never">
      <el-table :data="rows" border v-loading="loading">
        <el-table-column prop="title" label="标题" min-width="180" />
        <el-table-column prop="incidentType" label="类型" width="120" />
        <el-table-column prop="detail" label="原因" min-width="220" show-overflow-tooltip />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">{{ { 0: '待处理', 1: '处理中', 2: '已关闭' }[row.status] }}</template>
        </el-table-column>
        <el-table-column label="操作" width="220">
          <template #default="{ row }">
            <el-button v-if="row.status !== 2" link type="primary" @click="onClaim(row)">认领</el-button>
            <el-button v-if="row.status !== 2" link type="success" @click="onRetry(row)">重试</el-button>
            <el-button v-if="row.status !== 2" link type="danger" @click="onClose(row)">关闭</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { claimIncident, closeIncident, listIncidents, retryIncident } from '@/api/workflow'

const loading = ref(false)
const rows = ref([])
async function load() {
  loading.value = true
  try {
    const data = await listIncidents({ pageNum: 1, pageSize: 50 })
    rows.value = data.rows || []
  } finally { loading.value = false }
}
async function onClaim(row) { await claimIncident(row.id); ElMessage.success('已认领'); load() }
async function onRetry(row) { await retryIncident(row.id); ElMessage.success('已重试'); load() }
async function onClose(row) {
  const { value } = await ElMessageBox.prompt('请填写处理说明', '关闭异常', { inputPattern: /\S+/, inputErrorMessage: '说明不能为空' })
  await closeIncident(row.id, { reason: value })
  ElMessage.success('已关闭')
  load()
}
onMounted(load)
</script>
