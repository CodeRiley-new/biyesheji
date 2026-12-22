<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { examItemApi } from '@/api/business'
import { useUserStore } from '@/stores/user'
import { ROLE } from '@/utils/dict'

const userStore = useUserStore()
const isAdmin = computed(() => [ROLE.COMMUNITY_ADMIN, ROLE.SYS_ADMIN].includes(userStore.role))

const CATEGORIES = ['基础检查', '化验', '影像', '功能检查', '中医体质']

const loading = ref(false)
const tableData = ref([])
const total = ref(0)
const query = reactive({ current: 1, size: 10, keyword: '', itemCategory: null, status: null })

async function loadData() {
  loading.value = true
  try {
    const res = await examItemApi.page({
      current: query.current,
      size: query.size,
      keyword: query.keyword || undefined,
      itemCategory: query.itemCategory || undefined,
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
  query.keyword = ''
  query.itemCategory = null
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
  itemCode: '',
  itemName: '',
  itemCategory: '基础检查',
  unit: '',
  referenceRange: '',
  description: '',
  price: 0,
  duration: 10,
  needFasting: 0,
  status: 1,
  sortOrder: 0
})

const rules = {
  itemName: [{ required: true, message: '请输入项目名称', trigger: 'blur' }],
  itemCode: [{ pattern: /^$|^[A-Za-z0-9_]+$/, message: '只能包含字母、数字、下划线', trigger: 'blur' }]
}

function openCreate() {
  dialogTitle.value = '新增体检项目'
  Object.assign(form, {
    id: null, itemCode: '', itemName: '', itemCategory: '基础检查', unit: '',
    referenceRange: '', description: '', price: 0, duration: 10,
    needFasting: 0, status: 1, sortOrder: 0
  })
  dialogVisible.value = true
}

function openEdit(row) {
  dialogTitle.value = '修改体检项目'
  Object.assign(form, {
    id: row.id,
    itemCode: row.itemCode,
    itemName: row.itemName,
    itemCategory: row.itemCategory,
    unit: row.unit,
    referenceRange: row.referenceRange,
    description: row.description,
    price: Number(row.price),
    duration: row.duration,
    needFasting: row.needFasting,
    status: row.status,
    sortOrder: row.sortOrder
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
      await examItemApi.update(form)
      ElMessage.success('修改成功')
    } else {
      await examItemApi.create(form)
      ElMessage.success('新增成功')
    }
    dialogVisible.value = false
    loadData()
  } catch {
    // 拦截器已提示
  } finally {
    submitting.value = false
  }
}

async function toggleStatus(row) {
  const next = row.status === 1 ? 0 : 1
  try {
    await examItemApi.changeStatus(row.id, next)
    ElMessage.success(next === 1 ? '已启用' : '已停用')
    loadData()
  } catch {
    // 拦截器已提示
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确定删除体检项目「${row.itemName}」吗？`, '提示', {
      confirmButtonText: '确定', cancelButtonText: '取消', type: 'warning'
    })
  } catch {
    return
  }
  try {
    await examItemApi.remove(row.id)
    ElMessage.success('删除成功')
    loadData()
  } catch {
    // 被套餐引用时会被拒绝
  }
}

function categoryTagType(c) {
  return {
    基础检查: 'success',
    化验: 'warning',
    影像: 'danger',
    功能检查: 'primary',
    中医体质: 'info'
  }[c] || 'info'
}

onMounted(loadData)
</script>

<template>
  <div class="page-container">
    <el-card shadow="never">
      <template #header>
        <div class="card-header">
          <span>体检项目字典</span>
          <div>
            <el-button v-if="isAdmin" type="primary" @click="openCreate">新增项目</el-button>
            <el-button @click="loadData">刷新</el-button>
          </div>
        </div>
      </template>

      <el-alert type="info" :closable="false" class="mb-16" show-icon
        title="体检项目是可复用的原子项，套餐通过「套餐-项目」关联表组合引用，形成多对多关系。" />

      <el-form :inline="true" class="search-form">
        <el-form-item label="关键字">
          <el-input v-model="query.keyword" placeholder="项目名/编码" clearable style="width: 180px"
            @keyup.enter="handleSearch" />
        </el-form-item>
        <el-form-item label="分类">
          <el-select v-model="query.itemCategory" placeholder="全部" clearable style="width: 140px">
            <el-option v-for="c in CATEGORIES" :key="c" :label="c" :value="c" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" placeholder="全部" clearable style="width: 120px">
            <el-option label="启用" :value="1" />
            <el-option label="停用" :value="0" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="handleSearch">查询</el-button>
          <el-button @click="handleReset">重置</el-button>
        </el-form-item>
      </el-form>

      <el-table v-loading="loading" :data="tableData" border stripe>
        <el-table-column prop="itemCode" label="编码" width="120" />
        <el-table-column prop="itemName" label="项目名称" min-width="140" />
        <el-table-column label="分类" width="110" align="center">
          <template #default="{ row }">
            <el-tag :type="categoryTagType(row.itemCategory)" size="small">{{ row.itemCategory }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="unit" label="单位" width="90" />
        <el-table-column prop="referenceRange" label="参考范围" min-width="150" show-overflow-tooltip />
        <el-table-column prop="price" label="价格(元)" width="100" align="right">
          <template #default="{ row }">￥{{ row.price }}</template>
        </el-table-column>
        <el-table-column prop="duration" label="耗时(分)" width="90" align="center" />
        <el-table-column label="空腹" width="80" align="center">
          <template #default="{ row }">
            <el-tag v-if="row.needFasting === 1" type="warning" size="small">需空腹</el-tag>
            <span v-else>—</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
              {{ row.status === 1 ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="isAdmin" label="操作" width="180" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link :type="row.status === 1 ? 'warning' : 'success'" @click="toggleStatus(row)">
              {{ row.status === 1 ? '停用' : '启用' }}
            </el-button>
            <el-button link type="danger" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination class="pager" layout="total, sizes, prev, pager, next" :total="total"
        :current-page="query.current" :page-size="query.size" :page-sizes="[10, 20, 50]"
        @current-change="(p) => { query.current = p; loadData() }"
        @size-change="(s) => { query.size = s; query.current = 1; loadData() }" />
    </el-card>

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="640px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="项目编码">
              <el-input v-model="form.itemCode" placeholder="留空自动生成" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="项目名称" prop="itemName">
              <el-input v-model="form.itemName" placeholder="如：血压测量" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="分类">
              <el-select v-model="form.itemCategory" style="width: 100%">
                <el-option v-for="c in CATEGORIES" :key="c" :label="c" :value="c" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="单位">
              <el-input v-model="form.unit" placeholder="如 mmHg" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="参考范围">
              <el-input v-model="form.referenceRange" placeholder="如 90-139" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="价格(元)">
              <el-input-number v-model="form.price" :min="0" :precision="2" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="耗时(分)">
              <el-input-number v-model="form.duration" :min="1" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="排序号">
              <el-input-number v-model="form.sortOrder" :min="0" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="是否空腹">
              <el-radio-group v-model="form.needFasting">
                <el-radio :value="1">需空腹</el-radio>
                <el-radio :value="0">不需</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="状态">
              <el-radio-group v-model="form.status">
                <el-radio :value="1">启用</el-radio>
                <el-radio :value="0">停用</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="项目说明">
              <el-input v-model="form.description" type="textarea" :rows="2" maxlength="500" show-word-limit />
            </el-form-item>
          </el-col>
        </el-row>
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

.pager {
  margin-top: 16px;
  justify-content: flex-end;
}

.mb-16 {
  margin-bottom: 16px;
}
</style>
