<template>
  <div class="page-wrap">
    <el-card shadow="never">
      <el-table :data="rows" border v-loading="loading">
        <el-table-column prop="instanceNo" label="流程编号" width="160" />
        <el-table-column prop="title" label="标题" min-width="180" show-overflow-tooltip />
        <el-table-column prop="processName" label="流程" width="140" />
        <el-table-column prop="starterName" label="发起人" width="120" />
        <el-table-column prop="nodeName" label="当前节点" width="140" />
        <el-table-column label="到达时间" width="170">
          <template #default="{ row }">{{ formatDateTime(row.receiveTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="100" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="open(row.instanceId)">处理</el-button>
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
import { todoTasks } from '@/api/workflow'
import WfDetailDrawer from '@/components/WfDetailDrawer.vue'

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const drawerRef = ref()
const query = reactive({ pageNum: 1, pageSize: 10 })

async function load() {
  loading.value = true
  try {
    const data = await todoTasks(query)
    rows.value = data.rows || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}
function open(id) { drawerRef.value.open(id) }
onMounted(load)
</script>
