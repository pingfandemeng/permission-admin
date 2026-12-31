<template>
  <div class="page-wrap">
    <!-- 搜索栏 -->
    <el-card class="layout-query" shadow="never">
      <el-form :inline="true" :model="query" @submit.prevent label-width="60px">
      <el-form-item label="用户名">
        <el-input v-model="query.username" placeholder="请输入用户名" clearable style="width: 160px" />
      </el-form-item>
      <el-form-item label="昵称">
        <el-input v-model="query.nickname" placeholder="请输入昵称" clearable style="width: 160px" />
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="query.status" placeholder="全部" clearable style="width: 110px">
          <el-option label="正常" :value="0" />
          <el-option label="停用" :value="1" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" v-permission="'system:user:list'" @click="loadList">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never">
      <div class="toolbar">
        <el-button type="primary" v-permission="'system:user:add'" @click="openAdd">新增用户</el-button>
        <el-button
          type="danger"
          :disabled="!selection.length"
          v-permission="'system:user:remove'"
          @click="onBatchDelete"
        >
          批量删除
        </el-button>
      </div>

      <!-- 表格 -->
      <el-table :data="rows" border v-loading="loading" class="layout-table" @selection-change="(s) => (selection = s)">
      <el-table-column type="selection" width="50" />
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column prop="username" label="用户名" width="130" />
      <el-table-column prop="nickname" label="昵称" min-width="120" />
      <el-table-column prop="email" label="邮箱" min-width="170" />
      <el-table-column prop="phone" label="手机号" width="130" />
      <el-table-column label="角色" min-width="150">
        <template #default="{ row }">
          <el-tag v-for="name in row.roleNames || []" :key="name" size="small" style="margin-right: 4px">
            {{ name }}
          </el-tag>
          <span v-if="!row.roleNames || !row.roleNames.length">—</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-switch
            v-permission="'system:user:edit'"
            :model-value="row.status === 0"
            :disabled="row.id === 1 || row.id === userStore.userInfo.id"
            @change="(val) => onStatusChange(row, val ? 0 : 1)"
          />
        </template>
      </el-table-column>
      <el-table-column label="登录状态" width="120">
        <template #default="{ row }">
          <el-tag v-if="row.locked" type="danger" size="small">已锁定 {{ row.lockRemainSeconds }}s</el-tag>
          <el-tag v-else type="success" size="small">正常</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="创建时间" width="170">
        <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="330" fixed="right">
        <template #default="{ row }">
          <el-button v-if="canManageUser(row)" link type="primary" v-permission="'system:user:edit'" @click="openEdit(row)">修改</el-button>
          <el-button v-if="row.locked" link type="success" v-permission="'system:user:unlock'" @click="onUnlock(row)">解锁</el-button>
          <el-button link type="primary" v-permission="'system:user:assignRole'" @click="openAssign(row)">分配角色</el-button>
          <el-button
            v-if="canResetPassword(row)"
            link
            type="warning"
            v-permission="'system:user:resetPwd'"
            @click="openResetPwd(row)"
          >重置密码</el-button>
          <el-button link type="danger" v-permission="'system:user:remove'" @click="onDelete(row)">删除</el-button>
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
    <el-dialog v-model="dialog.visible" :title="dialog.isEdit ? '修改用户' : '新增用户'" width="540px">
      <el-form ref="formRef" :model="form" :rules="formRules" label-width="90px">
        <el-form-item label="用户名" prop="username">
          <el-input v-model="form.username" :disabled="dialog.isEdit" placeholder="字母/数字/下划线，2~20位" />
        </el-form-item>
        <el-form-item v-if="!dialog.isEdit" label="密码" prop="password">
          <el-input v-model="form.password" type="password" show-password placeholder="6~64位，需满足密码策略" />
        </el-form-item>
        <el-form-item label="昵称" prop="nickname">
          <el-input v-model="form.nickname" placeholder="请输入昵称" />
        </el-form-item>
        <el-form-item label="邮箱" prop="email">
          <el-input v-model="form.email" placeholder="请输入邮箱" />
        </el-form-item>
        <el-form-item label="手机号" prop="phone">
          <el-input v-model="form.phone" placeholder="请输入手机号" />
        </el-form-item>
        <el-form-item label="主部门">
          <el-select v-model="form.deptId" clearable filterable placeholder="选择主部门" style="width: 100%">
            <el-option v-for="d in deptOptions" :key="d.id" :label="d.deptName" :value="d.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="岗位">
          <el-select v-model="form.postIds" multiple filterable placeholder="选择岗位" style="width: 100%">
            <el-option v-for="p in postOptions" :key="p.id" :label="p.postName" :value="p.id" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="!dialog.isEdit || userStore.hasPerm('system:user:assignRole')" label="角色" prop="roleIds">
          <el-select v-model="form.roleIds" multiple placeholder="选择角色" style="width: 100%">
            <el-option v-for="r in roleOptions" :key="r.id" :label="r.roleName" :value="r.id" />
          </el-select>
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

    <!-- 分配角色弹窗 -->
    <el-dialog v-model="assign.visible" title="分配角色" width="420px">
      <p>用户：<b>{{ assign.username }}</b></p>
      <el-select v-model="assign.roleIds" multiple placeholder="选择角色" style="width: 100%">
        <el-option v-for="r in roleOptions" :key="r.id" :label="r.roleName" :value="r.id" />
      </el-select>
      <template #footer>
        <el-button @click="assign.visible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitAssign">确定</el-button>
      </template>
    </el-dialog>

    <!-- 重置密码弹窗 -->
    <el-dialog v-model="reset.visible" title="重置密码" width="420px">
      <p>用户：<b>{{ reset.username }}</b></p>
      <el-input v-model="reset.password" type="password" show-password placeholder="新密码，需满足密码策略（6~64位）" />
      <template #footer>
        <el-button @click="reset.visible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitReset">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { formatDateTime } from '@/utils/date'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useUserStore } from '@/store/user'
import {
  unlockUser,
  listUsers,
  getUser,
  addUser,
  updateUser,
  deleteUsers,
  updateUserStatus,
  resetUserPassword,
  assignUserRoles,
  listRoleOptions
} from '@/api/user'
import { deptOptions as fetchDeptOptions, getUserOrg, postOptions as fetchPostOptions, saveUserOrg } from '@/api/org'

const userStore = useUserStore()
const loading = ref(false)
const submitting = ref(false)
const rows = ref([])
const total = ref(0)
const selection = ref([])
const roleOptions = ref([])
const deptOptions = ref([])
const postOptions = ref([])

const query = reactive({ pageNum: 1, pageSize: 10, username: '', nickname: '', status: undefined })

const dialog = reactive({ visible: false, isEdit: false, id: null })
const formRef = ref()
const form = reactive({
  username: '',
  password: '',
  nickname: '',
  email: '',
  phone: '',
  roleIds: [],
  deptId: null,
  postIds: [],
  status: 0,
  remark: ''
})

const formRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入初始密码', trigger: 'blur' }],
  nickname: [{ required: true, message: '请输入昵称', trigger: 'blur' }],
  email: [{ type: 'email', message: '邮箱格式不正确', trigger: 'blur' }],
  phone: [{ pattern: /^$|^1[3-9]\d{9}$/, message: '手机号格式不正确', trigger: 'blur' }]
}

const assign = reactive({ visible: false, id: null, username: '', roleIds: [] })
const reset = reactive({ visible: false, id: null, username: '', password: '' })

async function loadList() {
  loading.value = true
  try {
    const data = await listUsers(query)
    rows.value = data.rows || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  query.username = ''
  query.nickname = ''
  query.status = undefined
  query.pageNum = 1
  loadList()
}

function resetForm() {
  form.username = ''
  form.password = ''
  form.nickname = ''
  form.email = ''
  form.phone = ''
  form.roleIds = []
  form.deptId = null
  form.postIds = []
  form.status = 0
  form.remark = ''
  formRef.value?.clearValidate()
}

function openAdd() {
  resetForm()
  dialog.isEdit = false
  dialog.id = null
  dialog.visible = true
}

async function openEdit(row) {
  resetForm()
  dialog.isEdit = true
  dialog.id = row.id
  const data = await getUser(row.id)
  form.username = data.username
  form.nickname = data.nickname
  form.email = data.email
  form.phone = data.phone
  form.roleIds = data.roleIds || []
  form.status = data.status
  form.remark = data.remark
  const org = await getUserOrg(row.id)
  form.deptId = org?.deptId || null
  form.postIds = org?.postIds || []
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
      const payload = {
        nickname: form.nickname,
        email: form.email,
        phone: form.phone,
        remark: form.remark
      }
      // 无分配角色权限时不提交 roleIds，避免被后端 403 拒绝
      if (userStore.hasPerm('system:user:assignRole')) {
        payload.roleIds = form.roleIds
      }
      await updateUser(dialog.id, payload)
      await saveUserOrg(dialog.id, { deptId: form.deptId, postIds: form.postIds })
      ElMessage.success('修改成功')
    } else {
      const userId = await addUser({
        username: form.username,
        password: form.password,
        nickname: form.nickname,
        email: form.email,
        phone: form.phone,
        roleIds: form.roleIds,
        status: form.status,
        remark: form.remark
      })
      if (userId) await saveUserOrg(userId, { deptId: form.deptId, postIds: form.postIds })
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
    await ElMessageBox.confirm(`确定删除用户「${row.username}」吗？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  await deleteUsers(row.id)
  ElMessage.success('删除成功')
  loadList()
}

async function onBatchDelete() {
  const ids = selection.value.map((r) => r.id).join(',')
  try {
    await ElMessageBox.confirm(`确定删除选中的 ${selection.value.length} 个用户吗？`, '提示', {
      type: 'warning'
    })
  } catch {
    return
  }
  await deleteUsers(ids)
  ElMessage.success('删除成功')
  loadList()
}

async function onUnlock(row) {
  try {
    await ElMessageBox.confirm(`确定解除用户「${row.username}」的登录锁定吗？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  await unlockUser(row.id)
  ElMessage.success('已解锁')
  loadList()
}

async function onStatusChange(row, status) {
  try {
    await updateUserStatus(row.id, status)
    row.status = status
    ElMessage.success(status === 0 ? '已启用' : '已停用')
  } catch {
    // 失败则不改状态
  }
}

async function openAssign(row) {
  assign.id = row.id
  assign.username = row.username
  assign.roleIds = []
  assign.visible = true
  const data = await getUser(row.id)
  assign.roleIds = data.roleIds || []
}

async function submitAssign() {
  if (!assign.roleIds.length) {
    ElMessage.warning('请至少选择一个角色')
    return
  }
  submitting.value = true
  try {
    await assignUserRoles(assign.id, assign.roleIds)
    ElMessage.success('分配角色成功')
    assign.visible = false
    loadList()
  } finally {
    submitting.value = false
  }
}

function openResetPwd(row) {
  reset.id = row.id
  reset.username = row.username
  reset.password = ''
  reset.visible = true
}

async function submitReset() {
  if (!reset.password || reset.password.length < 6) {
    ElMessage.warning('密码长度需在 6~64 位之间，且需满足密码策略')
    return
  }
  submitting.value = true
  try {
    await resetUserPassword(reset.id, reset.password)
    ElMessage.success('重置密码成功，该用户需重新登录')
    reset.visible = false
  } finally {
    submitting.value = false
  }
}

function canManageUser(row) {
  const targetIsAdmin = row.id === 1 || row.username === 'admin' || (row.roleNames || []).includes('超级管理员')
  if (!targetIsAdmin) return true
  return userStore.roles.includes('admin') || userStore.userInfo?.id === 1
}

function canResetPassword(row) {
  return canManageUser(row)
}

async function loadRoleOptions() {
  if (!userStore.hasPerm(['system:user:add', 'system:user:assignRole', 'system:role:list'])) {
    roleOptions.value = []
    return
  }
  roleOptions.value = await listRoleOptions()
}

onMounted(async () => {
  loadList()
  loadRoleOptions()
  deptOptions.value = (await fetchDeptOptions()) || []
  postOptions.value = (await fetchPostOptions()) || []
})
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
