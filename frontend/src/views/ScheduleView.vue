<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { scheduleApi, userApi } from '@/api/business'
import { useUserStore } from '@/stores/user'
import { ROLE } from '@/utils/dict'

const userStore = useUserStore()
const isAdmin = computed(() => [ROLE.COMMUNITY_ADMIN, ROLE.SYS_ADMIN].includes(userStore.role))

const loading = ref(false)
const tableData = ref([])
const total = ref(0)
const query = reactive({
  current: 1,
  size: 10,
  doctorId: null,
  startDate: '',
  endDate: '',
  status: null
})

const doctorList = ref([])

async function loadDoctors() {
  if (!isAdmin.value) return
  try {
    const res = await userApi.doctors()
    doctorList.value = res.data || []
  } catch {
    doctorList.value = []
  }
}

async function loadData() {
  loading.value = true
  try {
    const res = await scheduleApi.page({
      current: query.current,
      size: query.size,
      doctorId: query.doctorId ?? undefined,
      startDate: query.startDate || undefined,
      endDate: query.endDate || undefined,
      status: query.status ?? undefined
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
  query.doctorId = null
  query.startDate = ''
  query.endDate = ''
  query.status = null
  handleSearch()
}

// ==================== 表单 ====================
const dialogVisible = ref(false)
const dialogTitle = ref('')
const submitting = ref(false)
const formRef = ref()

const form = reactive({
  id: null,
  doctorId: null,
  communityId: 1,
  scheduleDate: '',
  startTime: '08:30:00',
  endTime: '12:00:00',
  maxAppointments: 5,
  status: 1,
  remark: ''
})

const rules = {
  doctorId: [{ required: true, message: '请选择医护人员', trigger: 'change' }],
  scheduleDate: [{ required: true, message: '请选择排班日期', trigger: 'change' }],
  startTime: [{ required: true, message: '请选择开始时间', trigger: 'change' }],
  endTime: [{ required: true, message: '请选择结束时间', trigger: 'change' }]
}

function openCreate() {
  dialogTitle.value = '新增排班'
  Object.assign(form, {
    id: null, doctorId: null, communityId: 1, scheduleDate: '',
    startTime: '08:30:00', endTime: '12:00:00', maxAppointments: 5, status: 1, remark: ''
  })
  dialogVisible.value = true
}

function openEdit(row) {
  dialogTitle.value = '修改排班'
  Object.assign(form, {
    id: row.id,
    doctorId: row.doctorId,
    communityId: row.communityId ?? 1,
    scheduleDate: row.scheduleDate,
    startTime: row.startTime,
    endTime: row.endTime,
    maxAppointments: row.maxAppointments,
    status: row.status,
    remark: row.remark
  })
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
      await scheduleApi.update(form)
      ElMessage.success('修改成功')
    } else {
      await scheduleApi.create(form)
      ElMessage.success('排班成功')
    }
    dialogVisible.value = false
    loadData()
  } catch {
    // 拦截器已提示（时间重叠等）
  } finally {
    submitting.value = false
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(
      `确定删除 ${row.doctorName || ''} 在 ${row.scheduleDate} 的排班吗？`, '提示',
      { confirmButtonText: '确定', cancelButtonText: '取消', type: 'warning' }
    )
  } catch {
    return
  }
  try {
    await scheduleApi.remove(row.id)
    ElMessage.success('删除成功')
    loadData()
  } catch {
    // 已被占用名额时会被拒绝
  }
}

/** 剩余名额进度条颜色 */
function remainType(row) {
  if (row.remaining === 0) return 'exception'
  if (row.remaining <= 1) return 'warning'
  return 'success'
}

onMounted(() => {
  loadDoctors()
  loadData()
})
</script>

<template>
  <div class="page-container">
    <el-card shadow="never">
      <template #header>
        <div class="card-header">
          <span>医护排班{{ isAdmin ? '' : '（仅本人）' }}</span>
          <div>
            <el-button v-if="isAdmin" type="primary" @click="openCreate">新增排班</el-button>
            <el-button @click="loadData">刷新</el-button>
          </div>
        </div>
      </template>

      <el-form :inline="true" class="search-form">
        <el-form-item v-if="isAdmin" label="医护人员">
          <el-select v-model="query.doctorId" placeholder="全部" clearable style="width: 150px">
            <el-option v-for="d in doctorList" :key="d.id" :label="d.realName" :value="d.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="日期范围">
          <el-date-picker v-model="query.startDate" type="date" placeholder="开始日期"
            value-format="YYYY-MM-DD" style="width: 150px" />
          <span class="sep">至</span>
          <el-date-picker v-model="query.endDate" type="date" placeholder="结束日期"
            value-format="YYYY-MM-DD" style="width: 150px" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" placeholder="全部" clearable style="width: 120px">
            <el-option label="可预约" :value="1" />
            <el-option label="已满/停诊" :value="0" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="handleSearch">查询</el-button>
          <el-button @click="handleReset">重置</el-button>
        </el-form-item>
      </el-form>

      <el-table v-loading="loading" :data="tableData" border stripe>
        <el-table-column prop="scheduleDate" label="排班日期" width="120" />
        <el-table-column prop="doctorName" label="医护人员" width="110" />
        <el-table-column label="班次时间" width="160">
          <template #default="{ row }">{{ row.startTime }} ~ {{ row.endTime }}</template>
        </el-table-column>
        <el-table-column label="名额使用" min-width="200">
          <template #default="{ row }">
            <el-progress :percentage="row.maxAppointments ? Math.round((row.bookedCount / row.maxAppointments) * 100) : 0"
              :status="remainType(row)" :stroke-width="14" :format="() => `${row.bookedCount}/${row.maxAppointments}`" />
          </template>
        </el-table-column>
        <el-table-column prop="remaining" label="剩余" width="80" align="center">
          <template #default="{ row }">
            <el-tag :type="row.remaining === 0 ? 'danger' : 'success'" size="small">{{ row.remaining }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="statusLabel" label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">{{ row.statusLabel }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="120" show-overflow-tooltip />
        <el-table-column v-if="isAdmin" label="操作" width="130" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination class="pager" layout="total, sizes, prev, pager, next" :total="total"
        :current-page="query.current" :page-size="query.size" :page-sizes="[10, 20, 50]"
        @current-change="(p) => { query.current = p; loadData() }"
        @size-change="(s) => { query.size = s; query.current = 1; loadData() }" />
    </el-card>

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="560px" destroy-on-close>
      <el-alert type="info" :closable="false" class="mb-16" show-icon
        title="同一医生同一天的班次时间不允许重叠；最大接单数不能小于已接单数。" />
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="医护人员" prop="doctorId">
          <el-select v-model="form.doctorId" placeholder="请选择医护人员" style="width: 100%">
            <el-option v-for="d in doctorList" :key="d.id" :label="d.realName" :value="d.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="排班日期" prop="scheduleDate">
          <el-date-picker v-model="form.scheduleDate" type="date" value-format="YYYY-MM-DD"
            placeholder="选择日期" style="width: 100%" />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="开始时间" prop="startTime">
              <el-time-picker v-model="form.startTime" value-format="HH:mm:ss" placeholder="开始"
                style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="结束时间" prop="endTime">
              <el-time-picker v-model="form.endTime" value-format="HH:mm:ss" placeholder="结束"
                style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="最大接单数">
              <el-input-number v-model="form.maxAppointments" :min="1" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="状态">
              <el-select v-model="form.status" style="width: 100%">
                <el-option label="可预约" :value="1" />
                <el-option label="停诊" :value="0" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="备注">
          <el-input v-model="form.remark" placeholder="如：上午班" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取 消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleSubmit">确 定</el-button>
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

.sep {
  margin: 0 8px;
  color: #909399;
}

.pager {
  margin-top: 16px;
  justify-content: flex-end;
}

.mb-16 {
  margin-bottom: 16px;
}
</style>
