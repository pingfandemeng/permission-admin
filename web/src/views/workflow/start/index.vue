<template>
  <div class="page-wrap">
    <el-card shadow="never">
      <el-empty v-if="!list.length" description="暂无可发起的流程" />
      <el-row :gutter="16">
        <el-col v-for="item in list" :key="item.id" :span="8">
          <el-card shadow="hover" class="flow-card" @click="openStart(item)">
            <div class="flow-name">{{ item.processName }}</div>
            <div class="flow-desc">{{ item.description || '点击发起审批' }}</div>
          </el-card>
        </el-col>
      </el-row>
    </el-card>

    <el-dialog v-model="dialog.visible" :title="dialog.title" width="640px">
      <el-form v-if="dialog.businessType === 'ROLE_APPLY'" ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="申请角色" prop="roleId">
          <el-select v-model="form.roleId" placeholder="请选择角色" style="width: 100%">
            <el-option v-for="role in roles" :key="role.id" :label="role.name" :value="role.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="申请原因" prop="reason">
          <el-input v-model="form.reason" type="textarea" :rows="3" maxlength="200" show-word-limit />
        </el-form-item>
        <el-form-item label="授权类型" prop="grantType">
          <el-radio-group v-model="form.grantType">
            <el-radio :label="1">永久授权</el-radio>
            <el-radio :label="2">临时授权</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="form.grantType === 2" label="到期时间" prop="expireTime">
          <el-date-picker v-model="form.expireTime" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" style="width: 100%" />
        </el-form-item>
      </el-form>
      <WfFormRenderer v-else v-model="dynamicForm" :schema="dialog.schema" :field-access="dialog.fieldAccess" :option-map="optionMap" />
      <template #footer>
        <el-button @click="dialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="dialog.loading" @click="submit">提交</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { applyRoles, startForm, startInstance, startableDefinitions, workbenchUsers } from '@/api/workflow'
import { deptOptions, postOptions } from '@/api/org'
import WfFormRenderer from '@/components/WfFormRenderer.vue'

const list = ref([])
const roles = ref([])
const formRef = ref()
const dialog = reactive({ visible: false, title: '', definitionId: null, definitionVersionId: null, businessType: '', schema: { fields: [] }, fieldAccess: {}, loading: false })
const form = reactive({ roleId: null, reason: '', grantType: 1, expireTime: '' })
const dynamicForm = ref({})
const optionMap = reactive({ role: [], user: [], dept: [], post: [] })
const rules = {
  roleId: [{ required: true, message: '请选择角色', trigger: 'change' }],
  reason: [{ required: true, message: '请填写申请原因', trigger: 'blur' }]
}

async function load() {
  list.value = (await startableDefinitions()) || []
}

async function openStart(item) {
  dialog.definitionId = item.id
  dialog.title = item.processName
  dialog.businessType = item.businessType
  form.roleId = null
  form.reason = ''
  form.grantType = 1
  form.expireTime = ''
  dynamicForm.value = {}
  const view = await startForm(item.id)
  dialog.definitionVersionId = view.definitionVersionId
  dialog.schema = view.formSchema || { fields: [] }
  dialog.fieldAccess = view.fieldAccess || {}
  if (item.businessType === 'ROLE_APPLY') {
    roles.value = (await applyRoles()) || []
  } else {
    optionMap.role = ((await applyRoles()) || []).map((r) => ({ label: r.name, value: r.id }))
    optionMap.user = ((await workbenchUsers()) || []).map((r) => ({ label: r.name, value: r.id }))
    optionMap.dept = ((await deptOptions()) || []).map((r) => ({ label: r.deptName, value: r.id }))
    optionMap.post = ((await postOptions()) || []).map((r) => ({ label: r.postName, value: r.id }))
  }
  dialog.visible = true
}

async function submit() {
  if (dialog.businessType === 'ROLE_APPLY') {
    await formRef.value.validate()
    if (form.grantType === 2 && !form.expireTime) {
      ElMessage.warning('临时授权请选择到期时间')
      return
    }
  }
  dialog.loading = true
  try {
    await startInstance({
      definitionId: dialog.definitionId,
      definitionVersionId: dialog.definitionVersionId,
      requestId: `${Date.now()}-${Math.random().toString(16).slice(2)}`,
      formData: dialog.businessType === 'ROLE_APPLY' ? { ...form } : { ...dynamicForm.value }
    })
    ElMessage.success('已提交审批')
    dialog.visible = false
  } finally {
    dialog.loading = false
  }
}

onMounted(load)
</script>

<style scoped>
.flow-card { cursor: pointer; margin-bottom: 16px; }
.flow-name { font-weight: 600; margin-bottom: 6px; }
.flow-desc { color: #909399; font-size: 13px; min-height: 36px; }
</style>
