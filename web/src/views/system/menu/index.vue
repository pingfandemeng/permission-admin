<template>
  <div class="page-wrap">
    <el-card class="layout-query" shadow="never">
    <el-form :inline="true" :model="query" @submit.prevent>
      <el-form-item label="菜单名称">
        <el-input v-model="query.menuName" placeholder="请输入菜单名称" clearable style="width: 160px" />
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="query.status" placeholder="全部" clearable style="width: 110px">
          <el-option label="正常" :value="0" />
          <el-option label="停用" :value="1" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" v-permission="'system:menu:list'" @click="loadTree">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>
    </el-card>

    <el-card shadow="never">
    <div class="toolbar">
      <el-button type="primary" v-permission="'system:menu:add'" @click="openAdd(null)">新增菜单</el-button>
    </div>

    <el-table
      :data="tree"
      row-key="id"
      border
      default-expand-all
      v-loading="loading"
      :tree-props="{ children: 'children' }"
    >
      <el-table-column prop="menuName" label="菜单名称" min-width="180" />
      <el-table-column label="类型" width="80">
        <template #default="{ row }">
          <el-tag :type="row.menuType === 'M' ? 'warning' : row.menuType === 'C' ? 'success' : 'info'" size="small">
            {{ row.menuType === 'M' ? '目录' : row.menuType === 'C' ? '菜单' : '按钮' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="icon" label="图标" width="80" />
      <el-table-column prop="path" label="路由地址" min-width="120" />
      <el-table-column prop="component" label="组件路径" min-width="160" />
      <el-table-column prop="perms" label="权限标识" min-width="170" />
      <el-table-column prop="sort" label="排序" width="70" />
      <el-table-column label="状态" width="80">
        <template #default="{ row }">
          <el-tag :type="row.status === 0 ? 'success' : 'info'" size="small">
            {{ row.status === 0 ? '正常' : '停用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="200" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" v-permission="'system:menu:add'" @click="openAdd(row)">新增子项</el-button>
          <el-button link type="primary" v-permission="'system:menu:edit'" @click="openEdit(row)">修改</el-button>
          <el-button link type="danger" v-permission="'system:menu:remove'" @click="onDelete(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
    </el-card>


    <!-- 新增/编辑弹窗 -->
    <el-dialog v-model="dialog.visible" :title="dialog.isEdit ? '修改菜单' : '新增菜单'" width="560px">
      <el-form ref="formRef" :model="form" :rules="formRules" label-width="100px">
        <el-form-item label="父级菜单" prop="parentId">
          <el-tree-select
            v-model="form.parentId"
            :data="parentOptions"
            check-strictly
            node-key="id"
            :props="{ label: 'menuName', children: 'children' }"
            placeholder="不选则为顶级"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="菜单类型" prop="menuType">
          <el-radio-group v-model="form.menuType">
            <el-radio label="M">目录</el-radio>
            <el-radio label="C">菜单</el-radio>
            <el-radio label="F">按钮</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="菜单名称" prop="menuName">
          <el-input v-model="form.menuName" placeholder="请输入菜单名称" />
        </el-form-item>
        <el-form-item v-if="form.menuType !== 'F'" label="图标" prop="icon">
          <el-input v-model="form.icon" placeholder="Element Plus 图标名，如 User / Setting" />
        </el-form-item>
        <el-form-item v-if="form.menuType !== 'F'" label="路由地址" prop="path">
          <el-input v-model="form.path" placeholder="如 system 或 user" />
        </el-form-item>
        <el-form-item v-if="form.menuType === 'C'" label="组件路径" prop="component">
          <el-input v-model="form.component" placeholder="如 system/user/index" />
        </el-form-item>
        <el-form-item v-if="form.menuType !== 'M'" label="权限标识" prop="perms">
          <el-input v-model="form.perms" placeholder="如 system:user:list" />
        </el-form-item>
        <el-form-item v-if="form.menuType !== 'F'" label="显示状态" prop="visible">
          <el-radio-group v-model="form.visible">
            <el-radio :label="0">显示</el-radio>
            <el-radio :label="1">隐藏</el-radio>
          </el-radio-group>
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
      </el-form>
      <template #footer>
        <el-button @click="dialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitForm">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listMenus, getMenu, addMenu, updateMenu, deleteMenu } from '@/api/menu'

const loading = ref(false)
const submitting = ref(false)
const tree = ref([])
const query = reactive({ menuName: '', status: undefined })

const dialog = reactive({ visible: false, isEdit: false, id: null })
const formRef = ref()
const form = reactive({
  parentId: 0,
  menuName: '',
  menuType: 'C',
  path: '',
  component: '',
  perms: '',
  icon: '',
  sort: 0,
  visible: 0,
  status: 0
})

const formRules = {
  menuName: [{ required: true, message: '请输入菜单名称', trigger: 'blur' }],
  menuType: [{ required: true, message: '请选择菜单类型', trigger: 'change' }],
  path: [
    {
      validator: (rule, value, callback) => {
        if (form.menuType !== 'F' && !value) return callback(new Error('请填写路由地址'))
        callback()
      },
      trigger: 'blur'
    }
  ],
  component: [
    {
      validator: (rule, value, callback) => {
        if (form.menuType === 'C' && !value) return callback(new Error('请填写组件路径'))
        callback()
      },
      trigger: 'blur'
    }
  ],
  perms: [
    {
      validator: (rule, value, callback) => {
        if (form.menuType === 'F' && !value) return callback(new Error('请填写权限标识'))
        callback()
      },
      trigger: 'blur'
    }
  ]
}

// 父级选项：excludeButtons 排除按钮节点
const parentOptions = computed(() => {
  const filterNodes = (nodes) =>
    nodes
      .filter((n) => n.menuType !== 'F')
      .map((n) => ({ ...n, children: filterNodes(n.children || []) }))
  const root = [{ id: 0, menuName: '顶级菜单', children: filterNodes(tree.value) }]
  return root
})

async function loadTree() {
  loading.value = true
  try {
    tree.value = await listMenus({ menuName: query.menuName || undefined, status: query.status })
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  query.menuName = ''
  query.status = undefined
  loadTree()
}

function openAdd(parent) {
  Object.assign(form, {
    parentId: parent ? parent.id : 0,
    menuName: '',
    menuType: parent && parent.menuType === 'C' ? 'F' : parent && parent.menuType === 'M' ? 'C' : 'M',
    path: '',
    component: '',
    perms: '',
    icon: '',
    sort: 0,
    visible: 0,
    status: 0
  })
  dialog.isEdit = false
  dialog.id = null
  formRef.value?.clearValidate()
  dialog.visible = true
}

async function openEdit(row) {
  const data = await getMenu(row.id)
  Object.assign(form, {
    parentId: data.parentId || 0,
    menuName: data.menuName,
    menuType: data.menuType,
    path: data.path || '',
    component: data.component || '',
    perms: data.perms || '',
    icon: data.icon || '',
    sort: data.sort,
    visible: data.visible,
    status: data.status
  })
  dialog.isEdit = true
  dialog.id = row.id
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
      await updateMenu(dialog.id, { ...form })
      ElMessage.success('修改成功')
    } else {
      await addMenu({ ...form })
      ElMessage.success('新增成功')
    }
    dialog.visible = false
    loadTree()
  } finally {
    submitting.value = false
  }
}

async function onDelete(row) {
  try {
    await ElMessageBox.confirm(`确定删除菜单「${row.menuName}」吗？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  await deleteMenu(row.id)
  ElMessage.success('删除成功')
  loadTree()
}

onMounted(() => loadTree())
</script>

<style scoped>
.toolbar {
  margin-bottom: 12px;
}
</style>
