<template>
  <div class="page-wrap">
    <el-row :gutter="16">
      <el-col :span="10">
        <el-card shadow="never">
          <div class="toolbar">
            <el-button type="primary" v-permission="'system:dept:add'" @click="openAdd(0)">新增根部门</el-button>
          </div>
          <el-tree :data="tree" node-key="id" default-expand-all :props="{ label: 'deptName', children: 'children' }" @node-click="onSelect" />
        </el-card>
      </el-col>
      <el-col :span="14">
        <el-card shadow="never">
          <template v-if="current">
            <h3>{{ current.deptName }}</h3>
            <p>编码：{{ current.deptCode }}　负责人：{{ (current.leaderNames || []).join('、') || '未设置' }}</p>
            <el-button v-permission="'system:dept:add'" @click="openAdd(current.id)">新增下级</el-button>
            <el-button v-permission="'system:dept:edit'" type="primary" @click="openEdit">修改</el-button>
            <el-button v-permission="'system:dept:remove'" type="danger" @click="onDelete">删除</el-button>
            <el-table :data="members" border style="margin-top: 16px">
              <el-table-column prop="username" label="账号" />
              <el-table-column prop="nickname" label="姓名" />
            </el-table>
          </template>
          <el-empty v-else description="请选择部门" />
        </el-card>
      </el-col>
    </el-row>
    <el-dialog v-model="dialog.visible" :title="dialog.id ? '修改部门' : '新增部门'" width="480px">
      <el-form :model="form" label-width="90px">
        <el-form-item label="部门名称"><el-input v-model="form.deptName" /></el-form-item>
        <el-form-item label="部门编码"><el-input v-model="form.deptCode" /></el-form-item>
        <el-form-item label="负责人">
          <el-select v-model="form.leaderIds" multiple filterable style="width: 100%">
            <el-option v-for="u in users" :key="u.id" :label="u.name" :value="u.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="排序"><el-input-number v-model="form.sort" /></el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="form.status"><el-radio :label="0">正常</el-radio><el-radio :label="1">停用</el-radio></el-radio-group>
        </el-form-item>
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
import { ElMessage, ElMessageBox } from 'element-plus'
import { addDept, deleteDept, deptMembers, deptTree, updateDept } from '@/api/org'
import { designerUsers } from '@/api/workflow'

const tree = ref([])
const current = ref(null)
const members = ref([])
const users = ref([])
const dialog = reactive({ visible: false, id: null })
const form = reactive({ parentId: 0, deptName: '', deptCode: '', leaderIds: [], sort: 0, status: 0 })

async function load() {
  tree.value = (await deptTree()) || []
}
async function onSelect(node) {
  current.value = node
  members.value = (await deptMembers(node.id)) || []
}
function openAdd(parentId) {
  dialog.id = null
  Object.assign(form, { parentId, deptName: '', deptCode: '', leaderIds: [], sort: 0, status: 0 })
  dialog.visible = true
}
function openEdit() {
  dialog.id = current.value.id
  Object.assign(form, {
    parentId: current.value.parentId, deptName: current.value.deptName, deptCode: current.value.deptCode,
    leaderIds: current.value.leaderIds || [], sort: current.value.sort || 0, status: current.value.status
  })
  dialog.visible = true
}
async function submit() {
  if (dialog.id) await updateDept(dialog.id, form)
  else await addDept(form)
  ElMessage.success('保存成功')
  dialog.visible = false
  await load()
}
async function onDelete() {
  await ElMessageBox.confirm(`确定删除部门「${current.value.deptName}」吗？`, '提示', { type: 'warning' })
  await deleteDept(current.value.id)
  current.value = null
  load()
}
onMounted(async () => {
  users.value = (await designerUsers()) || []
  await load()
})
</script>
