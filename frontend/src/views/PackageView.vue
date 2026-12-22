<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { packageApi, examItemApi } from '@/api/business'
import { useUserStore } from '@/stores/user'
import { ROLE } from '@/utils/dict'

const userStore = useUserStore()
const isAdmin = computed(() => [ROLE.COMMUNITY_ADMIN, ROLE.SYS_ADMIN].includes(userStore.role))

const loading = ref(false)
const tableData = ref([])
const total = ref(0)
const query = reactive({ current: 1, size: 10, keyword: '', status: null })

async function loadData() {
  loading.value = true
  try {
    const res = await packageApi.page({
      current: query.current,
      size: query.size,
      keyword: query.keyword || undefined,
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
  packageName: '',
  packageCode: '',
  description: '',
  items: '',
  price: 0,
  duration: 60,
  targetCrowd: '',
  status: 1,
  itemIds: []
})

/** 可选体检项目（启用中的） */
const allItems = ref([])

/** 按分类分组，便于分组多选 */
const itemsByCategory = computed(() => {
  const map = {}
  for (const it of allItems.value) {
    const c = it.itemCategory || '其他'
    if (!map[c]) map[c] = []
    map[c].push(it)
  }
  return map
})

/** 已选项目的累加价格，供录入套餐价时参考 */
const selectedItemsTotal = computed(() => {
  const ids = form.itemIds || []
  return allItems.value
    .filter((i) => ids.includes(i.id))
    .reduce((sum, i) => sum + Number(i.price || 0), 0)
    .toFixed(2)
})

async function loadItems() {
  try {
    const res = await examItemApi.enabled()
    allItems.value = res.data || []
  } catch {
    allItems.value = []
  }
}

const rules = {
  packageName: [{ required: true, message: '请输入套餐名称', trigger: 'blur' }],
  price: [{ required: true, message: '请输入价格', trigger: 'blur' }]
}

function openCreate() {
  dialogTitle.value = '新增体检套餐'
  Object.assign(form, {
    id: null, packageName: '', packageCode: '', description: '', items: '',
    price: 0, duration: 60, targetCrowd: '', status: 1, itemIds: []
  })
  loadItems()
  dialogVisible.value = true
}

async function openEdit(row) {
  dialogTitle.value = '修改体检套餐'
  Object.assign(form, {
    id: row.id,
    packageName: row.packageName,
    packageCode: row.packageCode,
    description: row.description,
    items: row.items,
    price: Number(row.price),
    duration: row.duration,
    targetCrowd: row.targetCrowd,
    status: row.status,
    itemIds: []
  })
  dialogVisible.value = true

  // 载入可选项目 + 该套餐已包含的项目
  await loadItems()
  try {
    const res = await packageApi.items(row.id)
    form.itemIds = (res.data || []).map((i) => i.itemId)
  } catch {
    form.itemIds = []
  }
}

/** 查看套餐项目清单 */
const itemsVisible = ref(false)
const itemsDetail = ref(null)

async function openItems(row) {
  try {
    const res = await packageApi.detailWithItems(row.id)
    itemsDetail.value = res.data
    itemsVisible.value = true
  } catch {
    // 拦截器已提示
  }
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
      await packageApi.update(form)
      ElMessage.success('修改成功')
    } else {
      await packageApi.create(form)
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
    await packageApi.changeStatus(row.id, next)
    ElMessage.success(next === 1 ? '已启用' : '已停用')
    loadData()
  } catch {
    // 拦截器已提示
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确定删除套餐「${row.packageName}」吗？`, '提示', {
      confirmButtonText: '确定', cancelButtonText: '取消', type: 'warning'
    })
  } catch {
    return
  }
  try {
    await packageApi.remove(row.id)
    ElMessage.success('删除成功')
    loadData()
  } catch {
    // 已被预约引用时会被拒绝
  }
}

onMounted(loadData)
</script>

<template>
  <div class="page-container">
    <el-card shadow="never">
      <template #header>
        <div class="card-header">
          <span>体检套餐</span>
          <div>
            <el-button v-if="isAdmin" type="primary" @click="openCreate">新增套餐</el-button>
            <el-button @click="loadData">刷新</el-button>
          </div>
        </div>
      </template>

      <el-form :inline="true" class="search-form">
        <el-form-item label="关键字">
          <el-input v-model="query.keyword" placeholder="名称/编码/适用人群" clearable style="width: 200px"
            @keyup.enter="handleSearch" />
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
        <el-table-column prop="packageName" label="套餐名称" min-width="160" />
        <el-table-column prop="packageCode" label="套餐编码" width="130" />
        <el-table-column prop="items" label="包含项目" min-width="220" show-overflow-tooltip />
        <el-table-column prop="price" label="价格(元)" width="100" align="right">
          <template #default="{ row }">￥{{ row.price }}</template>
        </el-table-column>
        <el-table-column prop="duration" label="耗时(分)" width="90" align="center" />
        <el-table-column prop="targetCrowd" label="适用人群" min-width="150" show-overflow-tooltip />
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
              {{ row.status === 1 ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="isAdmin" label="操作" width="240" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openItems(row)">项目</el-button>
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link :type="row.status === 1 ? 'warning' : 'success'" @click="toggleStatus(row)">
              {{ row.status === 1 ? '停用' : '启用' }}
            </el-button>
            <el-button link type="danger" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
        <el-table-column v-else label="操作" width="90" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openItems(row)">项目</el-button>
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
        <el-form-item label="套餐名称" prop="packageName">
          <el-input v-model="form.packageName" placeholder="例如：老年人基础体检套餐" />
        </el-form-item>
        <el-form-item label="套餐编码">
          <el-input v-model="form.packageCode" placeholder="留空自动生成" />
        </el-form-item>
        <el-form-item label="包含项目">
          <el-select v-model="form.itemIds" multiple filterable collapse-tags collapse-tags-tooltip
            placeholder="请选择体检项目（可多选）" style="width: 100%">
            <el-option-group v-for="(list, cat) in itemsByCategory" :key="cat" :label="cat">
              <el-option v-for="it in list" :key="it.id"
                :label="`${it.itemName}（￥${it.price}）`" :value="it.id" />
            </el-option-group>
          </el-select>
          <div class="items-hint">
            已选 {{ form.itemIds?.length || 0 }} 项，单项累加 ￥{{ selectedItemsTotal }}
            <span class="text-muted">（套餐价可与累加价不同）</span>
          </div>
        </el-form-item>
        <el-form-item label="项目说明">
          <el-input v-model="form.items" placeholder="选填：对项目的补充文字说明" />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="价格(元)" prop="price">
              <el-input-number v-model="form.price" :min="0" :precision="2" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="耗时(分钟)">
              <el-input-number v-model="form.duration" :min="1" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="适用人群">
          <el-input v-model="form.targetCrowd" placeholder="例如：65 岁以上自理老人" />
        </el-form-item>
        <el-form-item label="套餐说明">
          <el-input v-model="form.description" type="textarea" :rows="2" maxlength="500" show-word-limit />
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="form.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取 消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleSubmit">确 定</el-button>
      </template>
    </el-dialog>

    <!-- 套餐项目清单 -->
    <el-dialog v-model="itemsVisible" title="套餐包含的体检项目" width="760px">
      <template v-if="itemsDetail">
        <el-descriptions :column="3" border class="mb-16">
          <el-descriptions-item label="套餐名称">{{ itemsDetail.packageName }}</el-descriptions-item>
          <el-descriptions-item label="套餐价">￥{{ itemsDetail.price }}</el-descriptions-item>
          <el-descriptions-item label="项目数">{{ itemsDetail.itemCount }}</el-descriptions-item>
          <el-descriptions-item label="单项累加">￥{{ itemsDetail.itemsTotalPrice }}</el-descriptions-item>
          <el-descriptions-item label="预计耗时">{{ itemsDetail.duration }} 分钟</el-descriptions-item>
          <el-descriptions-item label="适用人群">{{ itemsDetail.targetCrowd || '—' }}</el-descriptions-item>
        </el-descriptions>

        <el-table :data="itemsDetail.itemList || []" border stripe size="small">
          <el-table-column prop="itemCode" label="编码" width="110" />
          <el-table-column prop="itemName" label="项目名称" min-width="130" />
          <el-table-column prop="itemCategory" label="分类" width="100" align="center" />
          <el-table-column prop="unit" label="单位" width="80" />
          <el-table-column prop="referenceRange" label="参考范围" min-width="140" show-overflow-tooltip />
          <el-table-column prop="price" label="单价" width="90" align="right">
            <template #default="{ row }">￥{{ row.price }}</template>
          </el-table-column>
          <el-table-column label="必做" width="80" align="center">
            <template #default="{ row }">
              <el-tag :type="row.isRequired === 1 ? 'success' : 'info'" size="small">
                {{ row.isRequired === 1 ? '必做' : '可选' }}
              </el-tag>
            </template>
          </el-table-column>
        </el-table>
        <el-empty v-if="!itemsDetail.itemList?.length" description="该套餐尚未配置体检项目" />
      </template>
      <template #footer>
        <el-button @click="itemsVisible = false">关 闭</el-button>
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

.items-hint {
  font-size: 12px;
  color: #606266;
  margin-top: 4px;
}

.text-muted {
  color: #909399;
}
</style>
