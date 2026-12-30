<template>
  <!-- 首次登录 / 管理员重置密码后强制改密：不可关闭，不可点遮罩/ESC 关闭 -->
  <el-dialog
    :model-value="true"
    title="请修改初始密码"
    width="440px"
    :close-on-click-modal="false"
    :close-on-press-escape="false"
    :show-close="false"
  >
    <div class="tip-box">
      <el-icon><WarningFilled /></el-icon>
      <span>{{ tip || '为了账号安全，首次登录（或密码被重置后）必须修改密码后才能继续使用系统。' }}</span>
    </div>
    <el-form ref="formRef" :model="form" :rules="rules" label-width="90px" style="margin-top: 16px">
      <el-form-item v-if="!currentPassword" label="原密码" prop="oldPassword">
        <el-input v-model="form.oldPassword" type="password" show-password placeholder="请输入当前密码" />
      </el-form-item>
      <el-form-item label="新密码" prop="newPassword">
        <el-input v-model="form.newPassword" type="password" show-password placeholder="6~64位，需满足密码策略" />
      </el-form-item>
      <el-form-item label="确认密码" prop="confirmPassword">
        <el-input v-model="form.confirmPassword" type="password" show-password placeholder="请再次输入新密码" />
      </el-form-item>
    </el-form>
    <p class="hint">密码规则：6~64 位，不能包含用户名，不能是弱口令（如 123456），不能为连续或重复字符。</p>
    <template #footer>
      <el-button @click="onLogout">退出登录</el-button>
      <el-button type="primary" :loading="submitting" @click="submit">确认修改</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { updatePassword } from '@/api/profile'
import { logout } from '@/api/auth'
import { useUserStore } from '@/store/user'
import { useRouter } from 'vue-router'
import { resetDynamicRoutes } from '@/router'

const props = defineProps({
  tip: { type: String, default: '' },
  currentPassword: { type: String, default: '' }
})

const router = useRouter()
const userStore = useUserStore()
const submitting = ref(false)
const formRef = ref()
const form = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })

const rules = {
  oldPassword: [{ required: true, message: '请输入原密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 64, message: '密码长度需在 6~64 位之间', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (rule, value, callback) => {
        if (value !== form.newPassword) return callback(new Error('两次输入的密码不一致'))
        callback()
      },
      trigger: 'blur'
    }
  ]
}

async function submit() {
  try {
    await formRef.value.validate()
  } catch {
    return
  }
  submitting.value = true
  try {
    // 刚登录时沿用登录密码（保存在内存中）；刷新后拿不到，则要求用户手动输入原密码
    await updatePassword({
      oldPassword: props.currentPassword || form.oldPassword,
      newPassword: form.newPassword
    })
    ElMessage.success('密码修改成功，请重新登录')
    userStore.setNeedChangePwd(false)
    try {
      await logout()
    } catch {
      // 忽略登出失败
    }
    userStore.clearSession()
    resetDynamicRoutes()
    router.replace('/login')
  } finally {
    submitting.value = false
  }
}

async function onLogout() {
  try {
    await logout()
  } catch {
    // 忽略
  }
  userStore.setNeedChangePwd(false)
  userStore.clearSession()
  resetDynamicRoutes()
  router.replace('/login')
}
</script>

<style scoped>
.tip-box {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  color: #e6a23c;
  background: #fdf6ec;
  border: 1px solid #faecd8;
  border-radius: 6px;
  padding: 10px 12px;
  font-size: 13px;
  line-height: 1.6;
}
.hint {
  color: #909399;
  font-size: 12px;
  margin: 4px 0 0;
}
</style>
