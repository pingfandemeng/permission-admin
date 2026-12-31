<template>
  <div class="page-wrap">
    <el-card shadow="never">
      <el-table :data="rows" border v-loading="loading">
        <el-table-column prop="instanceNo" label="流程编号" width="160" />
        <el-table-column prop="title" label="标题" min-width="180" show-overflow-tooltip />
        <el-table-column prop="currentNodeName" label="当前节点" width="140" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">{{ statusText(row.status) }}</template>
        </el-table-column>
        <el-table-column label="发起时间" width="170">
          <template #default="{ row }">{{ formatDateTime(row.startTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="100">
          <template #default="{ row }">
            <el-button link type="primary" @click="drawerRef.open(row.id)">查看</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination class="pager" background layout="total, prev, pager, next" :total="total"
        :current-page="query.pageNum" :page-size="query.pageSize"
        @current-change="(p) => { query.pageNum = p; load() }" />
    </el-card>
    <WfDetailDrawer ref="drawerRef" @changed="load" />
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { formatDateTime } from '@/utils/date'
import { myInstances } from '@/api/workflow'
import WfDetailDrawer from '@/components/WfDetailDrawer.vue'

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const drawerRef = ref()
const query = reactive({ pageNum: 1, pageSize: 10 })
function statusText(status) {
  return { 1: '审批中', 2: '已通过', 3: '已拒绝', 4: '已撤回', 5: '已退回', 6: '已终止', 7: '异常' }[status] || status
}
async function load() {
  loading.value = true
  try {
    const data = await myInstances(query)
    rows.value = data.rows || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}
onMounted(load)
</script>
