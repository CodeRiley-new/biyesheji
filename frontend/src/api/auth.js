import request from '@/utils/request'

/**
 * 认证相关接口。
 */
export const authApi = {
  /** 健康检查（无需登录） */
  health() {
    return request.get('/auth/health')
  },

  /** 登录 */
  login(data) {
    return request.post('/auth/login', data)
  },

  /** 注册 */
  register(data) {
    return request.post('/auth/register', data)
  },

  /** 当前登录用户信息 */
  me() {
    return request.get('/auth/me')
  },

  /** 退出登录 */
  logout() {
    return request.post('/auth/logout')
  }
}
