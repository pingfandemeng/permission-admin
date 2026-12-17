<template>
  <div class="page-wrap">
    <el-card shadow="never">
    <div class="toolbar">
      <el-button type="primary" :loading="loading" @click="load">刷新</el-button>
      <span class="tip">在线会话存储在 Redis，用户退出登录/被踢下线/Token 过期后自动消失</span>
    </div>

    <el-table :data="rows" border v-loading="loading">
      <el-table-column label="账号" width="130">
        <template #default="{ row }">
          {{ row.username }}
          <el-tag v-if="row.current" size="small" type="success" style="margin-left: 4px">当前</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="nickname" label="昵称" width="130" />
      <el-table-column label="登录时间" width="170">
        <template #default="{ row }">{{ formatDateTime(row.loginTime) }}</template>
      </el-table-column>
      <el-table-column label="最近活跃时间" width="170">
        <template #default="{ row }">{{ formatDateTime(row.lastActiveTime) }}</template>
      </el-table-column>
      <el-table-column label="剩余有效期" width="130">
        <template #default="{ row }">{{ formatRemain(row.remainSeconds) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="120">
        <template #default="{ row }">
          <el-button
            v-if="!row.current"
            link
            type="danger"
            v-permission="'monitor:online:forceLogout'"
            @click="onForceLogout(row)"
          >
            强制下线
          </el-button>
          <span v-else class="muted">—</span>
        </template>
      </el-table-column>
    </el-table>
    </el-card>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listOnlineUsers, forceLogout } from '@/api/online'
import { formatDateTime } from '@/utils/date'

const loading = ref(false)
const rows = ref([])

async function load() {
  loading.value = true
  try {
    rows.value = (await listOnlineUsers()) || []
  } finally {
    loading.value = false
  }
}

function formatRemain(seconds) {
  if (!seconds || seconds < 0) return '已过期'
  const h = Math.floor(seconds / 3600)
  const m = Math.floor((seconds % 3600) / 60)
  const s = seconds % 60
  if (h > 0) return `${h}小时${m}分`
  if (m > 0) return `${m}分${s}秒`
  return `${s}秒`
}

async function onForceLogout(row) {
  try {
    await ElMessageBox.confirm(`确定将「${row.username}」的该会话强制下线吗？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  await forceLogout(row.tokenId)
  ElMessage.success('已强制下线')
  load()
}

onMounted(load)
</script>

<style scoped>
.toolbar {
  margin-bottom: 12px;
  display: flex;
  align-items: center;
  gap: 10px;
}
.tip {
  color: #909399;
  font-size: 12px;
}
.muted {
  color: #c0c4cc;
}
</style>
