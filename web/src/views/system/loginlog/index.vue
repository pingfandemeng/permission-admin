<template>
  <div class="page-wrap">
    <el-card class="layout-query" shadow="never">
    <el-form :inline="true" :model="query" @submit.prevent>
      <el-form-item v-if="isSuperAdmin" label="账号">
        <el-input v-model="query.username" placeholder="登录账号" clearable style="width: 150px" />
      </el-form-item>
      <el-form-item label="IP">
        <el-input v-model="query.ipaddr" placeholder="登录IP" clearable style="width: 150px" />
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="query.status" placeholder="全部" clearable style="width: 110px">
          <el-option label="成功" :value="0" />
          <el-option label="失败" :value="1" />
        </el-select>
      </el-form-item>
      <el-form-item label="时间">
        <el-date-picker
          v-model="range"
          type="daterange"
          value-format="YYYY-MM-DD"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          style="width: 240px"
        />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="load">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>
    </el-card>

    <el-card shadow="never">
    <div class="toolbar">
      <el-button type="danger" :disabled="!selection.length" v-permission="'system:loginlog:remove'" @click="onDelete">
        删除选中
      </el-button>
      <el-button type="danger" plain v-permission="'system:loginlog:remove'" @click="onClean">清空登录日志</el-button>
      <span class="tip">日志保留天数可在「参数配置 → sys.log.retentionDays」调整，每天 02:00 自动清理</span>
      <span v-if="!isSuperAdmin" class="tip">当前账号仅可查看本人的登录日志</span>
    </div>

    <el-table :data="rows" border v-loading="loading" @selection-change="(s) => (selection = s)">
      <el-table-column type="selection" width="50" />
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column prop="username" label="账号" width="120" />
      <el-table-column prop="ipaddr" label="IP" width="140" />
      <el-table-column prop="loginLocation" label="地点" width="100" />
      <el-table-column prop="browser" label="浏览器" width="100" />
      <el-table-column prop="os" label="操作系统" width="100" />
      <el-table-column label="状态" width="80">
        <template #default="{ row }">
          <el-tag :type="row.status === 0 ? 'success' : 'danger'" size="small">
            {{ row.status === 0 ? '成功' : '失败' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="msg" label="提示消息" min-width="180" />
      <el-table-column label="登录时间" width="170">
        <template #default="{ row }">{{ formatDateTime(row.loginTime) }}</template>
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
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { formatDateTime } from '@/utils/date'
import { useUserStore } from '@/store/user'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listLoginLogs, deleteLoginLogs, cleanLoginLogs } from '@/api/log'

const userStore = useUserStore()
const isSuperAdmin = computed(() => (userStore.permissions || []).includes('*:*:*'))
const loading = ref(false)
const rows = ref([])
const total = ref(0)
const selection = ref([])
const range = ref([])
const query = reactive({ pageNum: 1, pageSize: 10, username: '', ipaddr: '', status: undefined })

async function load() {
  loading.value = true
  try {
    const params = { ...query }
    if (range.value && range.value.length === 2) {
      params.beginTime = range.value[0]
      params.endTime = range.value[1]
    }
    Object.keys(params).forEach((k) => {
      if (params[k] === '' || params[k] === undefined || params[k] === null) delete params[k]
    })
    const data = await listLoginLogs(params)
    rows.value = data.rows || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  Object.assign(query, { pageNum: 1, username: '', ipaddr: '', status: undefined })
  range.value = []
  load()
}

async function onDelete() {
  const ids = selection.value.map((r) => r.id).join(',')
  try {
    await ElMessageBox.confirm(`确定删除选中的 ${selection.value.length} 条登录日志吗？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  await deleteLoginLogs(ids)
  ElMessage.success('删除成功')
  load()
}

async function onClean() {
  try {
    await ElMessageBox.confirm('确定清空全部登录日志吗？此操作不可恢复', '提示', { type: 'warning' })
  } catch {
    return
  }
  await cleanLoginLogs()
  ElMessage.success('已清空')
  load()
}

onMounted(load)
</script>

<style scoped>
.toolbar {
  margin-bottom: 12px;
  display: flex;
  align-items: center;
  gap: 8px;
}
.tip {
  color: #909399;
  font-size: 12px;
  margin-left: 8px;
}
.pager {
  margin-top: 14px;
  justify-content: flex-end;
}
</style>
