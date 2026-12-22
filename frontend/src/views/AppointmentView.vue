<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { appointmentApi, elderlyApi, packageApi, userApi } from '@/api/business'
import { useUserStore } from '@/stores/user'
import { appointmentStatusOptions, appointmentStatusText, appointmentStatusType, ROLE } from '@/utils/dict'
import { healthRecordApi, appointmentLogApi, reviewApi } from '@/api/business'

const userStore = useUserStore()

const loading = ref(false)
const tableData = ref([])
const total = ref(0)
const query = reactive({ current: 1, size: 10, status: null, keyword: '' })

// 角色判断：决定页面展示哪些操作按钮
const isAdmin = computed(() => [ROLE.COMMUNITY_ADMIN, ROLE.SYS_ADMIN].includes(userStore.role))
const isDoctor = computed(() => userStore.role === ROLE.DOCTOR)
const isElder = computed(() => userStore.role === ROLE.ELDER)

// ==================== 列表 ====================
async function loadData() {
  loading.value = true
  try {
    const res = await appointmentApi.page({
      current: query.current,
      size: query.size,
      status: query.status ?? undefined,
      keyword: query.keyword || undefined
    })
    tableData.value = res.data.records || []
    total.value = res.data.total || 0
  } catch {
    tableData.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  query.current = 1
  loadData()
}

function handleReset() {
  query.status = null
  query.keyword = ''
  handleSearch()
}

// ==================== 预约表单 ====================
const dialogVisible = ref(false)
const dialogTitle = ref('')
const submitting = ref(false)
const formRef = ref()
const myElderly = ref([])
const packages = ref([])

const form = reactive({
  id: null,
  elderlyId: null,
  packageId: null,
  appointmentTime: '',
  address: '',
  contactName: '',
  contactPhone: '',
  remark: ''
})

const rules = {
  packageId: [{ required: true, message: '请选择体检套餐', trigger: 'change' }],
  appointmentTime: [{ required: true, message: '请选择上门时间', trigger: 'change' }],
  address: [{ required: true, message: '请输入上门地址', trigger: 'blur' }],
  contactName: [{ required: true, message: '请输入联系人', trigger: 'blur' }],
  contactPhone: [
    { required: true, message: '请输入联系电话', trigger: 'blur' },
    { pattern: /^1[3-9]\d{9}$/, message: '手机号格式不正确', trigger: 'blur' }
  ]
}

async function loadOptions() {
  try {
    const [pkgRes, elderRes] = await Promise.all([packageApi.enabled(), elderlyApi.mine()])
    packages.value = pkgRes.data || []
    myElderly.value = elderRes.data || []
  } catch {
    // 错误提示已由拦截器统一处理
  }
}

async function openCreate() {
  await loadOptions()
  dialogTitle.value = '提交体检预约'
  Object.assign(form, {
    id: null,
    elderlyId: myElderly.value[0]?.id ?? null,
    packageId: null,
    appointmentTime: '',
    address: myElderly.value[0]?.address ?? '',
    contactName: myElderly.value[0]?.name ?? '',
    contactPhone: myElderly.value[0]?.phone ?? '',
    remark: ''
  })
  dialogVisible.value = true
}

/** 选择老人后自动带出默认联系信息 */
function onElderlyChange(id) {
  const e = myElderly.value.find((x) => x.id === id)
  if (e) {
    form.address = e.address || ''
    form.contactName = e.name || ''
    form.contactPhone = e.phone || ''
  }
}

function openEdit(row) {
  dialogTitle.value = '修改预约'
  Object.assign(form, {
    id: row.id,
    elderlyId: row.elderlyId,
    packageId: row.packageId,
    appointmentTime: row.appointmentTime,
    address: row.address,
    contactName: row.contactName,
    contactPhone: row.contactPhone,
    remark: row.remark || ''
  })
  loadOptions()
  dialogVisible.value = true
}

async function handleSubmit() {
  if (!formRef.value) return
  try {
    await formRef.value.validate()
  } catch {
    return
  }
  submitting.value = true
  try {
    if (form.id) {
      await appointmentApi.update(form)
      ElMessage.success('修改成功')
    } else {
      await appointmentApi.create(form)
      ElMessage.success('预约提交成功，请等待社区管理员派单')
    }
    dialogVisible.value = false
    loadData()
  } catch {
    // 拦截器已提示
  } finally {
    submitting.value = false
  }
}

// ==================== 派单 ====================
const dispatchVisible = ref(false)
const dispatchRow = ref(null)
const doctorList = ref([])
const selectedDoctor = ref(null)

async function openDispatch(row) {
  dispatchRow.value = row
  selectedDoctor.value = row.doctorId ?? null
  try {
    const res = await userApi.doctors()
    doctorList.value = res.data || []
  } catch {
    doctorList.value = []
  }
  dispatchVisible.value = true
}

async function handleDispatch() {
  if (!selectedDoctor.value) {
    ElMessage.warning('请选择医护人员')
    return
  }
  try {
    await appointmentApi.dispatch(dispatchRow.value.id, selectedDoctor.value)
    ElMessage.success(dispatchRow.value.doctorId ? '改派成功' : '派单成功')
    dispatchVisible.value = false
    loadData()
  } catch {
    // 拦截器已提示
  }
}

// ==================== 状态流转 ====================
async function doAction(fn, confirmText, successText) {
  try {
    await ElMessageBox.confirm(confirmText, '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  try {
    await fn()
    ElMessage.success(successText)
    loadData()
  } catch {
    // 拦截器已提示
  }
}

const handleAccept = (row) => doAction(() => appointmentApi.accept(row.id), `确认接受预约「${row.appointmentNo}」？`, '接单成功')
const handleStart = (row) => doAction(() => appointmentApi.start(row.id), `确认开始为「${row.elderlyName}」上门体检？`, '已开始体检')

async function handleCancel(row) {
  let reason = ''
  try {
    const { value } = await ElMessageBox.prompt('请输入取消原因', '取消预约', {
      confirmButtonText: '确定',
      cancelButtonText: '返回',
      inputPlaceholder: '例如：老人身体不适，改期'
    })
    reason = value
  } catch {
    return
  }
  try {
    await appointmentApi.cancel(row.id, reason)
    ElMessage.success('已取消')
    loadData()
  } catch {
    // 拦截器已提示
  }
}

// ==================== 体检报告 ====================
const reportVisible = ref(false)
const reportForm = reactive({
  appointmentId: null,
  height: null,
  weight: null,
  bloodPressureHigh: null,
  bloodPressureLow: null,
  heartRate: null,
  bloodSugar: null,
  temperature: null,
  conclusion: '',
  suggestion: '',
  abnormalItems: '',
  reportUrl: ''
})
const reportSubmitting = ref(false)

function openReport(row) {
  Object.assign(reportForm, {
    appointmentId: row.id,
    height: null,
    weight: null,
    bloodPressureHigh: null,
    bloodPressureLow: null,
    heartRate: null,
    bloodSugar: null,
    temperature: null,
    conclusion: '',
    suggestion: '',
    abnormalItems: '',
    reportUrl: ''
  })
  reportVisible.value = true
}

async function submitReport() {
  if (!reportForm.conclusion) {
    ElMessage.warning('请填写体检结论')
    return
  }
  reportSubmitting.value = true
  try {
    await healthRecordApi.submit(reportForm)
    ElMessage.success('报告提交成功，预约已自动完成')
    reportVisible.value = false
    loadData()
  } catch {
    // 拦截器已提示
  } finally {
    reportSubmitting.value = false
  }
}

/** 查看已有报告 */
async function viewReport(row) {
  try {
    const res = await healthRecordApi.byAppointment(row.id)
    if (!res.data) {
      ElMessage.info('该预约尚未出具报告')
    } else {
      ElMessage.success(`报告编号：${res.data.reportNo || '—'}`)
    }
  } catch {
    // 拦截器已提示
  }
}

/** 修改操作是否可见：仅待派单且为本人提交或管理员 */
function canEdit(row) {
  return row.status === 0 && (isAdmin.value || row.familyId === userStore.userInfo?.userId)
}

function canCancel(row) {
  if (row.status === 4 || row.status === 5) return false
  if (isAdmin.value) return true
  if (isDoctor.value) return false
  return row.status === 0 && row.familyId === userStore.userInfo?.userId
}

// ==================== 状态流转轨迹 ====================
const logVisible = ref(false)
const logList = ref([])
const logRow = ref(null)
const logLoading = ref(false)

async function openLog(row) {
  logRow.value = row
  logVisible.value = true
  logLoading.value = true
  try {
    const res = await appointmentLogApi.byAppointment(row.id)
    logList.value = res.data || []
  } catch {
    logList.value = []
  } finally {
    logLoading.value = false
  }
}

// ==================== 服务评价 ====================
const reviewVisible = ref(false)
const reviewSubmitting = ref(false)
const reviewForm = reactive({
  appointmentId: null,
  overallScore: 5,
  attitudeScore: 5,
  professionalScore: 5,
  punctualityScore: 5,
  content: '',
  isAnonymous: 0
})

/** 只有「已完成」且本人提交的预约才能评价 */
function canReview(row) {
  return row.status === 4 && !isAdmin.value && !isDoctor.value
}

function openReview(row) {
  Object.assign(reviewForm, {
    appointmentId: row.id,
    overallScore: 5,
    attitudeScore: 5,
    professionalScore: 5,
    punctualityScore: 5,
    content: '',
    isAnonymous: 0
  })
  reviewVisible.value = true
}

async function submitReview() {
  reviewSubmitting.value = true
  try {
    await reviewApi.submit(reviewForm)
    ElMessage.success('评价提交成功，感谢您的反馈')
    reviewVisible.value = false
    loadData()
  } catch {
    // 拦截器已提示（重复评价等）
  } finally {
    reviewSubmitting.value = false
  }
}

onMounted(loadData)
</script>

<template>
  <div class="page-container">
    <el-card shadow="never">
      <template #header>
        <div class="card-header">
          <span>预约管理</span>
          <div>
            <el-button v-if="isElder || isAdmin" type="primary" @click="openCreate">提交预约</el-button>
            <el-button @click="loadData">刷新</el-button>
          </div>
        </div>
      </template>

      <!-- 查询条件 -->
      <el-form :inline="true" class="search-form">
        <el-form-item label="状态">
          <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 140px">
            <el-option v-for="o in appointmentStatusOptions" :key="o.value" :label="o.label" :value="o.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="关键字">
          <el-input v-model="query.keyword" placeholder="单号/联系人/电话/地址" clearable style="width: 220px"
            @keyup.enter="handleSearch" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="handleSearch">查询</el-button>
          <el-button @click="handleReset">重置</el-button>
        </el-form-item>
      </el-form>

      <el-table v-loading="loading" :data="tableData" border stripe>
        <el-table-column prop="appointmentNo" label="预约单号" width="170" />
        <el-table-column prop="elderlyName" label="老人" width="90" />
        <el-table-column prop="packageName" label="体检套餐" min-width="150" show-overflow-tooltip />
        <el-table-column label="医护人员" width="100">
          <template #default="{ row }">
            <span v-if="row.doctorName">{{ row.doctorName }}</span>
            <el-tag v-else type="info" size="small">未派单</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="appointmentTime" label="上门时间" width="160" />
        <el-table-column prop="address" label="上门地址" min-width="180" show-overflow-tooltip />
        <el-table-column prop="contactName" label="联系人" width="90" />
        <el-table-column prop="contactPhone" label="联系电话" width="120" />
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="appointmentStatusType(row.status)" size="small">
              {{ appointmentStatusText(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="260" fixed="right">
          <template #default="{ row }">
            <!-- 管理员：派单 -->
            <el-button v-if="isAdmin && row.status === 0" link type="primary" @click="openDispatch(row)">
              派单
            </el-button>
            <el-button v-if="isAdmin && row.status === 1" link type="primary" @click="openDispatch(row)">
              改派
            </el-button>

            <!-- 医生：接单 / 开始体检 / 填报告 -->
            <el-button v-if="isDoctor && row.status === 1" link type="primary" @click="handleAccept(row)">
              接单
            </el-button>
            <el-button v-if="isDoctor && row.status === 2" link type="primary" @click="handleStart(row)">
              开始体检
            </el-button>
            <el-button v-if="isDoctor && (row.status === 2 || row.status === 3)" link type="success"
              @click="openReport(row)">
              填报告
            </el-button>

            <!-- 报告查看 -->
            <el-button v-if="row.hasReport" link type="info" @click="viewReport(row)">看报告</el-button>

            <!-- 修改 / 取消 -->
            <el-button v-if="canEdit(row)" link type="primary" @click="openEdit(row)">修改</el-button>
            <el-button v-if="canCancel(row)" link type="danger" @click="handleCancel(row)">取消</el-button>

            <!-- 状态流转轨迹 -->
            <el-button link type="info" @click="openLog(row)">轨迹</el-button>

            <!-- 评价（已完成且本人提交） -->
            <el-button v-if="canReview(row)" link type="warning" @click="openReview(row)">评价</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination class="pager" layout="total, sizes, prev, pager, next" :total="total"
        :current-page="query.current" :page-size="query.size" :page-sizes="[10, 20, 50]"
        @current-change="(p) => { query.current = p; loadData() }"
        @size-change="(s) => { query.size = s; query.current = 1; loadData() }" />
    </el-card>

    <!-- 预约表单 -->
    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="620px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item v-if="myElderly.length" label="老人">
          <el-select v-model="form.elderlyId" placeholder="请选择老人" style="width: 100%"
            @change="onElderlyChange">
            <el-option v-for="e in myElderly" :key="e.id" :label="`${e.name}（${e.phone || '无电话'}）`"
              :value="e.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="体检套餐" prop="packageId">
          <el-select v-model="form.packageId" placeholder="请选择套餐" style="width: 100%">
            <el-option v-for="p in packages" :key="p.id"
              :label="`${p.packageName}（￥${p.price} / ${p.duration}分钟）`" :value="p.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="上门时间" prop="appointmentTime">
          <el-date-picker v-model="form.appointmentTime" type="datetime" placeholder="选择上门体检时间"
            value-format="YYYY-MM-DD HH:mm:ss" style="width: 100%"
            :disabled-date="(d) => d.getTime() < Date.now() - 86400000" />
        </el-form-item>
        <el-form-item label="上门地址" prop="address">
          <el-input v-model="form.address" placeholder="请输入上门地址" />
        </el-form-item>
        <el-form-item label="联系人" prop="contactName">
          <el-input v-model="form.contactName" placeholder="请输入联系人姓名" />
        </el-form-item>
        <el-form-item label="联系电话" prop="contactPhone">
          <el-input v-model="form.contactPhone" placeholder="请输入联系电话" maxlength="11" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" placeholder="其他需要说明的情况" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取 消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleSubmit">确 定</el-button>
      </template>
    </el-dialog>

    <!-- 派单 -->
    <el-dialog v-model="dispatchVisible" title="派单 / 改派" width="460px">
      <el-alert v-if="dispatchRow" type="info" :closable="false" class="mb-16"
        :title="`预约单：${dispatchRow.appointmentNo}`"
        :description="`上门时间：${dispatchRow.appointmentTime}。系统会校验该医生在该时段是否有可接单的排班。`" />
      <el-select v-model="selectedDoctor" placeholder="请选择医护人员" style="width: 100%">
        <el-option v-for="d in doctorList" :key="d.id" :label="`${d.realName}（${d.phone || '无电话'}）`"
          :value="d.id" />
      </el-select>
      <template #footer>
        <el-button @click="dispatchVisible = false">取 消</el-button>
        <el-button type="primary" @click="handleDispatch">确 定</el-button>
      </template>
    </el-dialog>

    <!-- 填写体检报告 -->
    <el-dialog v-model="reportVisible" title="填写体检报告" width="720px" destroy-on-close>
      <el-alert type="warning" :closable="false" class="mb-16" show-icon
        title="提交报告后预约状态将自动变更为「已完成」，BMI 由身高体重自动计算。" />
      <el-form :model="reportForm" label-width="110px">
        <el-divider content-position="left">体征数据</el-divider>
        <el-row :gutter="16">
          <el-col :span="8">
            <el-form-item label="身高(cm)">
              <el-input-number v-model="reportForm.height" :min="0" :max="300" :precision="2"
                style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="体重(kg)">
              <el-input-number v-model="reportForm.weight" :min="0" :max="500" :precision="2"
                style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="心率">
              <el-input-number v-model="reportForm.heartRate" :min="0" :max="400" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="收缩压">
              <el-input-number v-model="reportForm.bloodPressureHigh" :min="0" :max="400"
                style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="舒张压">
              <el-input-number v-model="reportForm.bloodPressureLow" :min="0" :max="300"
                style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="血糖">
              <el-input-number v-model="reportForm.bloodSugar" :min="0" :max="100" :precision="2"
                style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="体温(℃)">
              <el-input-number v-model="reportForm.temperature" :min="0" :max="50" :precision="2"
                style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>

        <el-divider content-position="left">结论</el-divider>
        <el-form-item label="体检结论" required>
          <el-input v-model="reportForm.conclusion" type="textarea" :rows="3" maxlength="1000"
            show-word-limit placeholder="总体评估结论" />
        </el-form-item>
        <el-form-item label="健康建议">
          <el-input v-model="reportForm.suggestion" type="textarea" :rows="2" maxlength="1000"
            show-word-limit placeholder="饮食、用药、复查建议" />
        </el-form-item>
        <el-form-item label="异常项">
          <el-input v-model="reportForm.abnormalItems" placeholder="多个异常项用逗号分隔" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="reportVisible = false">取 消</el-button>
        <el-button type="primary" :loading="reportSubmitting" @click="submitReport">提交报告</el-button>
      </template>
    </el-dialog>
    <!-- 服务评价 -->
    <el-dialog v-model="reviewVisible" title="评价本次上门体检服务" width="560px" destroy-on-close>
      <el-form :model="reviewForm" label-width="90px">
        <el-form-item label="综合评分">
          <el-rate v-model="reviewForm.overallScore" show-score score-template="{value} 分" />
        </el-form-item>
        <el-form-item label="服务态度">
          <el-rate v-model="reviewForm.attitudeScore" />
        </el-form-item>
        <el-form-item label="专业水平">
          <el-rate v-model="reviewForm.professionalScore" />
        </el-form-item>
        <el-form-item label="准时程度">
          <el-rate v-model="reviewForm.punctualityScore" />
        </el-form-item>
        <el-form-item label="评价内容">
          <el-input v-model="reviewForm.content" type="textarea" :rows="4" maxlength="1000"
            show-word-limit placeholder="说说这次体检的感受，您的反馈会帮助社区改进服务" />
        </el-form-item>
        <el-form-item label="匿名">
          <el-switch v-model="reviewForm.isAnonymous" :active-value="1" :inactive-value="0" />
          <span class="text-muted ml-8">开启后评价人显示为「匿名用户」</span>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="reviewVisible = false">取 消</el-button>
        <el-button type="primary" :loading="reviewSubmitting" @click="submitReview">提 交评价</el-button>
      </template>
    </el-dialog>

    <!-- 状态流转轨迹 -->
    <el-dialog v-model="logVisible" title="预约状态流转轨迹" width="680px">
      <el-alert v-if="logRow" type="info" :closable="false" class="mb-16"
        :title="`预约单：${logRow.appointmentNo}`"
        :description="`老人：${logRow.elderlyName || '—'}｜当前状态：${appointmentStatusText(logRow.status)}`" />
      <div v-loading="logLoading">
        <el-timeline v-if="logList.length">
          <el-timeline-item v-for="(log, idx) in logList" :key="idx"
            :timestamp="log.createTime" placement="top"
            :type="log.toStatus === 5 ? 'danger' : log.toStatus === 4 ? 'success' : 'primary'">
            <div class="log-item">
              <div class="log-title">
                <strong>{{ log.action }}</strong>
                <el-tag size="small" type="info" class="ml-8">
                  {{ appointmentStatusText(log.fromStatus) }} → {{ appointmentStatusText(log.toStatus) }}
                </el-tag>
              </div>
              <div class="log-meta">
                操作人：{{ log.operatorName || '系统' }}
                <span v-if="log.operatorRole">（{{ log.operatorRole }}）</span>
              </div>
              <div v-if="log.remark" class="log-remark">备注：{{ log.remark }}</div>
            </div>
          </el-timeline-item>
        </el-timeline>
        <el-empty v-else description="暂无状态流转记录" />
      </div>
      <template #footer>
        <el-button @click="logVisible = false">关 闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.search-form {
  margin-bottom: 4px;
}

.pager {
  margin-top: 16px;
  justify-content: flex-end;
}

.mb-16 {
  margin-bottom: 16px;
}

.ml-8 {
  margin-left: 8px;
}

.log-item {
  font-size: 13px;
}

.log-title {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 4px;
}

.log-meta {
  color: #606266;
  font-size: 12px;
}

.log-remark {
  color: #909399;
  font-size: 12px;
  margin-top: 2px;
}
</style>
