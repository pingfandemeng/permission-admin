<template>
  <div class="page-wrap">
    <el-card shadow="never">
      <div class="toolbar">
        <el-button type="primary" @click="dialog.visible = true">新增委托</el-button>
      </div>
      <el-table :data="rows" border>
        <el-table-column prop="fromUserName" label="委托人" />
        <el-table-column prop="toUserName" label="受托人" />
        <el-table-column prop="processKey" label="流程" />
        <el-table-column prop="startTime" label="开始" width="170" />
        <el-table-column prop="endTime" label="结束" width="170" />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">{{ { 1: '生效', 2: '撤销', 3: '到期' }[row.status] }}</template>
        </el-table-column>
        <el-table-column label="操作" width="100">
          <template #default="{ row }">
            <el-button v-if="row.status === 1" link type="danger" @click="onRevoke(row)">撤销</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
    <el-dialog v-model="dialog.visible" title="新增委托" width="460px">
      <el-form :model="form" label-width="90px">
        <el-form-item label="受托人">
          <el-select v-model="form.toUserId" filterable style="width: 100%">
            <el-option v-for="u in users" :key="u.id" :label="u.name" :value="u.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="流程标识"><el-input v-model="form.processKey" placeholder="留空表示全部流程" /></el-form-item>
        <el-form-item label="开始时间"><el-date-picker v-model="form.startTime" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" style="width: 100%" /></el-form-item>
        <el-form-item label="结束时间"><el-date-picker v-model="form.endTime" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" style="width: 100%" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { addDelegation, listDelegations, revokeDelegation, workbenchUsers } from '@/api/workflow'

const rows = ref([])
const users = ref([])
const dialog = reactive({ visible: false })
const form = reactive({ toUserId: null, processKey: '', startTime: '', endTime: '' })
async function load() { rows.value = (await listDelegations()) || [] }
async function submit() {
  await addDelegation(form)
  ElMessage.success('委托已生效')
  dialog.visible = false
  load()
}
async function onRevoke(row) {
  await revokeDelegation(row.id)
  ElMessage.success('已撤销')
  load()
}
onMounted(async () => {
  users.value = (await workbenchUsers()) || []
  await load()
})
</script>
