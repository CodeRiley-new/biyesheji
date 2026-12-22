/**
 * 业务字典：状态、角色、标签等集中定义，避免各页面各写一份。
 */

/** 预约状态（对应后端 Appointment.Status） */
export const APPOINTMENT_STATUS = {
  0: { text: '待派单', type: 'warning' },
  1: { text: '已派单', type: 'primary' },
  2: { text: '已接单', type: 'primary' },
  3: { text: '体检中', type: 'info' },
  4: { text: '已完成', type: 'success' },
  5: { text: '已取消', type: 'danger' }
}

export const appointmentStatusOptions = Object.entries(APPOINTMENT_STATUS).map(([value, v]) => ({
  value: Number(value),
  label: v.text
}))

export function appointmentStatusText(status) {
  return APPOINTMENT_STATUS[status]?.text || '未知'
}

export function appointmentStatusType(status) {
  return APPOINTMENT_STATUS[status]?.type || 'info'
}

/** 角色编码 */
export const ROLE = {
  ELDER: 'ELDER',
  DOCTOR: 'DOCTOR',
  COMMUNITY_ADMIN: 'COMMUNITY_ADMIN',
  SYS_ADMIN: 'SYS_ADMIN'
}

export const roleOptions = [
  { value: 'ELDER', label: '老人/家属' },
  { value: 'DOCTOR', label: '医护人员' },
  { value: 'COMMUNITY_ADMIN', label: '社区管理员' },
  { value: 'SYS_ADMIN', label: '系统管理员' }
]

export function roleText(role) {
  return roleOptions.find((r) => r.value === role)?.label || '未知角色'
}

/** 性别 */
export const genderOptions = [
  { value: 1, label: '男' },
  { value: 2, label: '女' }
]

/** 行动能力 */
export const mobilityOptions = [
  { value: 1, label: '自理' },
  { value: 2, label: '半失能' },
  { value: 3, label: '失能' }
]

/** 启用状态 */
export const statusOptions = [
  { value: 1, label: '启用' },
  { value: 0, label: '停用' }
]
