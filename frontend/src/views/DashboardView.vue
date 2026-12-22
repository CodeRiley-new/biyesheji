<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { dashboardApi } from '@/api/business'
import { useUserStore } from '@/stores/user'
import { appointmentStatusText, appointmentStatusType } from '@/utils/dict'

const router = useRouter()
const userStore = useUserStore()

const loading = ref(false)
const data = ref(null)

async function loadData() {
  loading.value = true
  try {
    const res = await dashboardApi.get()
    data.value = res.data
  } catch {
    data.value = null
  } finally {
    loading.value = false
  }
}

/** 状态分布转成数组，便于 v-for */
function distributionList() {
  if (!data.value?.statusDistribution) return []
  return Object.entries(data.value.statusDistribution).map(([status, count]) => ({
    status: Number(status),
    text: appointmentStatusText(Number(status)),
    type: appointmentStatusType(Number(status)),
    count
  }))
}

/** 近 7 天趋势最大值，用于计算柱高 */
function maxDaily() {
  const values = Object.values(data.value?.recentDailyCount || {})
  return values.length ? Math.max(...values, 1) : 1
}

onMounted(loadData)
</script>

<template>
  <div v-loading="loading" class="page-container">
    <el-row :gutter="16" class="mb-16">
      <el-col :xs="12" :sm="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat">
            <el-icon :size="34" color="#409eff"><Calendar /></el-icon>
            <div>
              <div class="stat-value">{{ data?.appointmentTotal ?? 0 }}</div>
              <div class="stat-label">预约总数</div>
            </div>
          </div>
        </el-card>
      </el-col>
      <el-col :xs="12" :sm="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat">
            <el-icon :size="34" color="#e6a23c"><AlarmClock /></el-icon>
            <div>
              <div class="stat-value">{{ data?.pendingDispatchCount ?? 0 }}</div>
              <div class="stat-label">待派单</div>
            </div>
          </div>
        </el-card>
      </el-col>
      <el-col :xs="12" :sm="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat">
            <el-icon :size="34" color="#909399"><Van /></el-icon>
            <div>
              <div class="stat-value">{{ data?.processingCount ?? 0 }}</div>
              <div class="stat-label">进行中</div>
            </div>
          </div>
        </el-card>
      </el-col>
      <el-col :xs="12" :sm="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat">
            <el-icon :size="34" color="#67c23a"><CircleCheck /></el-icon>
            <div>
              <div class="stat-value">{{ data?.monthFinishedCount ?? 0 }}</div>
              <div class="stat-label">本月已完成</div>
            </div>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <el-row :gutter="16" class="mb-16">
      <el-col :xs="24" :md="12">
        <el-card shadow="never" class="chart-card">
          <template #header><span>预约状态分布</span></template>
          <div class="dist">
            <div v-for="d in distributionList()" :key="d.status" class="dist-item">
              <el-tag :type="d.type" size="small" class="dist-tag">{{ d.text }}</el-tag>
              <div class="dist-bar-wrap">
                <div class="dist-bar"
                  :style="{ width: (data?.appointmentTotal ? (d.count / data.appointmentTotal) * 100 : 0) + '%' }">
                </div>
              </div>
              <span class="dist-count">{{ d.count }}</span>
            </div>
          </div>
        </el-card>
      </el-col>

      <el-col :xs="24" :md="12">
        <el-card shadow="never" class="chart-card">
          <template #header><span>近 7 天预约量</span></template>
          <div class="trend">
            <div v-for="(count, day) in (data?.recentDailyCount || {})" :key="day" class="trend-col">
              <div class="trend-count">{{ count }}</div>
              <div class="trend-bar" :style="{ height: (count / maxDaily()) * 100 + '%' }"></div>
              <div class="trend-day">{{ String(day).slice(5) }}</div>
            </div>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <el-card shadow="never" class="mb-16">
      <template #header>
        <div class="card-header">
          <span>基础数据</span>
          <el-tag type="success" size="small">{{ userStore.roleLabel() }}</el-tag>
        </div>
      </template>
      <el-descriptions :column="3" border>
        <el-descriptions-item label="当前用户">{{ userStore.realName }}</el-descriptions-item>
        <el-descriptions-item label="账号">{{ userStore.userInfo?.username }}</el-descriptions-item>
        <el-descriptions-item label="在册老人">{{ data?.elderlyTotal ?? '-' }}</el-descriptions-item>
        <el-descriptions-item label="启用套餐">{{ data?.packageTotal ?? '-' }}</el-descriptions-item>
        <el-descriptions-item label="医护人员">{{ data?.doctorTotal ?? '-' }}</el-descriptions-item>
        <el-descriptions-item label="已取消">{{ data?.cancelledCount ?? '-' }}</el-descriptions-item>
      </el-descriptions>
    </el-card>

    <el-card shadow="never">
      <template #header>
        <div class="card-header">
          <span>最近预约</span>
          <el-button link type="primary" @click="router.push('/appointment')">查看全部</el-button>
        </div>
      </template>
      <el-table :data="data?.recentAppointments || []" border stripe size="small">
        <el-table-column prop="appointmentNo" label="预约单号" width="170" />
        <el-table-column prop="elderlyName" label="老人" width="90" />
        <el-table-column prop="packageName" label="套餐" min-width="150" show-overflow-tooltip />
        <el-table-column label="医护人员" width="100">
          <template #default="{ row }">{{ row.doctorName || '未派单' }}</template>
        </el-table-column>
        <el-table-column prop="appointmentTime" label="上门时间" width="160" />
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="appointmentStatusType(row.status)" size="small">
              {{ appointmentStatusText(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!data?.recentAppointments?.length" description="暂无预约数据" />
    </el-card>
  </div>
</template>

<style scoped>
.stat-card {
  margin-bottom: 16px;
}

.stat {
  display: flex;
  align-items: center;
  gap: 14px;
}

.stat-value {
  font-size: 22px;
  font-weight: 600;
  line-height: 1.2;
}

.stat-label {
  font-size: 13px;
  color: #909399;
}

.chart-card {
  margin-bottom: 16px;
}

.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.dist-item {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 10px;
}

.dist-tag {
  width: 72px;
  text-align: center;
}

.dist-bar-wrap {
  flex: 1;
  height: 16px;
  background: #f0f2f5;
  border-radius: 8px;
  overflow: hidden;
}

.dist-bar {
  height: 100%;
  background: #409eff;
  border-radius: 8px;
  transition: width 0.3s;
  min-width: 2px;
}

.dist-count {
  width: 30px;
  text-align: right;
  color: #606266;
  font-size: 13px;
}

.trend {
  display: flex;
  align-items: flex-end;
  justify-content: space-around;
  height: 180px;
  padding-top: 10px;
}

.trend-col {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: flex-end;
  height: 100%;
  width: 12%;
}

.trend-count {
  font-size: 12px;
  color: #606266;
  margin-bottom: 2px;
}

.trend-bar {
  width: 60%;
  background: linear-gradient(180deg, #79bbff, #409eff);
  border-radius: 4px 4px 0 0;
  min-height: 2px;
  transition: height 0.3s;
}

.trend-day {
  font-size: 11px;
  color: #909399;
  margin-top: 6px;
  white-space: nowrap;
}
</style>
