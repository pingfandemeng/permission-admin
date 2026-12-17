<template>
  <div class="page-wrap">
    <el-card class="layout-query" shadow="never">
    <el-form :inline="true" :model="query" @submit.prevent>
      <el-form-item label="角色名称">
        <el-input v-model="query.roleName" placeholder="请输入角色名称" clearable style="width: 160px" />
      </el-form-item>
      <el-form-item label="角色标识">
        <el-input v-model="query.roleKey" placeholder="请输入角色标识" clearable style="width: 160px" />
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="query.status" placeholder="全部" clearable style="width: 110px">
          <el-option label="正常" :value="0" />
          <el-option label="停用" :value="1" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" v-permission="'system:role:list'" @click="loadList">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>
    </el-card>

    <el-card shadow="never">
    <div class="toolbar">
      <el-button type="primary" v-permission="'system:role:add'" @click="openAdd">新增角色</el-button>
      <el-button type="danger" :disabled="!selection.length" v-permission="'system:role:remove'" @click="onBatchDelete">
        批量删除
      </el-button>
    </div>

    <el-table :data="rows" border v-loading="loading" @selection-change="(s) => (selection = s)">
      <el-table-column type="selection" width="50" />
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column prop="roleName" label="角色名称" width="160" />
      <el-table-column prop="roleKey" label="角色标识" width="150" />
      <el-table-column prop="sort" label="排序" width="80" />
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="row.status === 0 ? 'success' : 'info'" size="small">
            {{ row.status === 0 ? '正常' : '停用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="remark" label="备注" min-width="150" />
      <el-table-column label="创建时间" width="170">
        <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="240" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" v-permission="'system:role:edit'" @click="openEdit(row)">修改</el-button>
          <el-button
            link
            type="primary"
            v-permission="'system:role:assign'"
            :disabled="row.roleKey === 'admin'"
            @click="openAssign(row)"
          >
            分配权限
          </el-button>
          <el-button link type="danger" v-permission="'system:role:remove'" @click="onDelete(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      class="pager"
      background
      layout="total, sizes, prev, pager, next, jumper"
      :total="total"
      :current-page="query.pageNum"
      :page-size="query.pageSize"
      :page-sizes="[10, 20, 50]"
      @current-change="(p) => { query.pageNum = p; loadList() }"
      @size-change="(s) => { query.pageSize = s; query.pageNum = 1; loadList() }"
    />
    </el-card>


    <!-- 新增/编辑弹窗 -->
    <el-dialog v-model="dialog.visible" :title="dialog.isEdit ? '修改角色' : '新增角色'" width="500px">
      <el-form ref="formRef" :model="form" :rules="formRules" label-width="90px">
        <el-form-item label="角色名称" prop="roleName">
          <el-input v-model="form.roleName" placeholder="请输入角色名称" />
        </el-form-item>
        <el-form-item label="角色标识" prop="roleKey">
          <el-input v-model="form.roleKey" :disabled="dialog.roleKey === 'admin'" placeholder="字母/数字/下划线，2~32位" />
        </el-form-item>
        <el-form-item label="排序" prop="sort">
          <el-input-number v-model="form.sort" :min="0" :max="9999" />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="form.status">
            <el-radio :label="0">正常</el-radio>
            <el-radio :label="1">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="form.remark" type="textarea" :rows="2" maxlength="255" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitForm">确定</el-button>
      </template>
    </el-dialog>

    <!-- 分配权限抽屉 -->
    <el-drawer v-model="assign.visible" title="分配权限" size="420px">
      <div class="flex-between mb-3">
        <span>角色：<b>{{ assign.roleName }}</b></span>
        <div>
          <el-button size="small" @click="setExpand(true)">展开全部</el-button>
          <el-button size="small" @click="setExpand(false)">收起全部</el-button>
        </div>
      </div>
      <el-tree
        ref="treeRef"
        :data="menuTree"
        show-checkbox
        node-key="id"
        :props="{ label: 'menuName', children: 'children' }"
        :default-expand-all="true"
        :check-strictly="false"
        style="max-height: 70vh; overflow: auto"
      >
        <template #default="{ data }">
          <span>{{ data.menuName }}</span>
          <el-tag size="small" type="info" style="margin-left: 6px">{{ typeLabel(data.menuType) }}</el-tag>
        </template>
      </el-tree>
      <template #footer>
        <el-button @click="assign.visible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitAssign">保存</el-button>
      </template>
    </el-drawer>
  </div>
</template>

<script setup>
import { nextTick, onMounted, reactive, ref } from 'vue'
import { formatDateTime } from '@/utils/date'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  listRoles,
  getRole,
  addRole,
  updateRole,
  deleteRoles,
  getRoleMenus,
  assignRoleMenus
} from '@/api/role'
import { listMenus } from '@/api/menu'

const loading = ref(false)
const submitting = ref(false)
const rows = ref([])
const total = ref(0)
const selection = ref([])
const menuTree = ref([])
const treeRef = ref()

const query = reactive({ pageNum: 1, pageSize: 10, roleName: '', roleKey: '', status: undefined })

const dialog = reactive({ visible: false, isEdit: false, id: null, roleKey: '' })
const formRef = ref()
const form = reactive({ roleName: '', roleKey: '', sort: 0, status: 0, remark: '' })

const formRules = {
  roleName: [{ required: true, message: '请输入角色名称', trigger: 'blur' }],
  roleKey: [{ required: true, message: '请输入角色标识', trigger: 'blur' }]
}

const assign = reactive({ visible: false, id: null, roleName: '' })

function typeLabel(type) {
  return type === 'M' ? '目录' : type === 'C' ? '菜单' : '按钮'
}

async function loadList() {
  loading.value = true
  try {
    const data = await listRoles(query)
    rows.value = data.rows || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  query.roleName = ''
  query.roleKey = ''
  query.status = undefined
  query.pageNum = 1
  loadList()
}

function openAdd() {
  Object.assign(form, { roleName: '', roleKey: '', sort: 0, status: 0, remark: '' })
  dialog.isEdit = false
  dialog.id = null
  dialog.roleKey = ''
  formRef.value?.clearValidate()
  dialog.visible = true
}

async function openEdit(row) {
  Object.assign(form, {
    roleName: row.roleName,
    roleKey: row.roleKey,
    sort: row.sort,
    status: row.status,
    remark: row.remark
  })
  dialog.isEdit = true
  dialog.id = row.id
  dialog.roleKey = row.roleKey
  formRef.value?.clearValidate()
  dialog.visible = true
}

async function submitForm() {
  try {
    await formRef.value.validate()
  } catch {
    return
  }
  submitting.value = true
  try {
    if (dialog.isEdit) {
      await updateRole(dialog.id, { ...form })
      ElMessage.success('修改成功')
    } else {
      await addRole({ ...form })
      ElMessage.success('新增成功')
    }
    dialog.visible = false
    loadList()
  } finally {
    submitting.value = false
  }
}

async function onDelete(row) {
  try {
    await ElMessageBox.confirm(`确定删除角色「${row.roleName}」吗？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  await deleteRoles(row.id)
  ElMessage.success('删除成功')
  loadList()
}

async function onBatchDelete() {
  const ids = selection.value.map((r) => r.id).join(',')
  try {
    await ElMessageBox.confirm(`确定删除选中的 ${selection.value.length} 个角色吗？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  await deleteRoles(ids)
  ElMessage.success('删除成功')
  loadList()
}

async function openAssign(row) {
  assign.id = row.id
  assign.roleName = row.roleName
  assign.visible = true
  try {
    if (!menuTree.value.length) {
      const tree = await listMenus()
      // 分配权限时按钮节点不展开子项也不影响勾选，原样使用即可
      menuTree.value = tree
    }
    const checked = await getRoleMenus(row.id)
    await nextTick()
    // 仅回显叶子节点：父节点由 el-tree 自动半选/全选
    const leafIds = collectLeafIds(menuTree.value).filter((id) => (checked || []).includes(id))
    treeRef.value?.setCheckedKeys(leafIds, false)
  } catch (e) {
    // 提示已由拦截器统一弹出
  }
}

function collectLeafIds(nodes) {
  const ids = []
  nodes.forEach((n) => {
    if (!n.children || !n.children.length) ids.push(n.id)
    else ids.push(...collectLeafIds(n.children))
  })
  return ids
}

function setExpand(expand) {
  const nodesMap = treeRef.value?.store?.nodesMap || {}
  Object.values(nodesMap).forEach((node) => {
    node.expanded = expand
  })
}

async function submitAssign() {
  const halfChecked = treeRef.value.getHalfCheckedKeys() || []
  const checked = treeRef.value.getCheckedKeys() || []
  const menuIds = Array.from(new Set([...halfChecked, ...checked]))
  submitting.value = true
  try {
    await assignRoleMenus(assign.id, menuIds)
    ElMessage.success('权限分配成功，该角色下用户需重新登录')
    assign.visible = false
  } finally {
    submitting.value = false
  }
}

onMounted(() => loadList())
</script>

<style scoped>
.toolbar {
  margin-bottom: 12px;
}
.pager {
  margin-top: 14px;
  justify-content: flex-end;
}
</style>
