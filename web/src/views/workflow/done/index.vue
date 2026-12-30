<template>
  <div class="page-wrap">
    <el-card shadow="never">
      <el-table :data="rows" border v-loading="loading">
        <el-table-column prop="instanceNo" label="流程编号" width="160" />
        <el-table-column prop="title" label="标题" min-width="180" show-overflow-tooltip />
        <el-table-column prop="nodeName" label="处理节点" width="140" />
        <el-table-column label="结果" width="90">
          <template #default="{ row }">{{ row.result === 1 ? '同意' : '拒绝' }}</template>
        </el-table-column>
        <el-table-column prop="opinion" label="意见" min-width="140" show-overflow-tooltip />
        <el-table-column label="处理时间" width="170">
          <template #default="{ row }">{{ formatDateTime(row.handleTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="100">
          <template #default="{ row }">
            <el-button link type="primary" @click="drawerRef.open(row.instanceId)">查看</el-button>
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
import { doneTasks } from '@/api/workflow'
import WfDetailDrawer from '@/components/WfDetailDrawer.vue'

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const drawerRef = ref()
const query = reactive({ pageNum: 1, pageSize: 10 })

async function load() {
  loading.value = true
  try {
    const data = await doneTasks(query)
    rows.value = data.rows || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}
onMounted(load)
</script>
