<template>
  <div class="page-wrap">
    <el-card shadow="never">
      <el-table :data="rows" border v-loading="loading">
        <el-table-column prop="userName" label="用户" />
        <el-table-column prop="roleName" label="角色" />
        <el-table-column label="类型" width="90">
          <template #default="{ row }">{{ row.grantType === 2 ? '临时' : '永久' }}</template>
        </el-table-column>
        <el-table-column prop="expireTime" label="到期时间" width="170" />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">{{ { 1: '生效', 2: '到期', 3: '已回收' }[row.status] || row.status }}</template>
        </el-table-column>
        <el-table-column label="操作" width="100">
          <template #default="{ row }">
            <el-button v-if="row.status === 1" link type="danger" v-permission="'workflow:grant:revoke'" @click="onRevoke(row)">回收</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listGrants, revokeGrant } from '@/api/workflow'

const loading = ref(false)
const rows = ref([])
async function load() {
  loading.value = true
  try {
    const data = await listGrants({ pageNum: 1, pageSize: 50 })
    rows.value = data.rows || []
  } finally { loading.value = false }
}
async function onRevoke(row) {
  const { value } = await ElMessageBox.prompt('请填写回收原因', '提前回收', { inputPattern: /\S+/, inputErrorMessage: '原因不能为空' })
  await revokeGrant(row.id, { reason: value })
  ElMessage.success('已回收')
  load()
}
onMounted(load)
</script>
