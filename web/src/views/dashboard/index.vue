<template>
  <div>
    <el-card shadow="never" class="welcome-card">
      <h2>欢迎回来，{{ userStore.userInfo.nickname || userStore.userInfo.username }}</h2>
      <p class="sub">角色：{{ (userStore.roles || []).join('、') || '—' }}</p>
      <p class="sub">
        权限数量：{{ userStore.permissions.includes('*:*:*') ? '全部权限（超级管理员）' : userStore.permissions.length }}
      </p>
    </el-card>

    <el-row :gutter="16" class="mt">
      <el-col :span="6">
        <el-card shadow="never" class="clickable" @click="go('/workbench/todo')">
          <div class="stat-title">我的待办</div>
          <div class="stat-num">{{ summary.todoCount }}</div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="never" class="clickable" @click="go('/workbench/mine')">
          <div class="stat-title">审批中</div>
          <div class="stat-num">{{ summary.startedRunning }}</div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="never" class="clickable" @click="go('/workbench/cc')">
          <div class="stat-title">抄送未读</div>
          <div class="stat-num">{{ summary.ccUnread }}</div>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card shadow="never">
          <div class="stat-title">流程消息</div>
          <div class="stat-num">{{ summary.messageUnread }}</div>
        </el-card>
      </el-col>
    </el-row>

    <el-row :gutter="16" class="mt">
      <el-col :span="8">
        <el-card shadow="never">
          <div class="stat-title">技术栈</div>
          <div class="stat-desc">Spring Boot 2.7 · Spring Security · JWT · Redis · MyBatis-Plus · MySQL</div>
        </el-card>
      </el-col>
      <el-col :span="8">
        <el-card shadow="never">
          <div class="stat-title">权限模型</div>
          <div class="stat-desc">用户 → 角色 → 菜单/按钮权限（RBAC），接口级 @PreAuthorize 校验</div>
        </el-card>
      </el-col>
      <el-col :span="8">
        <el-card shadow="never">
          <div class="stat-title">快速体验</div>
          <div class="stat-desc">左侧菜单进入工作台发起审批，或进入用户 / 角色 / 菜单管理</div>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup>
import { onMounted, reactive } from 'vue'
import { useRouter } from 'vue-router'
import { useUserStore } from '@/store/user'
import { wfSummary } from '@/api/workflow'

const userStore = useUserStore()
const router = useRouter()
const summary = reactive({ todoCount: 0, startedRunning: 0, ccUnread: 0, messageUnread: 0 })

function go(path) {
  router.push(path)
}

onMounted(async () => {
  try {
    Object.assign(summary, (await wfSummary()) || {})
  } catch {
    // 无工作流权限时首页仍可展示
  }
})
</script>

<style scoped>
.welcome-card h2 {
  margin: 0 0 8px;
}
.sub {
  color: #909399;
  margin: 4px 0;
}
.mt {
  margin-top: 16px;
}
.stat-title {
  font-weight: 600;
  margin-bottom: 8px;
}
.stat-desc {
  color: #606266;
  font-size: 13px;
  line-height: 1.6;
}
.stat-num {
  font-size: 28px;
  font-weight: 600;
  margin-top: 8px;
}
.clickable {
  cursor: pointer;
}
</style>
