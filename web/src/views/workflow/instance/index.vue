<template>
  <div class="page-wrap">
    <el-card class="layout-query" shadow="never">
      <el-form :inline="true" @submit.prevent>
        <el-form-item label="关键字">
          <el-input v-model="query.keyword" placeholder="标题或编号" clearable style="width: 180px" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="load">查询</el-button>
        </el-form-item>
      </el-form>
    </el-card>
    <el-card shadow="never">
      <el-table :data="rows" border v-loading="loading">
        <el-table-column prop="instanceNo" label="流程编号" width="160" />
        <el-table-column prop="title" label="标题" min-width="180" show-overflow-tooltip />
        <el-table-column prop="starterName" label="发起人" width="120" />
        <el-table-column prop="currentNodeName" label="当前节点" width="140" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">{{ statusText(row.status) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="160">
          <template #default="{ row }">
            <el-button link type="primary" @click="drawerRef.open(row.id)">查看</el-button>
            <el-button v-if="row.status === 1 || row.status === 7" link type="danger" v-permission="'workflow:instance:terminate'" @click="onTerminate(row)">终止</el-button>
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
import { ElMessage, ElMessageBox } from 'element-plus'
import { listInstances, terminateInstance } from '@/api/workflow'
import WfDetailDrawer from '@/components/WfDetailDrawer.vue'

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const drawerRef = ref()
const query = reactive({ pageNum: 1, pageSize: 10, keyword: '' })
function statusText(status) {
  return { 1: '审批中', 2: '已通过', 3: '已拒绝', 4: '已撤回', 6: '已终止', 7: '异常' }[status] || status
}
async function load() {
  loading.value = true
  try {
    const data = await listInstances(query)
    rows.value = data.rows || []
    total.value = data.total || 0
  } finally { loading.value = false }
}
async function onTerminate(row) {
  const { value } = await ElMessageBox.prompt('请填写终止原因', '终止流程', { inputPattern: /\S+/, inputErrorMessage: '原因不能为空' })
  await terminateInstance(row.id, { reason: value })
  ElMessage.success('已终止')
  load()
}
onMounted(load)
</script>
