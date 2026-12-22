import axios from 'axios'
import { ElMessage } from 'element-plus'
import router from '@/router'
import { useUserStore } from '@/stores/user'

/**
 * Axios 实例。
 * baseURL 使用 /api，由 Vite 的 devServer.proxy 转发到后端，避免跨域。
 */
const request = axios.create({
  baseURL: '/api',
  timeout: 15000
})

// ==================== 请求拦截器 ====================
request.interceptors.request.use(
  (config) => {
    const userStore = useUserStore()
    if (userStore.token) {
      // 后端约定：Authorization: Bearer <token>
      config.headers.Authorization = `Bearer ${userStore.token}`
    }
    return config
  },
  (error) => Promise.reject(error)
)

// ==================== 响应拦截器 ====================
request.interceptors.response.use(
  (response) => {
    const res = response.data

    // 后端统一返回 { code, message, data }
    if (res.code === undefined) {
      // 非标准响应（如文件流）原样返回
      return res
    }

    if (res.code === 200) {
      return res
    }

    // 401 / 4013：登录失效，清除本地状态并跳转登录页
    if ([401, 4013].includes(res.code)) {
      const userStore = useUserStore()
      userStore.clear()
      ElMessage.error(res.message || '登录已过期，请重新登录')
      router.push('/login')
      return Promise.reject(new Error(res.message || '未登录'))
    }

    ElMessage.error(res.message || '请求失败')
    return Promise.reject(new Error(res.message || '请求失败'))
  },
  (error) => {
    // HTTP 层面的错误（401/403/500 等由后端 Security 直接返回）
    const status = error.response?.status
    const message = error.response?.data?.message

    if (status === 401) {
      const userStore = useUserStore()
      userStore.clear()
      ElMessage.error(message || '登录已过期，请重新登录')
      router.push('/login')
    } else if (status === 403) {
      ElMessage.error(message || '没有访问权限')
    } else if (status === 404) {
      ElMessage.error('接口不存在，请检查后端是否启动')
    } else {
      ElMessage.error(message || error.message || '网络异常，请稍后重试')
    }
    return Promise.reject(error)
  }
)

export default request
