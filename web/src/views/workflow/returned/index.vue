<template>
  <div class="page-wrap">
    <el-card shadow="never">
      <el-table :data="rows" border v-loading="loading">
        <el-table-column prop="instanceNo" label="流程编号" width="160" />
        <el-table-column prop="title" label="标题" />
        <el-table-column label="状态" width="100">
          <template #default>已退回</template>
        </el-table-column>
        <el-table-column label="操作" width="100">
          <template #default="{ row }">
            <el-button link type="primary" @click="drawerRef.open(row.id)">修改</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
    <WfDetailDrawer ref="drawerRef" @changed="load" />
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { myInstances } from '@/api/workflow'
import WfDetailDrawer from '@/components/WfDetailDrawer.vue'

const loading = ref(false)
const rows = ref([])
const drawerRef = ref()
async function load() {
  loading.value = true
  try {
    const data = await myInstances({ pageNum: 1, pageSize: 50, status: 5 })
    rows.value = data.rows || []
  } finally { loading.value = false }
}
onMounted(load)
</script>
