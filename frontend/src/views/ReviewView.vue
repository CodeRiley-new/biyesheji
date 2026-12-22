<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { reviewApi } from '@/api/business'
import { useUserStore } from '@/stores/user'
import { ROLE, roleText } from '@/utils/dict'

const userStore = useUserStore()
const canReply = computed(() =>
  [ROLE.DOCTOR, ROLE.COMMUNITY_ADMIN, ROLE.SYS_ADMIN].includes(userStore.role)
)

const loading = ref(false)
const tableData = ref([])
const total = ref(0)
const query = reactive({ current: 1, size: 10, keyword: '', minScore: null, hasReply: null })

const ratingList = ref([])

async function loadData() {
  loading.value = true
  try {
    const res = await reviewApi.page({
      current: query.current,
      size: query.size,
      keyword: query.keyword || undefined,
      minScore: query.minScore ?? undefined,
      hasReply: query.hasReply ?? undefined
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

async function loadRatings() {
  try {
    const res = await reviewApi.doctorRating()
    ratingList.value = res.data || []
  } catch {
    ratingList.value = []
  }
}

function handleSearch() {
  query.current = 1
  loadData()
}

function handleReset() {
  query.keyword = ''
  query.minScore = null
  query.hasReply = null
  handleSearch()
}

// ==================== 回复 ====================
const replyVisible = ref(false)
const replyRow = ref(null)
const replyContent = ref('')
const replySubmitting = ref(false)

function openReply(row) {
  replyRow.value = row
  replyContent.value = row.replyContent || ''
  replyVisible.value = true
}

async function submitReply() {
  if (!replyContent.value.trim()) {
    ElMessage.warning('请输入回复内容')
    return
  }
  replySubmitting.value = true
  try {
    await reviewApi.reply(replyRow.value.id, replyContent.value)
    ElMessage.success('回复成功')
    replyVisible.value = false
    loadData()
  } catch {
    // 拦截器已提示
  } finally {
    replySubmitting.value = false
  }
}

function scoreType(score) {
  if (score >= 4) return 'success'
  if (score === 3) return 'warning'
  return 'danger'
}

onMounted(() => {
  loadData()
  loadRatings()
})
</script>

<template>
  <div class="page-container">
    <!-- 医生评分汇总 -->
    <el-card v-if="ratingList.length" shadow="never" class="mb-16">
      <template #header>
        <div class="card-header">
          <span>医护人员服务评分</span>
          <el-button link type="primary" @click="loadRatings">刷新</el-button>
        </div>
      </template>
      <el-table :data="ratingList" border stripe size="small">
        <el-table-column prop="doctorName" label="医护人员" width="120" />
        <el-table-column prop="reviewCount" label="评价数" width="90" align="center" />
        <el-table-column label="平均综合分" width="120" align="center">
          <template #default="{ row }">
            <el-tag :type="scoreType(row.avgOverallScore)" size="small">{{ row.avgOverallScore }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="avgAttitudeScore" label="服务态度" width="100" align="center" />
        <el-table-column prop="avgProfessionalScore" label="专业水平" width="100" align="center" />
        <el-table-column prop="avgPunctualityScore" label="准时程度" width="100" align="center" />
        <el-table-column label="好评率" min-width="160">
          <template #default="{ row }">
            <el-progress :percentage="Number(row.goodRate) || 0" :stroke-width="12"
              :status="Number(row.goodRate) >= 80 ? 'success' : 'warning'" />
          </template>
        </el-table-column>
        <el-table-column prop="badCount" label="差评数" width="90" align="center">
          <template #default="{ row }">
            <el-tag v-if="row.badCount > 0" type="danger" size="small">{{ row.badCount }}</el-tag>
            <span v-else>0</span>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-card shadow="never">
      <template #header>
        <div class="card-header">
          <span>服务评价</span>
          <el-button @click="loadData">刷新</el-button>
        </div>
      </template>

      <el-form :inline="true" class="search-form">
        <el-form-item label="关键字">
          <el-input v-model="query.keyword" placeholder="评价内容" clearable style="width: 180px"
            @keyup.enter="handleSearch" />
        </el-form-item>
        <el-form-item label="评分">
          <el-select v-model="query.minScore" placeholder="全部" clearable style="width: 140px">
            <el-option label="全部" :value="null" />
            <el-option label="4-5 分（好评）" :value="4" />
            <el-option label="1-3 分（一般及以下）" :value="1" />
          </el-select>
        </el-form-item>
        <el-form-item label="回复状态">
          <el-select v-model="query.hasReply" placeholder="全部" clearable style="width: 130px">
            <el-option label="已回复" :value="1" />
            <el-option label="未回复" :value="0" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="handleSearch">查询</el-button>
          <el-button @click="handleReset">重置</el-button>
        </el-form-item>
      </el-form>

      <el-table v-loading="loading" :data="tableData" border stripe>
        <el-table-column prop="appointmentNo" label="预约单号" width="165" />
        <el-table-column prop="elderlyName" label="老人" width="90" />
        <el-table-column prop="doctorName" label="医护人员" width="100" />
        <el-table-column prop="reviewerName" label="评价人" width="100" />
        <el-table-column label="综合评分" width="120" align="center">
          <template #default="{ row }">
            <el-rate :model-value="row.overallScore" disabled size="small" />
            <div class="score-label">{{ row.scoreLabel }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="content" label="评价内容" min-width="200" show-overflow-tooltip />
        <el-table-column label="回复" min-width="180">
          <template #default="{ row }">
            <span v-if="row.replyContent">{{ row.replyContent }}</span>
            <el-tag v-else type="warning" size="small">未回复</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="评价时间" width="160" />
        <el-table-column v-if="canReply" label="操作" width="90" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openReply(row)">
              {{ row.replyContent ? '修改回复' : '回复' }}
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination class="pager" layout="total, sizes, prev, pager, next" :total="total"
        :current-page="query.current" :page-size="query.size" :page-sizes="[10, 20, 50]"
        @current-change="(p) => { query.current = p; loadData() }"
        @size-change="(s) => { query.size = s; query.current = 1; loadData() }" />
    </el-card>

    <el-dialog v-model="replyVisible" title="回复评价" width="560px" destroy-on-close>
      <el-descriptions v-if="replyRow" :column="1" border class="mb-16">
        <el-descriptions-item label="预约单">{{ replyRow.appointmentNo }}</el-descriptions-item>
        <el-descriptions-item label="评分">{{ replyRow.overallScore }} 分（{{ replyRow.scoreLabel }}）</el-descriptions-item>
        <el-descriptions-item label="评价内容">{{ replyRow.content || '—' }}</el-descriptions-item>
      </el-descriptions>
      <el-input v-model="replyContent" type="textarea" :rows="4" maxlength="1000" show-word-limit
        placeholder="请输入回复内容" />
      <template #footer>
        <el-button @click="replyVisible = false">取 消</el-button>
        <el-button type="primary" :loading="replySubmitting" @click="submitReply">提 交</el-button>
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

.score-label {
  font-size: 12px;
  color: #909399;
}

.mb-16 {
  margin-bottom: 16px;
}
</style>
