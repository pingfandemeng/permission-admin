<template>
  <div class="page-card">
    <el-tabs v-model="activeTab">
      <el-tab-pane label="基本资料" name="info">
        <el-form ref="infoRef" :model="info" :rules="infoRules" label-width="90px" style="max-width: 480px">
          <el-form-item label="用户名">
            <el-input v-model="info.username" disabled />
          </el-form-item>
          <el-form-item label="昵称" prop="nickname">
            <el-input v-model="info.nickname" />
          </el-form-item>
          <el-form-item label="邮箱" prop="email">
            <el-input v-model="info.email" />
          </el-form-item>
          <el-form-item label="手机号" prop="phone">
            <el-input v-model="info.phone" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="saving" @click="saveInfo">保存</el-button>
          </el-form-item>
        </el-form>
      </el-tab-pane>

      <el-tab-pane label="修改密码" name="password">
        <el-form ref="pwdRef" :model="pwd" :rules="pwdRules" label-width="90px" style="max-width: 480px">
          <el-form-item label="原密码" prop="oldPassword">
            <el-input v-model="pwd.oldPassword" type="password" show-password />
          </el-form-item>
          <el-form-item label="新密码" prop="newPassword">
            <el-input v-model="pwd.newPassword" type="password" show-password placeholder="6~64位，需满足密码策略" />
          </el-form-item>
          <el-form-item label="确认密码" prop="confirmPassword">
            <el-input v-model="pwd.confirmPassword" type="password" show-password />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="saving" @click="savePwd">保存</el-button>
          </el-form-item>
        </el-form>
        <p class="tip">修改密码成功后需要重新登录</p>
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getProfile, updateProfile, updatePassword } from '@/api/profile'
import { useUserStore } from '@/store/user'
import { resetDynamicRoutes } from '@/router'

const router = useRouter()
const userStore = useUserStore()
const activeTab = ref('info')
const saving = ref(false)

const infoRef = ref()
const info = reactive({ username: '', nickname: '', email: '', phone: '' })
const infoRules = {
  nickname: [{ required: true, message: '请输入昵称', trigger: 'blur' }],
  email: [{ type: 'email', message: '邮箱格式不正确', trigger: 'blur' }],
  phone: [{ pattern: /^$|^1[3-9]\d{9}$/, message: '手机号格式不正确', trigger: 'blur' }]
}

const pwdRef = ref()
const pwd = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })
const pwdRules = {
  oldPassword: [{ required: true, message: '请输入原密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 64, message: '密码长度需在 6~64 位之间', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (rule, value, callback) => {
        if (value !== pwd.newPassword) return callback(new Error('两次输入的密码不一致'))
        callback()
      },
      trigger: 'blur'
    }
  ]
}

async function load() {
  const data = await getProfile()
  Object.assign(info, {
    username: data.username || '',
    nickname: data.nickname || '',
    email: data.email || '',
    phone: data.phone || ''
  })
}

async function saveInfo() {
  try {
    await infoRef.value.validate()
  } catch {
    return
  }
  saving.value = true
  try {
    await updateProfile({ nickname: info.nickname, email: info.email, phone: info.phone })
    ElMessage.success('保存成功')
    userStore.userInfo.nickname = info.nickname
  } finally {
    saving.value = false
  }
}

async function savePwd() {
  try {
    await pwdRef.value.validate()
  } catch {
    return
  }
  saving.value = true
  try {
    await updatePassword({ oldPassword: pwd.oldPassword, newPassword: pwd.newPassword })
    ElMessage.success('密码修改成功，请重新登录')
    userStore.clearSession()
    resetDynamicRoutes()
    router.replace('/login')
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.tip {
  color: #909399;
  font-size: 12px;
  margin-left: 90px;
}
</style>
