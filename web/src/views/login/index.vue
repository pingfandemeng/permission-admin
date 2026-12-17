<template>
  <div class="login-page">
    <el-card class="login-card">
      <div class="login-title">
        <el-icon :size="28"><Lock /></el-icon>
        <h2>权限管理系统</h2>
      </div>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="0" @keyup.enter="onSubmit">
        <el-form-item prop="username">
          <el-input v-model="form.username" placeholder="请输入用户名" size="large" clearable>
            <template #prefix><el-icon><User /></el-icon></template>
          </el-input>
        </el-form-item>
        <el-form-item prop="password">
          <el-input
            v-model="form.password"
            type="password"
            placeholder="请输入密码"
            size="large"
            show-password
          >
            <template #prefix><el-icon><Lock /></el-icon></template>
          </el-input>
        </el-form-item>
        <el-form-item v-if="captchaEnabled" prop="code">
          <div class="captcha-row">
            <el-input v-model="form.code" placeholder="验证码" size="large" maxlength="4" clearable>
              <template #prefix><el-icon><Picture /></el-icon></template>
            </el-input>
            <img
              v-if="captchaImg"
              :src="captchaImg"
              class="captcha-img"
              title="点击刷新"
              @click="loadCaptcha"
            />
          </div>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" size="large" :loading="loading" class="login-btn" @click="onSubmit">
            登 录
          </el-button>
        </el-form-item>
      </el-form>
      <div class="tip">初始账号：admin / Admin@123（上线前请修改）</div>
    </el-card>

    <!-- 强制改密：登录后需先改密才能进入系统 -->
    <ForceChangePwd
      v-if="userStore.needChangePwd"
      :current-password="userStore.lastLoginPassword"
      :tip="userStore.needChangePwdTip"
    />
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getCaptcha, login, getMe } from '@/api/auth'
import { useUserStore } from '@/store/user'
import { generateRoutes } from '@/router'
import ForceChangePwd from '@/components/ForceChangePwd.vue'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()

const formRef = ref()
const loading = ref(false)
const captchaEnabled = ref(true)
const captchaImg = ref('')

const form = reactive({
  username: 'admin',
  password: '',
  code: '',
  uuid: ''
})

const rules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
  code: [{ required: false }]
}

async function loadCaptcha() {
  try {
    const data = await getCaptcha()
    captchaEnabled.value = data.enabled
    if (data.enabled) {
      captchaImg.value = data.img
      form.uuid = data.uuid
      form.code = ''
    }
  } catch (e) {
    // 忽略，登录时会提示
  }
}

async function onSubmit() {
  if (captchaEnabled.value && !form.code) {
    ElMessage.warning('请输入验证码')
    return
  }
  try {
    await formRef.value.validate()
  } catch {
    return
  }
  loading.value = true
  try {
    const data = await login({ ...form })
    userStore.setToken(data.token)
    userStore.lastLoginPassword = form.password
    // 强制改密：不进入系统，先弹出不可关闭的改密弹窗
    if (data.needChangePwd) {
      userStore.setNeedChangePwd(true, data.tip)
      ElMessage.warning(data.tip || '首次登录请先修改初始密码')
      return
    }
    const me = await getMe()
    userStore.setSession(me)
    if (me.needChangePwd) {
      userStore.setNeedChangePwd(true, '')
      ElMessage.warning('请先修改初始密码')
      return
    }
    generateRoutes(me.menus || [])
    ElMessage.success('登录成功')
    const redirect = route.query.redirect ? String(route.query.redirect) : '/dashboard'
    router.replace(redirect)
  } catch (e) {
    // 登录失败刷新验证码
    await loadCaptcha()
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  loadCaptcha()
})
</script>

<style scoped>
.login-page {
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, #2b5876 0%, #4e4376 100%);
}
.login-card {
  width: 400px;
  padding: 8px 12px 16px;
  border-radius: 12px;
}
.login-title {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  margin-bottom: 24px;
  color: #303133;
}
.login-title h2 {
  margin: 0;
  font-size: 20px;
}
.captcha-row {
  display: flex;
  gap: 10px;
  width: 100%;
  align-items: center;
}
.captcha-img {
  width: 120px;
  height: 40px;
  cursor: pointer;
  border-radius: 4px;
  border: 1px solid #dcdfe6;
  flex-shrink: 0;
}
.login-btn {
  width: 100%;
}
.tip {
  text-align: center;
  color: #909399;
  font-size: 12px;
}
</style>
