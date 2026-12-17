<template>
  <div class="login-page">
    <!-- 品牌区 -->
    <div class="login-brand">
      <div class="brand-bg">
        <span class="circle circle-1"></span>
        <span class="circle circle-2"></span>
        <span class="circle circle-3"></span>
      </div>
      <div class="brand-content">
        <div class="brand-logo">
          <div class="logo-icon">
            <el-icon><Lock /></el-icon>
          </div>
          <h1 class="brand-title">权限管理系统</h1>
        </div>
        <p class="brand-slogan">RBAC 权限管理 · 让权限分配更简单</p>
        <p class="brand-desc">
          基于 Spring Boot 2.7 + Vue 3 + Element Plus 的企业级权限管理后台，
          支持用户/角色/菜单/按钮级权限控制、字典、参数、公告、日志与在线会话管理。
        </p>
        <div class="brand-features">
          <div class="feature-item">
            <div class="feature-icon"><el-icon><Key /></el-icon></div>
            <span>按钮级权限</span>
          </div>
          <div class="feature-item">
            <div class="feature-icon"><el-icon><Timer /></el-icon></div>
            <span>在线会话</span>
          </div>
          <div class="feature-item">
            <div class="feature-icon"><el-icon><Document /></el-icon></div>
            <span>操作审计</span>
          </div>
          <div class="feature-item">
            <div class="feature-icon"><el-icon><Setting /></el-icon></div>
            <span>参数配置</span>
          </div>
        </div>
      </div>
    </div>

    <!-- 表单区 -->
    <div class="login-form-panel">
      <div class="login-form-wrap">
        <div class="login-form-title">
          <h2>欢迎登录</h2>
          <p>请输入账号信息登录后台管理系统</p>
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
      </div>
    </div>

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
  display: flex;
  min-height: 100vh;
  height: 100%;
  background: var(--el-color-primary);
  position: relative;
  overflow: hidden;
}

/* 左侧品牌区 */
.login-brand {
  flex: 1;
  display: flex;
  flex-direction: column;
  justify-content: center;
  align-items: center;
  padding: 60px;
  color: #fff;
  position: relative;
  z-index: 1;
  overflow: hidden;
}
.brand-bg {
  position: absolute;
  inset: 0;
  pointer-events: none;
}
.brand-bg .circle {
  position: absolute;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.1);
}
.circle-1 {
  width: 400px;
  height: 400px;
  top: -100px;
  left: -100px;
}
.circle-2 {
  width: 300px;
  height: 300px;
  bottom: -50px;
  left: 30%;
}
.circle-3 {
  width: 200px;
  height: 200px;
  top: 40%;
  left: 20%;
}
.brand-content {
  max-width: 520px;
  position: relative;
  z-index: 1;
}
.brand-logo {
  display: flex;
  align-items: center;
  gap: 16px;
  margin-bottom: 16px;
}
.logo-icon {
  width: 56px;
  height: 56px;
  background: rgba(255, 255, 255, 0.2);
  border-radius: 16px;
  display: flex;
  align-items: center;
  justify-content: center;
  backdrop-filter: blur(10px);
  font-size: 30px;
}
.brand-title {
  font-size: 34px;
  font-weight: 700;
  letter-spacing: 2px;
  margin: 0;
}
.brand-slogan {
  font-size: 18px;
  opacity: 0.9;
  margin-bottom: 24px;
  font-weight: 300;
  letter-spacing: 3px;
}
.brand-desc {
  font-size: 14px;
  line-height: 1.8;
  opacity: 0.85;
  margin-bottom: 40px;
  padding: 18px 20px;
  background: rgba(255, 255, 255, 0.1);
  border-radius: 12px;
  backdrop-filter: blur(10px);
  border: 1px solid rgba(255, 255, 255, 0.2);
}
.brand-features {
  display: flex;
  gap: 28px;
  flex-wrap: wrap;
}
.feature-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  opacity: 0.9;
}
.feature-icon {
  width: 44px;
  height: 44px;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.15);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 20px;
}

/* 右侧表单区 */
.login-form-panel {
  width: 480px;
  background: var(--el-bg-color);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 40px;
  position: relative;
  z-index: 1;
}
.login-form-wrap {
  width: 100%;
  max-width: 360px;
}
.login-form-title {
  margin-bottom: 28px;
}
.login-form-title h2 {
  margin: 0 0 8px;
  font-size: 24px;
  color: var(--el-text-color-primary);
}
.login-form-title p {
  margin: 0;
  color: var(--el-text-color-secondary);
  font-size: 13px;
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
  border: 1px solid var(--el-border-color);
  flex-shrink: 0;
}
.login-btn {
  width: 100%;
}
.tip {
  text-align: center;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

@media (max-width: 900px) {
  .login-brand {
    display: none;
  }
  .login-form-panel {
    width: 100%;
  }
}
</style>
