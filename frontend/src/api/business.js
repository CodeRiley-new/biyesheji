import request from '@/utils/request'

/**
 * 体检项目字典接口。
 */
export const examItemApi = {
  page(params) {
    return request.get('/exam-item/page', { params })
  },
  enabled() {
    return request.get('/exam-item/enabled')
  },
  detail(id) {
    return request.get(`/exam-item/${id}`)
  },
  create(data) {
    return request.post('/exam-item', data)
  },
  update(data) {
    return request.put('/exam-item', data)
  },
  changeStatus(id, status) {
    return request.put(`/exam-item/${id}/status`, null, { params: { status } })
  },
  remove(id) {
    return request.delete(`/exam-item/${id}`)
  }
}

/**
 * 预约状态日志接口。
 */
export const appointmentLogApi = {
  byAppointment(appointmentId) {
    return request.get(`/appointment-log/${appointmentId}`)
  }
}

/**
 * 健康指标接口。
 */
export const healthMetricApi = {
  trend(elderlyId) {
    return request.get(`/health-metric/trend/${elderlyId}`)
  },
  history(elderlyId, metricCode) {
    return request.get(`/health-metric/history/${elderlyId}`, {
      params: { metricCode }
    })
  },
  byRecord(recordId) {
    return request.get(`/health-metric/by-record/${recordId}`)
  }
}

/**
 * 服务评价接口。
 */
export const reviewApi = {
  page(params) {
    return request.get('/review/page', { params })
  },
  detail(id) {
    return request.get(`/review/${id}`)
  },
  byAppointment(appointmentId) {
    return request.get(`/review/by-appointment/${appointmentId}`)
  },
  submit(data) {
    return request.post('/review', data)
  },
  reply(id, replyContent) {
    return request.post(`/review/${id}/reply`, null, { params: { replyContent } })
  },
  doctorRating(doctorId) {
    return request.get('/review/doctor-rating', { params: { doctorId } })
  }
}

/**
 * 预约接口（核心业务）。
 */
export const appointmentApi = {
  /** 分页查询 */
  page(params) {
    return request.get('/appointment/page', { params })
  },
  /** 详情 */
  detail(id) {
    return request.get(`/appointment/${id}`)
  },
  /** 提交预约 */
  create(data) {
    return request.post('/appointment', data)
  },
  /** 修改预约（仅待派单） */
  update(data) {
    return request.put('/appointment', data)
  },
  /** 取消预约 */
  cancel(id, cancelReason) {
    return request.post(`/appointment/${id}/cancel`, null, { params: { cancelReason } })
  },
  /** 派单 / 改派（管理员） */
  dispatch(id, doctorId) {
    return request.post(`/appointment/${id}/dispatch`, null, { params: { doctorId } })
  },
  /** 接单（医生） */
  accept(id) {
    return request.post(`/appointment/${id}/accept`)
  },
  /** 开始体检（医生） */
  start(id) {
    return request.post(`/appointment/${id}/start`)
  },
  /** 完成体检（医生） */
  finish(id) {
    return request.post(`/appointment/${id}/finish`)
  }
}

/**
 * 老人档案接口。
 */
export const elderlyApi = {
  /** 分页查询 */
  page(params) {
    return request.get('/elderly/page', { params })
  },
  /** 我名下的档案 */
  mine() {
    return request.get('/elderly/mine')
  },
  /** 详情 */
  detail(id) {
    return request.get(`/elderly/${id}`)
  },
  /** 新增 */
  create(data) {
    return request.post('/elderly', data)
  },
  /** 修改 */
  update(data) {
    return request.put('/elderly', data)
  },
  /** 删除 */
  remove(id) {
    return request.delete(`/elderly/${id}`)
  },
  /**
   * 变更档案归属账号（仅管理员）。
   * @param {number} id 档案 ID
   * @param {number|undefined} userId 新归属账号；不传表示解绑
   */
  changeOwner(id, userId) {
    return request.put(`/elderly/${id}/owner`, null, {
      params: userId ? { userId } : {}
    })
  }
}

/**
 * 体检套餐接口。
 */
export const packageApi = {
  page(params) {
    return request.get('/package/page', { params })
  },
  enabled() {
    return request.get('/package/enabled')
  },
  detail(id) {
    return request.get(`/package/${id}`)
  },
  /** 套餐详情（含结构化项目清单） */
  detailWithItems(id) {
    return request.get(`/package/${id}/with-items`)
  },
  /** 套餐包含的项目清单 */
  items(id) {
    return request.get(`/package/${id}/items`)
  },
  /** 设置套餐包含的项目 */
  saveItems(id, itemIds) {
    return request.put(`/package/${id}/items`, itemIds)
  },
  create(data) {
    return request.post('/package', data)
  },
  update(data) {
    return request.put('/package', data)
  },
  changeStatus(id, status) {
    return request.put(`/package/${id}/status`, null, { params: { status } })
  },
  remove(id) {
    return request.delete(`/package/${id}`)
  }
}

/**
 * 排班接口。
 */
export const scheduleApi = {
  page(params) {
    return request.get('/schedule/page', { params })
  },
  byDate(params) {
    return request.get('/schedule/by-date', { params })
  },
  create(data) {
    return request.post('/schedule', data)
  },
  update(data) {
    return request.put('/schedule', data)
  },
  remove(id) {
    return request.delete(`/schedule/${id}`)
  }
}

/**
 * 体检报告接口。
 */
export const healthRecordApi = {
  page(params) {
    return request.get('/health-record/page', { params })
  },
  detail(id) {
    return request.get(`/health-record/${id}`)
  },
  byAppointment(appointmentId) {
    return request.get(`/health-record/by-appointment/${appointmentId}`)
  },
  submit(data) {
    return request.post('/health-record', data)
  },
  update(data) {
    return request.put('/health-record', data)
  }
}

/**
 * 用户管理接口。
 */
export const userApi = {
  page(params) {
    return request.get('/user/page', { params })
  },
  doctors() {
    return request.get('/user/doctors')
  },
  detail(id) {
    return request.get(`/user/${id}`)
  },
  create(data) {
    return request.post('/user', data)
  },
  update(data) {
    return request.put('/user', data)
  },
  changeStatus(id, status) {
    return request.put(`/user/${id}/status`, null, { params: { status } })
  },
  resetPassword(id, newPassword) {
    return request.put(`/user/${id}/password`, null, { params: { newPassword } })
  },
  remove(id) {
    return request.delete(`/user/${id}`)
  }
}

/**
 * 统计看板。
 */
export const dashboardApi = {
  get() {
    return request.get('/dashboard')
  }
}

/**
 * 文件上传。
 */
export const fileApi = {
  upload(file) {
    const form = new FormData()
    form.append('file', file)
    return request.post('/file/upload', form, {
      headers: { 'Content-Type': 'multipart/form-data' }
    })
  }
}
