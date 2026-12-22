import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { authApi } from '@/api/auth'

const TOKEN_KEY = 'elder_health_exam_token'
const USER_KEY = 'elder_health_exam_user'

/**
 * 用户状态仓库：管理 token 与当前用户信息，并持久化到 localStorage。
 */
export const useUserStore = defineStore('user', () => {
  // ==================== state ====================
  const token = ref(localStorage.getItem(TOKEN_KEY) || '')
  const userInfo = ref(JSON.parse(localStorage.getItem(USER_KEY) || 'null'))

  // ==================== getters ====================
  const isLogin = computed(() => !!token.value)
  const role = computed(() => userInfo.value?.role || '')
  const realName = computed(() => userInfo.value?.realName || userInfo.value?.username || '')

  // ==================== actions ====================

  /** 保存登录态 */
  function setLogin(data) {
    token.value = data.token
    userInfo.value = {
      userId: data.userId,
      username: data.username,
      realName: data.realName,
      role: data.role
    }
    localStorage.setItem(TOKEN_KEY, token.value)
    localStorage.setItem(USER_KEY, JSON.stringify(userInfo.value))
  }

  /** 登录 */
  async function login(loginForm) {
    const res = await authApi.login(loginForm)
    setLogin(res.data)
    return res
  }

  /** 拉取当前用户信息 */
  async function fetchUserInfo() {
    const res = await authApi.me()
    userInfo.value = { ...userInfo.value, ...res.data }
    localStorage.setItem(USER_KEY, JSON.stringify(userInfo.value))
    return res.data
  }

  /** 退出登录 */
  async function logout() {
    try {
      await authApi.logout()
    } catch (e) {
      // 即使后端调用失败也要清空本地状态
      console.warn('调用登出接口失败:', e?.message)
    } finally {
      clear()
    }
  }

  /** 清空本地登录态 */
  function clear() {
    token.value = ''
    userInfo.value = null
    localStorage.removeItem(TOKEN_KEY)
    localStorage.removeItem(USER_KEY)
  }

  /** 角色中文名 */
  function roleLabel(code) {
    const map = {
      ELDER: '老人/家属',
      DOCTOR: '医护人员',
      COMMUNITY_ADMIN: '社区管理员',
      SYS_ADMIN: '系统管理员'
    }
    return map[code || role.value] || '未知角色'
  }

  return {
    token,
    userInfo,
    isLogin,
    role,
    realName,
    setLogin,
    login,
    fetchUserInfo,
    logout,
    clear,
    roleLabel
  }
})
