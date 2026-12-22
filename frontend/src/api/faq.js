import request from '@/utils/request'

/**
 * FAQ 知识库管理接口（仅系统管理员）。
 */
export const faqApi = {
  page(params) {
    return request.get('/admin/ai-faq/page', { params })
  },
  create(data) {
    return request.post('/admin/ai-faq', data)
  },
  update(id, data) {
    return request.put(`/admin/ai-faq/${id}`, data)
  },
  remove(id) {
    return request.delete(`/admin/ai-faq/${id}`)
  },
  reindex() {
    return request.post('/admin/ai-faq/reindex')
  }
}

export default faqApi
