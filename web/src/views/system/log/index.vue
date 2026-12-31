<template>
  <div class="page-wrap">
    <el-card class="layout-query" shadow="never">
    <el-form :inline="true" :model="operQuery" @submit.prevent>
      <el-form-item label="模块">
        <el-input v-model="operQuery.title" placeholder="模块标题" clearable style="width: 140px" />
      </el-form-item>
      <el-form-item v-if="isSuperAdmin" label="操作人">
        <el-input v-model="operQuery.operName" placeholder="操作人账号" clearable style="width: 140px" />
      </el-form-item>
      <el-form-item label="类型">
        <el-select v-model="operQuery.businessType" placeholder="全部" clearable style="width: 110px">
          <el-option v-for="(label, value) in businessTypes" :key="value" :label="label" :value="Number(value)" />
        </el-select>
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="operQuery.status" placeholder="全部" clearable style="width: 100px">
          <el-option label="成功" :value="0" />
          <el-option label="失败" :value="1" />
        </el-select>
      </el-form-item>
      <el-form-item label="时间">
        <el-date-picker
          v-model="operRange"
          type="daterange"
          value-format="YYYY-MM-DD"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          style="width: 240px"
        />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="loadOper">查询</el-button>
        <el-button @click="resetOper">重置</el-button>
      </el-form-item>
    </el-form>
    </el-card>

    <el-card shadow="never">
    <div class="toolbar">
      <el-button type="danger" :disabled="!operSelection.length" v-permission="'system:log:remove'" @click="onDeleteOper">
        删除选中
      </el-button>
      <el-button type="danger" plain v-permission="'system:log:remove'" @click="onCleanOper">清空日志</el-button>
      <span class="tip">登录日志已独立至「系统管理 → 登录日志」页面</span>
      <span v-if="!isSuperAdmin" class="tip">当前账号仅可查看本人的操作日志</span>
    </div>

    <el-table :data="operRows" border v-loading="operLoading" @selection-change="(s) => (operSelection = s)">
      <el-table-column type="selection" width="50" />
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column prop="title" label="模块" width="110" />
      <el-table-column label="类型" width="80">
        <template #default="{ row }">{{ businessTypes[row.businessType] || '其他' }}</template>
      </el-table-column>
      <el-table-column prop="operName" label="操作人" width="100" />
      <el-table-column prop="requestMethod" label="方法" width="80" />
      <el-table-column prop="requestUrl" label="请求地址" min-width="180" show-overflow-tooltip />
      <el-table-column prop="operIp" label="IP" width="130" />
      <el-table-column label="状态" width="80">
        <template #default="{ row }">
          <el-tag :type="row.status === 0 ? 'success' : 'danger'" size="small">
            {{ row.status === 0 ? '成功' : '失败' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="costTime" label="耗时(ms)" width="90" />
      <el-table-column label="操作时间" width="170">
        <template #default="{ row }">{{ formatDateTime(row.operTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="80" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="showOperDetail(row)">详情</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      class="pager"
      background
      layout="total, sizes, prev, pager, next"
      :total="operTotal"
      :current-page="operQuery.pageNum"
      :page-size="operQuery.pageSize"
      :page-sizes="[10, 20, 50]"
      @current-change="(p) => { operQuery.pageNum = p; loadOper() }"
      @size-change="(s) => { operQuery.pageSize = s; operQuery.pageNum = 1; loadOper() }"
    />
    </el-card>


    <!-- 操作日志详情 -->
    <el-dialog v-model="detail.visible" title="操作日志详情" width="760px">
      <el-descriptions :column="1" border label-width="100px" class="log-detail">
        <el-descriptions-item label="模块">{{ detail.row.title }}</el-descriptions-item>
        <el-descriptions-item label="方法">
          <span :title="detail.row.method">{{ shortMethod(detail.row.method) }}</span>
        </el-descriptions-item>
        <el-descriptions-item label="请求">{{ detail.row.requestMethod }} {{ detail.row.requestUrl }}</el-descriptions-item>
        <el-descriptions-item label="操作人">{{ detail.row.operName }} ({{ detail.row.operIp }})</el-descriptions-item>
        <el-descriptions-item label="状态">
          {{ detail.row.status === 0 ? '成功' : '失败' }}
          <span v-if="detail.row.errorMsg">：{{ detail.row.errorMsg }}</span>
        </el-descriptions-item>
        <el-descriptions-item label="请求参数">
          <pre class="json-box">{{ prettyJson(detail.row.operParam) }}</pre>
        </el-descriptions-item>
        <el-descriptions-item label="返回结果">
          <pre class="json-box">{{ prettyJson(detail.row.jsonResult) }}</pre>
        </el-descriptions-item>
      </el-descriptions>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { formatDateTime } from '@/utils/date'
import { useUserStore } from '@/store/user'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listOperLogs, deleteOperLogs, cleanOperLogs } from '@/api/log'

const businessTypes = { 0: '其他', 1: '新增', 2: '修改', 3: '删除', 4: '授权', 5: '清空', 6: '审批办理' }
const userStore = useUserStore()
const isSuperAdmin = computed(() => (userStore.permissions || []).includes('*:*:*'))

const operLoading = ref(false)
const operRows = ref([])
const operTotal = ref(0)
const operSelection = ref([])
const operRange = ref([])
const operQuery = reactive({ pageNum: 1, pageSize: 10, title: '', operName: '', businessType: undefined, status: undefined })
const detail = reactive({ visible: false, row: {} })

async function loadOper() {
  operLoading.value = true
  try {
    const params = { ...operQuery }
    if (operRange.value && operRange.value.length === 2) {
      params.beginTime = operRange.value[0]
      params.endTime = operRange.value[1]
    }
    Object.keys(params).forEach((k) => {
      if (params[k] === '' || params[k] === undefined || params[k] === null) delete params[k]
    })
    const data = await listOperLogs(params)
    operRows.value = data.rows || []
    operTotal.value = data.total || 0
  } finally {
    operLoading.value = false
  }
}

function resetOper() {
  Object.assign(operQuery, { pageNum: 1, title: '', operName: '', businessType: undefined, status: undefined })
  operRange.value = []
  loadOper()
}

async function onDeleteOper() {
  const ids = operSelection.value.map((r) => r.id).join(',')
  try {
    await ElMessageBox.confirm(`确定删除选中的 ${operSelection.value.length} 条日志吗？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  await deleteOperLogs(ids)
  ElMessage.success('删除成功')
  loadOper()
}

async function onCleanOper() {
  try {
    await ElMessageBox.confirm('确定清空全部操作日志吗？此操作不可恢复', '提示', { type: 'warning' })
  } catch {
    return
  }
  await cleanOperLogs()
  ElMessage.success('已清空')
  loadOper()
}

function showOperDetail(row) {
  detail.row = row
  detail.visible = true
}

function shortMethod(method) {
  if (!method) return '—'
  const parts = String(method).split('.')
  return parts.length > 2 ? parts.slice(-2).join('.') : method
}

function prettyJson(text) {
  if (text === null || text === undefined || text === '') return '—'
  try {
    return JSON.stringify(typeof text === 'string' ? JSON.parse(text) : text, null, 2)
  } catch (e) {
    return String(text)
  }
}

onMounted(() => loadOper())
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
.pager {
  margin-top: 14px;
  justify-content: flex-end;
}
.json-box {
  margin: 0;
  white-space: pre-wrap;
  word-break: break-all;
  font-size: 12px;
  max-height: 240px;
  overflow: auto;
}
</style>
