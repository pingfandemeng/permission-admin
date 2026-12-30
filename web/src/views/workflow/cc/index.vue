<template>
  <div class="page-wrap">
    <el-card shadow="never">
      <el-table :data="rows" border v-loading="loading">
        <el-table-column prop="instanceNo" label="流程编号" width="160" />
        <el-table-column prop="title" label="标题" min-width="180" show-overflow-tooltip />
        <el-table-column prop="starterName" label="发起人" width="120" />
        <el-table-column label="阅读" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="row.isRead ? 'info' : 'danger'">{{ row.isRead ? '已读' : '未读' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="抄送时间" width="170">
          <template #default="{ row }">{{ formatDateTime(row.ccTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="100">
          <template #default="{ row }">
            <el-button link type="primary" @click="open(row)">查看</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination class="pager" background layout="total, prev, pager, next" :total="total"
        :current-page="query.pageNum" :page-size="query.pageSize"
        @current-change="(p) => { query.pageNum = p; load() }" />
    </el-card>
    <WfDetailDrawer ref="drawerRef" />
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { formatDateTime } from '@/utils/date'
import { myCc, readCc } from '@/api/workflow'
import WfDetailDrawer from '@/components/WfDetailDrawer.vue'

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const drawerRef = ref()
const query = reactive({ pageNum: 1, pageSize: 10 })

async function load() {
  loading.value = true
  try {
    const data = await myCc(query)
    rows.value = data.rows || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}
async function open(row) {
  if (!row.isRead) {
    await readCc(row.id)
    row.isRead = 1
  }
  drawerRef.value.open(row.instanceId)
}
onMounted(load)
</script>
