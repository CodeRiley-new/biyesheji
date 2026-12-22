<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox, ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'
import AiAssistant from '@/components/AiAssistant.vue'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const activeMenu = computed(() => route.path)

/**
 * 侧边栏菜单直接从路由表推导：
 * 只取 meta.menu 为 true 的子路由，并按当前角色过滤 meta.roles。
 * 新增页面只需改路由表，不用再维护一份菜单数组。
 */
const menus = computed(() => {
  const layout = router.options.routes.find((r) => r.path === '/')
  const children = layout?.children || []
  const role = userStore.role

  return children
    .filter((c) => c.meta?.menu)
    .filter((c) => !c.meta.roles || c.meta.roles.includes(role))
    .map((c) => ({
      path: '/' + c.path,
      title: c.meta.title,
      icon: c.meta.icon
    }))
})

async function handleLogout() {
  try {
    await ElMessageBox.confirm('确定要退出登录吗？', '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  await userStore.logout()
  ElMessage.success('已退出登录')
  router.push('/login')
}
</script>

<template>
  <el-container class="layout">
    <el-aside width="220px" class="aside">
      <div class="logo">
        <el-icon :size="22"><FirstAidKit /></el-icon>
        <span>社区上门体检</span>
      </div>
      <el-menu :default-active="activeMenu" router class="menu" background-color="#304156"
        text-color="#bfcbd9" active-text-color="#409eff">
        <el-menu-item v-for="m in menus" :key="m.path" :index="m.path">
          <el-icon><component :is="m.icon" /></el-icon>
          <span>{{ m.title }}</span>
        </el-menu-item>
      </el-menu>
    </el-aside>

    <el-container>
      <el-header class="header">
        <div class="header-title">{{ route.meta.title || '首页' }}</div>
        <div class="header-right">
          <el-tag type="success" size="small" class="mr-8">
            {{ userStore.roleLabel() }}
          </el-tag>
          <span class="username">{{ userStore.realName }}</span>
          <el-button link type="primary" @click="handleLogout">退出登录</el-button>
        </div>
      </el-header>

      <el-main class="main">
        <router-view />
      </el-main>
    </el-container>

    <!-- AI 助手悬浮入口：组件内部按角色显示预约助手（ELDER）或派单助手（管理员） -->
    <AiAssistant />
  </el-container>
</template>

<style scoped>
.layout {
  height: 100vh;
}

.aside {
  background-color: #304156;
  overflow-x: hidden;
}

.logo {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  height: 60px;
  color: #fff;
  font-size: 16px;
  font-weight: 600;
  background-color: #263445;
}

.menu {
  border-right: none;
}

.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  background-color: #fff;
  border-bottom: 1px solid #e6e6e6;
}

.header-title {
  font-size: 16px;
  font-weight: 600;
}

.header-right {
  display: flex;
  align-items: center;
  gap: 12px;
}

.username {
  color: #606266;
}

.mr-8 {
  margin-right: -4px;
}

.main {
  background-color: #f5f7fa;
  padding: 16px;
}
</style>
