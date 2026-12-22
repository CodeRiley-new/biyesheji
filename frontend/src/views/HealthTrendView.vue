<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { elderlyApi, healthMetricApi } from '@/api/business'

const loading = ref(false)
const elderList = ref([])
const selectedElderlyId = ref(null)
const trendList = ref([])
const activeMetric = ref(null)

/** 加载老人列表（管理员看全部，老人/家属看自己名下） */
async function loadElders() {
  try {
    const res = await elderlyApi.page({ current: 1, size: 100 })
    elderList.value = res.data.records || []
    if (elderList.value.length) {
      selectedElderlyId.value = elderList.value[0].id
      await loadTrend()
    }
  } catch {
    elderList.value = []
  }
}

async function loadTrend() {
  if (!selectedElderlyId.value) {
    trendList.value = []
    return
  }
  loading.value = true
  try {
    const res = await healthMetricApi.trend(selectedElderlyId.value)
    trendList.value = res.data || []
    // 默认选中第一个有数据的指标
    activeMetric.value = trendList.value[0] || null
  } catch {
    trendList.value = []
    activeMetric.value = null
  } finally {
    loading.value = false
  }
}

function onElderlyChange() {
  loadTrend()
}

function selectMetric(m) {
  activeMetric.value = m
}

/** 异常等级文本与颜色 */
function levelText(level) {
  return { 0: '正常', 1: '偏高', 2: '偏高较多', 3: '偏低' }[level] ?? '未知'
}

function levelType(level) {
  return { 0: 'success', 1: 'warning', 2: 'danger', 3: 'info' }[level] || 'info'
}

function trendType(trend) {
  return { up: 'danger', down: 'success', stable: 'info' }[trend] || 'info'
}

/**
 * 用 SVG 绘制折线图。
 * 数据点按时间升序，x 均匀分布，y 按值域映射（留 10% 边距）。
 */
const chart = computed(() => {
  const m = activeMetric.value
  if (!m || !m.points || m.points.length === 0) {
    return null
  }
  const W = 720
  const H = 240
  const PAD = 40
  const points = m.points.map((p) => Number(p.value))
  const max = Math.max(...points)
  const min = Math.min(...points)
  // 值域扁平时给一个最小跨度，避免除零
  const span = max - min === 0 ? 1 : max - min
  const n = points.length

  const coords = points.map((v, i) => {
    const x = n === 1 ? W / 2 : PAD + (i * (W - PAD * 2)) / (n - 1)
    const y = H - PAD - ((v - min) / span) * (H - PAD * 2)
    return { x, y: PAD + (y - PAD), v, raw: m.points[i] }
  })

  const polyline = coords.map((c) => `${c.x},${c.y}`).join(' ')
  const areaPath = `M ${coords[0].x},${H - PAD} ` +
    coords.map((c) => `L ${c.x},${c.y}`).join(' ') +
    ` L ${coords[n - 1].x},${H - PAD} Z`

  return { W, H, PAD, coords, polyline, areaPath, max, min }
})

onMounted(loadElders)
</script>

<template>
  <div class="page-container">
    <el-card shadow="never" class="mb-16">
      <template #header>
        <div class="card-header">
          <span>健康指标趋势</span>
          <div class="header-right">
            <el-select v-model="selectedElderlyId" placeholder="选择老人" style="width: 200px"
              @change="onElderlyChange">
              <el-option v-for="e in elderList" :key="e.id" :label="`${e.name}（${e.age ?? '?'}岁）`"
                :value="e.id" />
            </el-select>
            <el-button @click="loadTrend">刷新</el-button>
          </div>
        </div>
      </template>

      <el-empty v-if="!elderList.length" description="暂无老人档案数据" />

      <template v-else>
        <el-alert type="info" :closable="false" class="mb-16" show-icon
          title="指标来自每次体检报告的体征数据，按时间聚合后可观察同一指标的长期变化趋势。" />

        <!-- 指标卡片 -->
        <el-row :gutter="12" class="mb-16">
          <el-col v-for="m in trendList" :key="m.metricCode" :xs="12" :sm="8" :md="6">
            <el-card shadow="hover" :class="['metric-card', { active: activeMetric?.metricCode === m.metricCode }]"
              @click="selectMetric(m)">
              <div class="metric-name">
                {{ m.metricName }}
                <el-tag :type="levelType(m.latestAbnormalLevel)" size="small">
                  {{ levelText(m.latestAbnormalLevel) }}
                </el-tag>
              </div>
              <div class="metric-value">
                {{ m.latestValue }}
                <span class="metric-unit">{{ m.unit && m.unit !== '—' ? m.unit : '' }}</span>
              </div>
              <div class="metric-meta">
                共 {{ m.count }} 次 · 异常 {{ m.abnormalCount }} 次
              </div>
              <div class="metric-trend">
                <el-tag :type="trendType(m.trend)" size="small" effect="plain">{{ m.trendDesc }}</el-tag>
              </div>
            </el-card>
          </el-col>
        </el-row>

        <el-empty v-if="!trendList.length" description="该老人暂无体检指标数据" />

        <!-- 趋势图 -->
        <el-card v-if="activeMetric" shadow="never">
          <template #header>
            <div class="card-header">
              <span>
                {{ activeMetric.metricName }} 趋势
                <span class="text-muted">（参考范围：{{ activeMetric.normalRange || '—' }}）</span>
              </span>
              <div class="stat-inline">
                最大 {{ activeMetric.maxValue }} · 最小 {{ activeMetric.minValue }} ·
                平均 {{ activeMetric.avgValue }}
              </div>
            </div>
          </template>

          <svg v-if="chart" :viewBox="`0 0 ${chart.W} ${chart.H}`" class="chart">
            <!-- 网格线 -->
            <line v-for="i in 4" :key="i" :x1="chart.PAD" :x2="chart.W - chart.PAD"
              :y1="chart.PAD + ((chart.H - chart.PAD * 2) / 3) * (i - 1)"
              :y2="chart.PAD + ((chart.H - chart.PAD * 2) / 3) * (i - 1)"
              stroke="#ebeef5" stroke-width="1" />

            <!-- 面积 -->
            <path :d="chart.areaPath" fill="#409eff" opacity="0.08" />

            <!-- 折线 -->
            <polyline :points="chart.polyline" fill="none" stroke="#409eff" stroke-width="2.5"
              stroke-linejoin="round" stroke-linecap="round" />

            <!-- 数据点 -->
            <g v-for="(c, idx) in chart.coords" :key="idx">
              <circle :cx="c.x" :cy="c.y" r="4.5"
                :fill="c.raw.abnormalLevel > 0 ? '#f56c6c' : '#409eff'" stroke="#fff" stroke-width="1.5" />
              <text :x="c.x" :y="c.y - 11" text-anchor="middle" font-size="11" fill="#606266">
                {{ c.v }}
              </text>
              <text :x="c.x" :y="chart.H - 14" text-anchor="middle" font-size="10" fill="#909399">
                {{ String(c.raw.measuredAt || '').slice(5, 10) }}
              </text>
            </g>
          </svg>

          <el-empty v-else description="暂无可绘制的数据点" />

          <el-alert type="warning" :closable="false" show-icon class="mt-16"
            title="红色数据点表示该次测量值超出参考范围，建议重点关注并随访。"
            :description="`异常 ${activeMetric.abnormalCount} 次 / 共 ${activeMetric.count} 次测量`" />
        </el-card>
      </template>
    </el-card>
  </div>
</template>

<style scoped>
.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.header-right {
  display: flex;
  gap: 10px;
}

.metric-card {
  margin-bottom: 12px;
  cursor: pointer;
  transition: all 0.2s;
}

.metric-card.active {
  border-color: #409eff;
  box-shadow: 0 0 0 1px #409eff inset;
}

.metric-name {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: #606266;
  margin-bottom: 6px;
}

.metric-value {
  font-size: 24px;
  font-weight: 600;
  line-height: 1.2;
}

.metric-unit {
  font-size: 12px;
  color: #909399;
  font-weight: normal;
}

.metric-meta {
  font-size: 12px;
  color: #909399;
  margin: 4px 0;
}

.metric-trend {
  margin-top: 4px;
}

.stat-inline {
  font-size: 13px;
  color: #606266;
}

.chart {
  width: 100%;
  height: auto;
}

.text-muted {
  color: #909399;
  font-weight: normal;
  font-size: 13px;
}

.mb-16 {
  margin-bottom: 16px;
}

.mt-16 {
  margin-top: 16px;
}
</style>
