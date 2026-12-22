<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { elderlyApi, userApi } from '@/api/business'
import { useUserStore } from '@/stores/user'
import { genderOptions, mobilityOptions, ROLE } from '@/utils/dict'

const userStore = useUserStore()
const isAdmin = computed(() => [ROLE.COMMUNITY_ADMIN, ROLE.SYS_ADMIN].includes(userStore.role))

const loading = ref(false)
const tableData = ref([])
const total = ref(0)
const query = reactive({ current: 1, size: 10, name: '', phone: '', mobility: null, keyword: '' })

async function loadData() {
  loading.value = true
  try {
    const res = await elderlyApi.page({
      current: query.current,
      size: query.size,
      name: query.name || undefined,
      phone: query.phone || undefined,
      mobility: query.mobility ?? undefined,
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
  query.name = ''
  query.phone = ''
  query.mobility = null
  query.keyword = ''
  handleSearch()
}

// ==================== 表单 ====================
const dialogVisible = ref(false)
const dialogTitle = ref('')
const submitting = ref(false)
const formRef = ref()

const form = reactive({
  id: null,
  name: '',
  gender: 1,
  birthDate: '',
  idCard: '',
  phone: '',
  address: '',
  communityId: 1,
  emergencyContact: '',
  emergencyPhone: '',
  medicalHistory: '',
  allergyHistory: '',
  mobility: 1
})

const rules = {
  name: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  phone: [{ pattern: /^$|^1[3-9]\d{9}$/, message: '手机号格式不正确', trigger: 'blur' }],
  emergencyPhone: [{ pattern: /^$|^1[3-9]\d{9}$/, message: '手机号格式不正确', trigger: 'blur' }],
  idCard: [
    { pattern: /^$|(^\d{15}$)|(^\d{17}([0-9]|X|x)$)/, message: '身份证号格式不正确', trigger: 'blur' }
  ]
}

function openCreate() {
  dialogTitle.value = '新增老人档案'
  Object.assign(form, {
    id: null, name: '', gender: 1, birthDate: '', idCard: '', phone: '', address: '',
    communityId: 1, emergencyContact: '', emergencyPhone: '', medicalHistory: '',
    allergyHistory: '', mobility: 1
  })
  dialogVisible.value = true
}

function openEdit(row) {
  dialogTitle.value = '修改老人档案'
  Object.assign(form, {
    id: row.id,
    name: row.name,
    gender: row.gender ?? 1,
    birthDate: row.birthDate,
    idCard: row.idCard,
    phone: row.phone,
    address: row.address,
    communityId: row.communityId ?? 1,
    emergencyContact: row.emergencyContact,
    emergencyPhone: row.emergencyPhone,
    medicalHistory: row.medicalHistory,
    allergyHistory: row.allergyHistory,
    mobility: row.mobility ?? 1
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
      await elderlyApi.update(form)
      ElMessage.success('修改成功')
    } else {
      await elderlyApi.create(form)
      ElMessage.success('建档成功')
    }
    dialogVisible.value = false
    loadData()
  } catch {
    // 拦截器已提示
  } finally {
    submitting.value = false
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确定删除老人档案「${row.name}」吗？`, '提示', {
      confirmButtonText: '确定', cancelButtonText: '取消', type: 'warning'
    })
  } catch {
    return
  }
  try {
    await elderlyApi.remove(row.id)
    ElMessage.success('删除成功')
    loadData()
  } catch {
    // 拦截器已提示（存在未完成预约时会被拒绝）
  }
}

// ==================== 归属账号（纠正错误绑定） ====================
const ownerVisible = ref(false)
const ownerRow = ref(null)
const ownerUserId = ref(null)
const elderUsers = ref([])
const ownerSubmitting = ref(false)

/** 归属账号显示名 */
function ownerLabel(row) {
  if (row.userId) return row.username || `账号#${row.userId}`
  return ''
}

/** 打开归属设置：加载「老人/家属」角色的账号列表 */
async function openOwner(row) {
  ownerRow.value = row
  ownerUserId.value = row.userId ?? null
  ownerVisible.value = true
  try {
    const res = await userApi.page({ current: 1, size: 200, role: 'ELDER' })
    elderUsers.value = res.data.records || []
  } catch {
    elderUsers.value = []
  }
}

async function submitOwner() {
  ownerSubmitting.value = true
  try {
    // 不传 userId 表示解绑
    await elderlyApi.changeOwner(ownerRow.value.id, ownerUserId.value || undefined)
    ElMessage.success(ownerUserId.value ? '归属已变更' : '已解绑归属')
    ownerVisible.value = false
    loadData()
  } catch {
    // 拦截器已提示
  } finally {
    ownerSubmitting.value = false
  }
}

async function quickUnbind(row) {
  try {
    await ElMessageBox.confirm(
      `确定将「${row.name}」从账号「${ownerLabel(row)}」解绑吗？解绑后该账号将无法再看到此档案。`,
      '解绑归属', { confirmButtonText: '确定解绑', cancelButtonText: '取消', type: 'warning' }
    )
  } catch {
    return
  }
  try {
    await elderlyApi.changeOwner(row.id)
    ElMessage.success('已解绑')
    loadData()
  } catch {
    // 拦截器已提示
  }
}

onMounted(loadData)
</script>

<template>
  <div class="page-container">
    <el-card shadow="never">
      <template #header>
        <div class="card-header">
          <span>老人档案</span>
          <div>
            <el-button type="primary" @click="openCreate">新增档案</el-button>
            <el-button @click="loadData">刷新</el-button>
          </div>
        </div>
      </template>

      <el-form :inline="true" class="search-form">
        <el-form-item label="姓名">
          <el-input v-model="query.name" placeholder="姓名" clearable style="width: 140px"
            @keyup.enter="handleSearch" />
        </el-form-item>
        <el-form-item label="电话">
          <el-input v-model="query.phone" placeholder="联系电话" clearable style="width: 150px"
            @keyup.enter="handleSearch" />
        </el-form-item>
        <el-form-item label="行动能力">
          <el-select v-model="query.mobility" placeholder="全部" clearable style="width: 120px">
            <el-option v-for="o in mobilityOptions" :key="o.value" :label="o.label" :value="o.value" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="handleSearch">查询</el-button>
          <el-button @click="handleReset">重置</el-button>
        </el-form-item>
      </el-form>

      <el-table v-loading="loading" :data="tableData" border stripe>
        <el-table-column prop="name" label="姓名" width="100" />
        <el-table-column prop="genderLabel" label="性别" width="70" align="center" />
        <el-table-column prop="age" label="年龄" width="70" align="center">
          <template #default="{ row }">{{ row.age ?? '—' }}</template>
        </el-table-column>
        <el-table-column prop="phone" label="联系电话" width="130" />
        <el-table-column prop="address" label="家庭住址" min-width="180" show-overflow-tooltip />
        <el-table-column prop="mobilityLabel" label="行动能力" width="100" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="row.mobility === 3 ? 'danger' : row.mobility === 2 ? 'warning' : 'success'">
              {{ row.mobilityLabel }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="emergencyContact" label="紧急联系人" width="110" />
        <el-table-column label="归属账号" width="120" align="center">
          <template #default="{ row }">
            <el-tag v-if="row.userId" type="success" size="small">{{ ownerLabel(row) }}</el-tag>
            <el-tag v-else type="info" size="small">未绑定</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="appointmentCount" label="预约次数" width="90" align="center" />
        <el-table-column prop="medicalHistory" label="既往病史" min-width="140" show-overflow-tooltip />
        <el-table-column label="操作" width="210" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button v-if="isAdmin" link type="warning" @click="openOwner(row)">归属</el-button>
            <el-button v-if="isAdmin && row.userId" link type="info" @click="quickUnbind(row)">解绑</el-button>
            <el-button v-if="isAdmin" link type="danger" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination class="pager" layout="total, sizes, prev, pager, next" :total="total"
        :current-page="query.current" :page-size="query.size" :page-sizes="[10, 20, 50]"
        @current-change="(p) => { query.current = p; loadData() }"
        @size-change="(s) => { query.size = s; query.current = 1; loadData() }" />
    </el-card>

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="700px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="110px">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="姓名" prop="name">
              <el-input v-model="form.name" placeholder="请输入姓名" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="性别">
              <el-radio-group v-model="form.gender">
                <el-radio v-for="o in genderOptions" :key="o.value" :value="o.value">{{ o.label }}</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="出生日期">
              <el-date-picker v-model="form.birthDate" type="date" value-format="YYYY-MM-DD"
                placeholder="选择出生日期" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="身份证号" prop="idCard">
              <el-input v-model="form.idCard" placeholder="选填" maxlength="18" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="联系电话" prop="phone">
              <el-input v-model="form.phone" placeholder="选填" maxlength="11" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="行动能力">
              <el-select v-model="form.mobility" style="width: 100%">
                <el-option v-for="o in mobilityOptions" :key="o.value" :label="o.label" :value="o.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="家庭住址">
              <el-input v-model="form.address" placeholder="上门体检地址" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="紧急联系人">
              <el-input v-model="form.emergencyContact" placeholder="选填" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="紧急联系电话" prop="emergencyPhone">
              <el-input v-model="form.emergencyPhone" placeholder="选填" maxlength="11" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="既往病史">
              <el-input v-model="form.medicalHistory" type="textarea" :rows="2" maxlength="500"
                show-word-limit placeholder="例如：高血压、糖尿病" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="过敏史">
              <el-input v-model="form.allergyHistory" type="textarea" :rows="2" maxlength="500"
                show-word-limit placeholder="例如：青霉素过敏" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取 消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleSubmit">确 定</el-button>
      </template>
    </el-dialog>

    <!-- 归属账号设置 -->
    <el-dialog v-model="ownerVisible" title="设置档案归属账号" width="520px" destroy-on-close>
      <el-alert type="warning" :closable="false" class="mb-16" show-icon
        title="归属决定了谁能看到这份档案"
        description="档案只会出现在其归属账号的数据中。若某客户的档案被误绑到家属账号，该家属就能看到这份不属于他的信息——可在此解绑或改绑。" />

      <el-descriptions v-if="ownerRow" :column="2" border class="mb-16">
        <el-descriptions-item label="档案">{{ ownerRow.name }}</el-descriptions-item>
        <el-descriptions-item label="当前归属">
          {{ ownerRow.userId ? ownerLabel(ownerRow) : '未绑定' }}
        </el-descriptions-item>
      </el-descriptions>

      <el-form label-width="90px">
        <el-form-item label="归属账号">
          <el-select v-model="ownerUserId" placeholder="选择「老人/家属」账号（留空=解绑）"
            clearable filterable style="width: 100%">
            <el-option v-for="u in elderUsers" :key="u.id"
              :label="`${u.realName || u.username}（${u.username}）`" :value="u.id" />
          </el-select>
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="ownerVisible = false">取 消</el-button>
        <el-button type="primary" :loading="ownerSubmitting" @click="submitOwner">保 存</el-button>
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
</style>
