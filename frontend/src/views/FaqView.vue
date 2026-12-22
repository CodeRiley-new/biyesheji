<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { faqApi } from '@/api/faq'

const loading = ref(false)
const tableData = ref([])
const total = ref(0)
const reindexing = ref(false)
const query = reactive({ current: 1, size: 10, keyword: '', category: '', enabled: null })

const dialogVisible = ref(false)
const dialogTitle = ref('')
const submitting = ref(false)
const formRef = ref()
const form = reactive({
  id: null,
  question: '',
  answer: '',
  category: '通用',
  enabled: 1
})

const rules = {
  question: [{ required: true, message: '请输入问题', trigger: 'blur' }],
  answer: [{ required: true, message: '请输入答案', trigger: 'blur' }]
}

async function loadData() {
  loading.value = true
  try {
    const res = await faqApi.page({
      current: query.current,
      size: query.size,
      keyword: query.keyword || undefined,
      category: query.category || undefined,
      enabled: query.enabled ?? undefined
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
  query.category = ''
  query.enabled = null
  handleSearch()
}

function openCreate() {
  dialogTitle.value = '新增 FAQ'
  form.id = null
  form.question = ''
  form.answer = ''
  form.category = '通用'
  form.enabled = 1
  dialogVisible.value = true
}

function openEdit(row) {
  dialogTitle.value = '编辑 FAQ'
  form.id = row.id
  form.question = row.question
  form.answer = row.answer
  form.category = row.category || '通用'
  form.enabled = row.enabled
  dialogVisible.value = true
}

async function handleSubmit() {
  try {
    await formRef.value.validate()
  } catch {
    return
  }
  submitting.value = true
  try {
    const payload = {
      question: form.question,
      answer: form.answer,
      category: form.category || '通用',
      enabled: form.enabled
    }
    if (form.id) {
      await faqApi.update(form.id, payload)
      ElMessage.success('修改成功，请点击“重建索引”使修改生效')
    } else {
      await faqApi.create(payload)
      ElMessage.success('新增成功，请点击“重建索引”使其生效')
    }
    dialogVisible.value = false
    loadData()
  } catch {
    // 统一错误提示由请求拦截器处理
  } finally {
    submitting.value = false
  }
}

async function toggleEnabled(row) {
  const next = row.enabled === 1 ? 0 : 1
  try {
    await faqApi.update(row.id, {
      question: row.question,
      answer: row.answer,
      category: row.category,
      enabled: next
    })
    ElMessage.success(next === 1 ? '已启用，请重建索引' : '已停用')
    loadData()
  } catch {
    // 忽略
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确定删除 FAQ「${row.question}」吗？`, '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  try {
    await faqApi.remove(row.id)
    ElMessage.success('删除成功')
    loadData()
  } catch {
    // 忽略
  }
}

async function handleReindex() {
  reindexing.value = true
  try {
    const res = await faqApi.reindex()
    const data = res.data || {}
    if (data.success) {
      ElMessage.success(`重建索引成功：共 ${data.total} 条，成功 ${data.successCount} 条，模型 ${data.model}`)
    } else {
      ElMessage.warning(`重建索引失败：${data.message || '请检查向量服务配置'}（失败 ${data.failedCount || 0} 条）`)
    }
    loadData()
  } catch {
    // BusinessException（未配置向量服务）由请求拦截器弹窗提示
  } finally {
    reindexing.value = false
  }
}

onMounted(loadData)
</script>

<template>
  <div class="faq-page">
    <el-card shadow="never">
      <div class="toolbar">
        <el-input
          v-model="query.keyword"
          placeholder="搜索问题或答案"
          clearable
          style="width: 240px"
          @keyup.enter="handleSearch"
        />
        <el-input v-model="query.category" placeholder="分类" clearable style="width: 150px" />
        <el-select v-model="query.enabled" placeholder="启用状态" clearable style="width: 140px">
          <el-option label="启用" :value="1" />
          <el-option label="停用" :value="0" />
        </el-select>
        <el-button type="primary" @click="handleSearch">查询</el-button>
        <el-button @click="handleReset">重置</el-button>
        <div class="toolbar-right">
          <el-button type="primary" @click="openCreate">新增 FAQ</el-button>
          <el-button type="warning" :loading="reindexing" @click="handleReindex">重建索引</el-button>
        </div>
      </div>

      <el-table v-loading="loading" :data="tableData" border stripe>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="question" label="问题" min-width="240" show-overflow-tooltip />
        <el-table-column prop="category" label="分类" width="120" />
        <el-table-column label="启用状态" width="100">
          <template #default="{ row }">
            <el-tag :type="row.enabled === 1 ? 'success' : 'info'">
              {{ row.enabled === 1 ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="索引状态" width="100">
          <template #default="{ row }">
            <el-tag :type="row.indexed ? 'success' : 'warning'">
              {{ row.indexed ? '已索引' : '未索引' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="updateTime" label="更新时间" width="180" />
        <el-table-column label="操作" width="300" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="primary" @click="toggleEnabled(row)">
              {{ row.enabled === 1 ? '停用' : '启用' }}
            </el-button>
            <el-button link type="danger" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination">
        <el-pagination
          v-model:current-page="query.current"
          v-model:page-size="query.size"
          :total="total"
          layout="total, prev, pager, next, sizes"
          :page-sizes="[10, 20, 50]"
          @current-change="loadData"
          @size-change="handleSearch"
        />
      </div>
    </el-card>

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="620px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="80px">
        <el-form-item label="问题" prop="question">
          <el-input v-model="form.question" maxlength="500" show-word-limit placeholder="请输入常见问题" />
        </el-form-item>
        <el-form-item label="分类" prop="category">
          <el-input v-model="form.category" maxlength="64" placeholder="例如：预约、体检准备、使用帮助" />
        </el-form-item>
        <el-form-item label="答案" prop="answer">
          <el-input v-model="form.answer" type="textarea" :rows="6" placeholder="请输入答案，内容需与系统现有规则一致" />
        </el-form-item>
        <el-form-item label="启用状态">
          <el-switch v-model="form.enabled" :active-value="1" :inactive-value="0" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleSubmit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.faq-page {
  padding: 4px;
}

.toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin-bottom: 14px;
}

.toolbar-right {
  margin-left: auto;
  display: flex;
  gap: 10px;
}

.pagination {
  display: flex;
  justify-content: flex-end;
  margin-top: 14px;
}
</style>
