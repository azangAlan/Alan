<template>
  <div class="match-container">
    <el-card shadow="never">
      <template #header>
        <div class="card-header">
          <span><el-icon><Aim /></el-icon> 智能职位匹配</span>
          <el-button size="small" @click="router.push('/home')">返回首页</el-button>
        </div>
      </template>

      <!-- 搜索条件 -->
      <el-form :inline="true" :model="query" class="search-form">
        <el-form-item label="关键词">
          <el-input v-model="query.keyword" placeholder="职位名称/技能" clearable style="width: 220px;" />
        </el-form-item>
        <el-form-item label="期望薪资">
          <el-select v-model="query.salary" placeholder="不限" clearable style="width: 160px;">
            <el-option label="5k 以下" value="below5k" />
            <el-option label="5k-10k" value="5k_10k" />
            <el-option label="10k-20k" value="10k_20k" />
            <el-option label="20k-35k" value="20k_35k" />
            <el-option label="35k 以上" value="above35k" />
          </el-select>
        </el-form-item>
        <el-form-item label="城市">
          <el-input v-model="query.city" placeholder="如：北京" clearable style="width: 150px;" />
        </el-form-item>
        <el-form-item label="匹配方式">
          <el-checkbox v-model="useResume" border>基于我的简历智能匹配</el-checkbox>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="handleMatch" :loading="loading">
            <el-icon><Search /></el-icon> 开始匹配
          </el-button>
          <el-button @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <!-- 匹配结果 -->
      <div v-if="jobs.length === 0 && !loading" class="empty-state">
        <el-empty description="设置条件后点击「开始匹配」，系统将根据你的简历推荐合适岗位" :image-size="120" />
      </div>
      <div v-else-if="loading" class="loading-state">
        <el-icon class="is-loading" :size="36" color="#409EFF"><Loading /></el-icon>
        <p style="color: #909399; margin-top: 12px;">正在根据你的简历进行智能匹配...</p>
      </div>

      <el-table v-else :data="jobs" stripe border style="width: 100%">
        <el-table-column prop="title" label="职位名称" min-width="160" />
        <el-table-column prop="company" label="公司" width="180" />
        <el-table-column prop="salary" label="薪资" width="120">
          <template #default="{ row }">
            <el-tag type="danger">{{ row.salary }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="city" label="城市" width="100" />
        <el-table-column prop="experience" label="经验要求" width="110" />
        <el-table-column prop="education" label="学历要求" width="100" />
        <el-table-column prop="matchRate" label="匹配度" width="110">
          <template #default="{ row }">
            <el-progress :percentage="row.matchRate" :color="getMatchColor(row.matchRate)" :stroke-width="10" />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="160" fixed="right">
          <template #default="{ row }">
            <el-button size="small" type="primary" plain @click="showDetail(row)">查看详情</el-button>
            <el-button size="small" type="success" plain @click="applyJob(row)">投递简历</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <!-- 详情弹窗 -->
    <el-dialog v-model="detailVisible" title="职位详情" width="600px" destroy-on-close>
      <el-descriptions :column="1" border v-if="currentJob">
        <el-descriptions-item label="职位名称">{{ currentJob.title }}</el-descriptions-item>
        <el-descriptions-item label="公司">{{ currentJob.company }}</el-descriptions-item>
        <el-descriptions-item label="薪资">{{ currentJob.salary }}</el-descriptions-item>
        <el-descriptions-item label="地点">{{ currentJob.city }}</el-descriptions-item>
        <el-descriptions-item label="经验要求">{{ currentJob.experience }}</el-descriptions-item>
        <el-descriptions-item label="学历要求">{{ currentJob.education }}</el-descriptions-item>
        <el-descriptions-item label="匹配度">
          <el-tag :type="currentJob.matchRate >= 80 ? 'success' : currentJob.matchRate >= 50 ? 'warning' : 'danger'">
            {{ currentJob.matchRate }}%
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="职位描述">
          <div style="white-space: pre-line; line-height: 1.7;">{{ currentJob.description }}</div>
        </el-descriptions-item>
        <el-descriptions-item label="匹配原因">
          <div style="white-space: pre-line; line-height: 1.7; color: #67C23A;">{{ currentJob.matchReason }}</div>
        </el-descriptions-item>
      </el-descriptions>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive } from 'vue'
import { useRouter } from 'vue-router'
import { Aim, Search, Loading } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { matchjob } from '@/api/chat'

const router = useRouter()
const query = reactive({
  keyword: '',
  salary: '',
  city: ''
})
// 是否基于用户简历进行匹配（可选，默认开启）
const useResume = ref(true)
const jobs = ref([])
const loading = ref(false)
const detailVisible = ref(false)
const currentJob = ref(null)

function getMatchColor(rate) {
  if (rate >= 80) return '#67C23A'
  if (rate >= 50) return '#E6A23C'
  return '#F56C6C'
}

async function handleMatch() {
  loading.value = true
  jobs.value = []

  try {
    const user = JSON.parse(localStorage.getItem('user') || '{}')
    const res = await matchjob({
      keyword: query.keyword,
      salary: query.salary,
      city: query.city,
      // 勾选了“基于简历匹配”才把 userId 传给后端，后端据此查简历拼进 prompt
      userId: useResume.value ? user.id : null
    })
    jobs.value = res.data?.data || res.data?.jobs || []
    if (jobs.value.length === 0) {
      ElMessage.info('未找到匹配的职位，建议放宽筛选条件')
    }
  } catch (err) {
    console.error(err)
    // 无后端时展示 mock 数据方便调试
    jobs.value = getMockJobs()
    ElMessage.warning('后端服务暂不可用，当前显示模拟数据')
  } finally {
    loading.value = false
  }
}

function getMockJobs() {
  return [
    { id: 1, title: 'Java 开发工程师', company: '某互联网科技公司', salary: '15k-25k', city: '北京', experience: '3-5年', education: '本科', matchRate: 92, website: 'https://www.baidu.com/s?wd=Java开发工程师+招聘', description: '负责核心业务系统开发...\n\n任职要求：\n1. 精通 Java / Spring Boot\n2. 熟悉 MySQL / Redis\n3. 有良好的代码规范', matchReason: '- 你的 Java/Spring Boot 经验高度契合\n- 学历和年限均满足要求\n- 技能标签匹配度 95%' },
    { id: 2, title: '前端开发工程师', company: '某创新科技企业', salary: '12k-22k', city: '上海', experience: '1-3年', education: '本科', matchRate: 78, website: 'https://www.baidu.com/s?wd=前端开发工程师+招聘', description: '负责 Web 前端开发...\n\n任职要求：\n1. 熟悉 Vue / React\n2. 了解 Element UI\n3. 良好的前端工程化意识', matchReason: '- 你的前端技能基本符合要求\n- 建议补充更多项目经历' },
    { id: 3, title: '全栈工程师', company: '某创业公司', salary: '18k-30k', city: '深圳', experience: '3-5年', education: '本科', matchRate: 65, website: 'https://www.baidu.com/s?wd=全栈工程师+招聘', description: '全栈开发...\n\n任职要求：\n1. 前后端都能做\n2. 熟悉数据库设计\n3. 有产品思维优先', matchReason: '- 你有前后端基础，可以尝试\n- 建议丰富项目深度和广度' },
  ]
}

function resetQuery() {
  query.keyword = ''
  query.salary = ''
  query.city = ''
  jobs.value = []
}

function showDetail(row) {
  currentJob.value = row
  detailVisible.value = true
}

// 投递简历：新窗口打开公司官网（website 由 AI 生成；没有则用搜索引擎查公司名）
function applyJob(row) {
  const url = row.website && /^https?:\/\//.test(row.website)
    ? row.website
    : 'https://www.baidu.com/s?wd=' + encodeURIComponent(row.company + ' 官网 招聘')
  window.open(url, '_blank')
  ElMessage.success(`已在新窗口打开「${row.company}」官网，可前往投递简历`)
}
</script>

<style scoped>
.match-container {
  padding: 20px;
  min-height: calc(100vh - 60px);
  background-color: #f5f7fa;
}

.card-header {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 16px;
  font-weight: 500;
}

.search-form {
  margin-bottom: 20px;
  padding: 16px;
  background: #fff;
  border-radius: 6px;
}

.empty-state, .loading-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  height: 280px;
}
</style>
