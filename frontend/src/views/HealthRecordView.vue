<script setup>
import { ref, reactive, onMounted } from 'vue'
import { healthRecordApi, healthMetricApi } from '@/api/business'

const loading = ref(false)
const tableData = ref([])
const total = ref(0)
const query = reactive({ current: 1, size: 10, keyword: '', startDate: '', endDate: '' })

async function loadData() {
  loading.value = true
  try {
    const res = await healthRecordApi.page({
      current: query.current,
      size: query.size,
      keyword: query.keyword || undefined,
      startDate: query.startDate || undefined,
      endDate: query.endDate || undefined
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
  query.startDate = ''
  query.endDate = ''
  handleSearch()
}

// ==================== 报告详情 ====================
const detailVisible = ref(false)
const detail = ref(null)
/** 本次报告沉淀的结构化健康指标 */
const metrics = ref([])

async function openDetail(row) {
  try {
    const res = await healthRecordApi.detail(row.id)
    detail.value = res.data
    detailVisible.value = true
    // 本次报告沉淀的结构化指标，异步加载，失败不影响主体展示
    metrics.value = []
    try {
      const m = await healthMetricApi.byRecord(row.id)
      metrics.value = m.data || []
    } catch {
      metrics.value = []
    }
  } catch {
    // 拦截器已提示
  }
}

function metricLevelType(level) {
  return { 0: 'success', 1: 'warning', 2: 'danger', 3: 'info' }[level] || 'info'
}

function metricLevelText(level) {
  return { 0: '正常', 1: '偏高', 2: '偏高较多', 3: '偏低' }[level] ?? '未知'
}

/** 血压/血糖等异常值高亮 */
function bpType(row) {
  if (row.bloodPressureLabel === '偏高') return 'danger'
  if (row.bloodPressureLabel === '偏低') return 'warning'
  return 'success'
}

function bmiType(row) {
  if (row.bmiLabel === '肥胖') return 'danger'
  if (row.bmiLabel === '超重' || row.bmiLabel === '偏瘦') return 'warning'
  return 'success'
}

onMounted(loadData)
</script>

<template>
  <div class="page-container">
    <el-card shadow="never">
      <template #header>
        <div class="card-header">
          <span>体检报告</span>
          <el-button @click="loadData">刷新</el-button>
        </div>
      </template>

      <el-form :inline="true" class="search-form">
        <el-form-item label="报告编号">
          <el-input v-model="query.keyword" placeholder="报告编号" clearable style="width: 180px"
            @keyup.enter="handleSearch" />
        </el-form-item>
        <el-form-item label="出具日期">
          <el-date-picker v-model="query.startDate" type="date" placeholder="开始" value-format="YYYY-MM-DD"
            style="width: 150px" />
          <span class="sep">至</span>
          <el-date-picker v-model="query.endDate" type="date" placeholder="结束" value-format="YYYY-MM-DD"
            style="width: 150px" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="handleSearch">查询</el-button>
          <el-button @click="handleReset">重置</el-button>
        </el-form-item>
      </el-form>

      <el-table v-loading="loading" :data="tableData" border stripe>
        <el-table-column prop="reportNo" label="报告编号" width="170" />
        <el-table-column prop="appointmentNo" label="关联预约单" width="170" />
        <el-table-column prop="elderlyName" label="老人" width="90" />
        <el-table-column prop="elderlyAge" label="年龄" width="70" align="center">
          <template #default="{ row }">{{ row.elderlyAge ?? '—' }}</template>
        </el-table-column>
        <el-table-column prop="doctorName" label="体检医生" width="100" />
        <el-table-column prop="packageName" label="套餐" min-width="140" show-overflow-tooltip />
        <el-table-column label="BMI" width="110" align="center">
          <template #default="{ row }">
            <span v-if="row.bmi">{{ row.bmi }}</span>
            <el-tag v-if="row.bmiLabel" :type="bmiType(row)" size="small" class="ml-4">{{ row.bmiLabel }}</el-tag>
            <span v-if="!row.bmi">—</span>
          </template>
        </el-table-column>
        <el-table-column label="血压" width="140" align="center">
          <template #default="{ row }">
            <template v-if="row.bloodPressureHigh">
              {{ row.bloodPressureHigh }}/{{ row.bloodPressureLow }}
              <el-tag :type="bpType(row)" size="small" class="ml-4">{{ row.bloodPressureLabel }}</el-tag>
            </template>
            <span v-else>—</span>
          </template>
        </el-table-column>
        <el-table-column prop="reportTime" label="出具时间" width="160" />
        <el-table-column label="操作" width="90" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">查看</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination class="pager" layout="total, sizes, prev, pager, next" :total="total"
        :current-page="query.current" :page-size="query.size" :page-sizes="[10, 20, 50]"
        @current-change="(p) => { query.current = p; loadData() }"
        @size-change="(s) => { query.size = s; query.current = 1; loadData() }" />
    </el-card>

    <!-- 报告详情 -->
    <el-dialog v-model="detailVisible" title="体检报告详情" width="780px">
      <template v-if="detail">
        <el-descriptions :column="3" border class="mb-16">
          <el-descriptions-item label="报告编号">{{ detail.reportNo }}</el-descriptions-item>
          <el-descriptions-item label="关联预约">{{ detail.appointmentNo }}</el-descriptions-item>
          <el-descriptions-item label="出具时间">{{ detail.reportTime }}</el-descriptions-item>
          <el-descriptions-item label="老人">{{ detail.elderlyName }}</el-descriptions-item>
          <el-descriptions-item label="年龄">
            {{ detail.elderlyAge ?? '—' }}{{ detail.elderlyGenderLabel ? ' / ' + detail.elderlyGenderLabel : '' }}
          </el-descriptions-item>
          <el-descriptions-item label="体检医生">{{ detail.doctorName || '—' }}</el-descriptions-item>
          <el-descriptions-item label="体检套餐" :span="3">{{ detail.packageName || '—' }}</el-descriptions-item>
        </el-descriptions>

        <el-divider content-position="left">体征数据</el-divider>
        <el-descriptions :column="3" border class="mb-16">
          <el-descriptions-item label="身高">{{ detail.height ? detail.height + ' cm' : '—' }}</el-descriptions-item>
          <el-descriptions-item label="体重">{{ detail.weight ? detail.weight + ' kg' : '—' }}</el-descriptions-item>
          <el-descriptions-item label="BMI">
            {{ detail.bmi || '—' }}
            <el-tag v-if="detail.bmiLabel" :type="bmiType(detail)" size="small" class="ml-4">
              {{ detail.bmiLabel }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="收缩压">
            {{ detail.bloodPressureHigh ?? '—' }} mmHg
          </el-descriptions-item>
          <el-descriptions-item label="舒张压">
            {{ detail.bloodPressureLow ?? '—' }} mmHg
          </el-descriptions-item>
          <el-descriptions-item label="血压评价">
            <el-tag v-if="detail.bloodPressureLabel" :type="bpType(detail)" size="small">
              {{ detail.bloodPressureLabel }}
            </el-tag>
            <span v-else>—</span>
          </el-descriptions-item>
          <el-descriptions-item label="心率">
            {{ detail.heartRate ? detail.heartRate + ' 次/分' : '—' }}
          </el-descriptions-item>
          <el-descriptions-item label="血糖">
            {{ detail.bloodSugar ? detail.bloodSugar + ' mmol/L' : '—' }}
          </el-descriptions-item>
          <el-descriptions-item label="体温">
            {{ detail.temperature ? detail.temperature + ' ℃' : '—' }}
          </el-descriptions-item>
        </el-descriptions>

        <el-divider content-position="left">本次沉淀的健康指标</el-divider>
        <el-table v-if="metrics.length" :data="metrics" border stripe size="small" class="mb-16">
          <el-table-column prop="metricName" label="指标" width="110" />
          <el-table-column prop="metricValue" label="数值" width="100" align="center" />
          <el-table-column prop="unit" label="单位" width="90" />
          <el-table-column prop="normalRange" label="参考范围" min-width="130" />
          <el-table-column label="判定" width="110" align="center">
            <template #default="{ row }">
              <el-tag :type="metricLevelType(row.abnormalLevel)" size="small">
                {{ metricLevelText(row.abnormalLevel) }}
              </el-tag>
            </template>
          </el-table-column>
        </el-table>
        <el-empty v-else :image-size="60" description="该报告暂未沉淀结构化指标" class="mb-16" />

        <el-divider content-position="left">结论</el-divider>
        <el-descriptions :column="1" border>
          <el-descriptions-item label="体检结论">{{ detail.conclusion || '—' }}</el-descriptions-item>
          <el-descriptions-item label="健康建议">{{ detail.suggestion || '—' }}</el-descriptions-item>
          <el-descriptions-item label="异常项">
            <el-tag v-if="detail.abnormalItems" type="danger" size="small">{{ detail.abnormalItems }}</el-tag>
            <span v-else>无</span>
          </el-descriptions-item>
          <el-descriptions-item label="报告附件">
            <el-link v-if="detail.reportUrl" type="primary" :href="detail.reportUrl" target="_blank">
              查看附件
            </el-link>
            <span v-else>—</span>
          </el-descriptions-item>
        </el-descriptions>
      </template>
      <template #footer>
        <el-button @click="detailVisible = false">关 闭</el-button>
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

.ml-4 {
  margin-left: 4px;
}
</style>
