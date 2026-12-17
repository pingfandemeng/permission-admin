<template>
  <div class="page-wrap">
    <el-card class="layout-query" shadow="never">
    <el-form :inline="true" :model="query" @submit.prevent>
      <el-form-item label="参数名称">
        <el-input v-model="query.configName" placeholder="参数名称" clearable style="width: 160px" />
      </el-form-item>
      <el-form-item label="参数键名">
        <el-input v-model="query.configKey" placeholder="参数键名" clearable style="width: 180px" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="load">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>
    </el-card>

    <el-card shadow="never">
    <div class="toolbar">
      <el-button type="primary" v-permission="'system:config:add'" @click="openAdd">新增参数</el-button>
      <span class="tip">内置参数（标签「内置」）不允许删除，可修改键值；修改后立即生效（Redis 缓存同步）</span>
    </div>

    <el-table :data="rows" border v-loading="loading">
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column prop="configName" label="参数名称" min-width="160" />
      <el-table-column prop="configKey" label="参数键名" min-width="190" />
      <el-table-column prop="configValue" label="参数键值" width="140" />
      <el-table-column label="内置" width="80">
        <template #default="{ row }">
          <el-tag v-if="row.configType === 1" type="warning" size="small">内置</el-tag>
          <span v-else>—</span>
        </template>
      </el-table-column>
      <el-table-column prop="remark" label="说明" min-width="220" show-overflow-tooltip />
      <el-table-column label="更新时间" width="170">
        <template #default="{ row }">{{ formatDateTime(row.updateTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="150" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" v-permission="'system:config:edit'" @click="openEdit(row)">修改</el-button>
          <el-button link type="danger" v-permission="'system:config:remove'" @click="onDelete(row)">删除</el-button>
        </template>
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


    <el-dialog v-model="dialog.visible" :title="dialog.isEdit ? '修改参数' : '新增参数'" width="500px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="参数名称" prop="configName">
          <el-input v-model="form.configName" placeholder="如 日志保留天数" />
        </el-form-item>
        <el-form-item label="参数键名" prop="configKey">
          <el-input v-model="form.configKey" placeholder="如 sys.log.retentionDays" :disabled="dialog.isEdit && dialog.builtin" />
        </el-form-item>
        <el-form-item label="参数键值" prop="configValue">
          <el-input v-model="form.configValue" placeholder="参数值" />
        </el-form-item>
        <el-form-item label="说明" prop="remark">
          <el-input v-model="form.remark" type="textarea" :rows="2" maxlength="255" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { formatDateTime } from '@/utils/date'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listConfigs, getConfig, addConfig, updateConfig, deleteConfigs } from '@/api/config'

const loading = ref(false)
const submitting = ref(false)
const rows = ref([])
const total = ref(0)
const query = reactive({ pageNum: 1, pageSize: 10, configName: '', configKey: '' })
const dialog = reactive({ visible: false, isEdit: false, id: null, builtin: false })
const formRef = ref()
const form = reactive({ configName: '', configKey: '', configValue: '', remark: '' })
const rules = {
  configName: [{ required: true, message: '请输入参数名称', trigger: 'blur' }],
  configKey: [
    { required: true, message: '请输入参数键名', trigger: 'blur' },
    { pattern: /^[a-zA-Z][a-zA-Z0-9_.-]*$/, message: '只能包含字母、数字、点、下划线、横线，且以字母开头', trigger: 'blur' }
  ],
  configValue: [{ required: true, message: '请输入参数键值', trigger: 'blur' }]
}

async function load() {
  loading.value = true
  try {
    const params = { ...query }
    Object.keys(params).forEach((k) => {
      if (params[k] === '' || params[k] === undefined || params[k] === null) delete params[k]
    })
    const data = await listConfigs(params)
    rows.value = data.rows || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}
function resetQuery() {
  Object.assign(query, { pageNum: 1, configName: '', configKey: '' })
  load()
}
function openAdd() {
  Object.assign(form, { configName: '', configKey: '', configValue: '', remark: '' })
  dialog.isEdit = false
  dialog.id = null
  dialog.builtin = false
  dialog.visible = true
}
async function openEdit(row) {
  const data = await getConfig(row.id)
  Object.assign(form, {
    configName: data.configName,
    configKey: data.configKey,
    configValue: data.configValue,
    remark: data.remark
  })
  dialog.isEdit = true
  dialog.id = row.id
  dialog.builtin = data.configType === 1
  dialog.visible = true
}
async function submit() {
  try {
    await formRef.value.validate()
  } catch {
    return
  }
  submitting.value = true
  try {
    if (dialog.isEdit) {
      await updateConfig(dialog.id, { ...form })
      ElMessage.success('修改成功')
    } else {
      await addConfig({ ...form })
      ElMessage.success('新增成功')
    }
    dialog.visible = false
    load()
  } finally {
    submitting.value = false
  }
}
async function onDelete(row) {
  try {
    await ElMessageBox.confirm(`确定删除参数「${row.configName}」吗？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  await deleteConfigs(row.id)
  ElMessage.success('删除成功')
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
.pager {
  margin-top: 14px;
  justify-content: flex-end;
}
</style>
