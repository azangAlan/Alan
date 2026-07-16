<template>
  <div class="optimize-container">
    <el-row :gutter="20">
      <!-- 左：原始内容 -->
      <el-col :span="11">
        <el-card shadow="never">
          <template #header>
            <div class="card-header">
              <span>原始简历内容</span>
              <el-button size="small" @click="router.push('/home')">返回首页</el-button>
            </div>
          </template>
          <!-- 发送简历模块：勾选后从简历库选一份，自动载入到上方文本框 -->
          <div class="resume-send">
            <el-checkbox v-model="useMine">发送我的简历（从简历库载入）</el-checkbox>
            <el-select
              v-if="useMine"
              v-model="selectedResumeId"
              placeholder="选择一份简历"
              size="small"
              style="width: 220px; margin-left: 12px;"
              @change="fillFromResume"
            >
              <el-option v-for="r in myResumes" :key="r.id" :label="`${r.name} / ${r.education || '未填学历'}`" :value="r.id" />
            </el-select>
            <span v-if="useMine && myResumes.length === 0" class="tip">你还没有简历，请先到「我的简历」页创建</span>
          </div>

          <el-input v-model="originalContent" type="textarea" :rows="18" placeholder="粘贴或输入需要优化的简历内容..." style="margin-top: 12px;" />
          <div style="text-align: right; margin-top: 12px;">
            <el-select v-model="optimizeType" placeholder="选择优化方向" style="width: 140px; margin-right: 10px;">
              <el-option label="整体优化" value="overall" />
              <el-option label="语言表达" value="language" />
              <el-option label="结构排版" value="structure" />
              <el-option label="关键词优化" value="keywords" />
            </el-select>
            <el-button type="primary" :loading="loading" @click="handleOptimize">
              <el-icon><MagicStick /></el-icon> AI 优化
            </el-button>
          </div>
        </el-card>
      </el-col>

      <!-- 右：优化结果 -->
      <el-col :span="13">
        <el-card shadow="never">
          <template #header>
            <div class="card-header">
              <span>优化结果</span>
              <el-button v-if="optimizedContent" type="success" size="small" plain @click="copyResult">
                复制结果
              </el-button>
            </div>
          </template>
          <div v-if="!loading && !optimizedContent" class="empty-state">
            <el-empty description="点击「AI 优化」按钮开始优化" :image-size="100" />
          </div>
          <div v-else-if="loading" class="loading-state">
            <el-icon class="is-loading" :size="32" color="#409EFF"><Loading /></el-icon>
            <p>AI 正在分析并优化您的简历...</p>
          </div>
          <div v-else class="result-content" v-html="renderResult(optimizedContent)"></div>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { MagicStick, Loading } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { optimize } from '@/api/chat'
import { listResumeByUser } from '@/api/resume'

const router = useRouter()
const originalContent = ref('')
const optimizedContent = ref('')
const optimizeType = ref('overall')
const loading = ref(false)

// 发送简历模块状态
const useMine = ref(false)
const myResumes = ref([])
const selectedResumeId = ref(null)

onMounted(() => {
  const user = JSON.parse(localStorage.getItem('user') || '{}')
  if (user.id) {
    listResumeByUser(user.id).then(res => {
      if (res.data.code === '200') myResumes.value = res.data.data || []
    })
  }
})

// 把选中的简历拼成文本，载入到优化框
function fillFromResume(id) {
  const r = myResumes.value.find(x => x.id === id)
  if (!r) return
  originalContent.value = buildResumeText(r)
  ElMessage.success(`已载入「${r.name}」的简历，可编辑后点击 AI 优化`)
}

function buildResumeText(r) {
  return [
    `姓名：${r.name || ''}`,
    `性别：${r.sex || ''}　年龄：${r.age || ''}`,
    `手机：${r.phone || ''}　邮箱：${r.email || ''}`,
    `学历：${r.education || ''}　学校：${r.school || ''}`,
    `地址：${r.address || ''}`,
    '',
    '【工作经历】',
    r.workExperience || '（无）',
    '',
    '【项目经历】',
    r.projectExperience || '（无）',
    '',
    '【技能】',
    r.skill || '（无）',
    '',
    '【爱好】',
    r.hobby || '（无）'
  ].join('\n')
}

function renderResult(text) {
  return text.replace(/\n/g, '<br/>').replace(/#{1,3}\s(.+)/g, '<strong>$1</strong>')
}

async function handleOptimize() {
  if (!originalContent.value.trim()) {
    ElMessage.warning('请先输入需要优化的简历内容')
    return
  }

  loading.value = true
  optimizedContent.value = ''

  try {
    const res = await optimize({
      content: originalContent.value,
      type: optimizeType.value
    })
    optimizedContent.value = res.data?.data || res.data?.result || '优化完成，但未返回结果。'
  } catch (err) {
    console.error(err)
    ElMessage.error('优化请求失败，请检查网络或后端服务')
  } finally {
    loading.value = false
  }
}

function copyResult() {
  navigator.clipboard.writeText(optimizedContent.value.replace(/<[^>]+>/g, '')).then(() => {
    ElMessage.success('已复制到剪贴板')
  }).catch(() => {
    ElMessage.error('复制失败')
  })
}
</script>

<style scoped>
.optimize-container {
  padding: 20px;
  min-height: calc(100vh - 60px);
  background-color: #f5f7fa;
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.resume-send {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 4px;
  padding: 10px 12px;
  background: #f0f7ff;
  border: 1px dashed #b3d8ff;
  border-radius: 6px;
}
.resume-send .tip {
  color: #e6a23c;
  font-size: 13px;
  margin-left: 8px;
}

.empty-state, .loading-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  height: 350px;
  color: #909399;
}

.loading-state p {
  margin-top: 12px;
}

.result-content {
  line-height: 1.8;
  white-space: pre-line;
  font-size: 14px;
  color: #303133;
}
</style>
