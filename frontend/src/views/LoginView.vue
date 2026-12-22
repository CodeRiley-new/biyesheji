<script setup>
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const formRef = ref()
const loading = ref(false)

const form = reactive({
  username: 'admin',
  password: '123456'
})

const rules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 2, max: 32, message: '用户名长度需在 2-32 位之间', trigger: 'blur' }
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 64, message: '密码长度需在 6-64 位之间', trigger: 'blur' }
  ]
}

/** 测试账号，点击即可填充 */
const testAccounts = [
  { username: 'admin', label: '系统管理员' },
  { username: 'community', label: '社区管理员' },
  { username: 'doctor', label: '医护人员' },
  { username: 'elder', label: '老人/家属' }
]

function fillAccount(username) {
  form.username = username
  form.password = '123456'
}

async function handleLogin() {
  if (!formRef.value) return
  try {
    await formRef.value.validate()
  } catch {
    return
  }

  loading.value = true
  try {
    await userStore.login({ username: form.username, password: form.password })
    ElMessage.success('登录成功')
    const redirect = route.query.redirect || '/dashboard'
    router.push(redirect)
  } catch (e) {
    // 错误提示已由 axios 拦截器统一处理
    console.warn('登录失败:', e?.message)
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login-page">
    <el-card class="login-card" shadow="always">
      <div class="title">
        <el-icon :size="30" color="#409eff"><FirstAidKit /></el-icon>
        <h2>老年社区上门体检预约管理系统</h2>
        <p class="subtitle">Community Home Health Examination Appointment System</p>
      </div>

      <el-form ref="formRef" :model="form" :rules="rules" size="large" @keyup.enter="handleLogin">
        <el-form-item prop="username">
          <el-input v-model="form.username" placeholder="请输入用户名" clearable>
            <template #prefix>
              <el-icon><User /></el-icon>
            </template>
          </el-input>
        </el-form-item>

        <el-form-item prop="password">
          <el-input v-model="form.password" type="password" placeholder="请输入密码" show-password clearable>
            <template #prefix>
              <el-icon><Lock /></el-icon>
            </template>
          </el-input>
        </el-form-item>

        <el-form-item>
          <el-button type="primary" class="login-btn" :loading="loading" @click="handleLogin">
            登 录
          </el-button>
        </el-form-item>
      </el-form>

      <el-divider content-position="center">
        <span class="text-muted">测试账号（密码均为 123456）</span>
      </el-divider>

      <div class="accounts">
        <el-tag v-for="a in testAccounts" :key="a.username" class="account-tag" type="info"
          effect="plain" @click="fillAccount(a.username)">
          {{ a.label }}
        </el-tag>
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.login-page {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 100vh;
  background: linear-gradient(135deg, #1f4e79 0%, #409eff 100%);
}

.login-card {
  width: 420px;
  padding: 12px 8px;
  border-radius: 10px;
}

.title {
  text-align: center;
  margin-bottom: 20px;
}

.title h2 {
  margin: 10px 0 4px;
  font-size: 19px;
  color: #303133;
}

.subtitle {
  margin: 0;
  font-size: 12px;
  color: #a8abb2;
}

.login-btn {
  width: 100%;
  letter-spacing: 4px;
}

.accounts {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  justify-content: center;
}

.account-tag {
  cursor: pointer;
}

.account-tag:hover {
  color: #409eff;
  border-color: #409eff;
}
</style>
