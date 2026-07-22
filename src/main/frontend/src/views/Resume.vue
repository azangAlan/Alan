<template>
  <div class="resume-container">
    <el-row :gutter="20">
      <!-- 左侧：表单 + 预览 -->
      <el-col :span="14">
        <el-card shadow="never">
          <template #header>
            <div class="card-header">
              <span>{{ form.id ? '编辑简历' : '新建简历' }}</span>
              <div>
                <el-button size="small" @click="$router.push('/home')">返回首页</el-button>
                <el-button size="small" @click="saveAsImage" :loading="savingFile">存为图片</el-button>
                <el-button size="small" type="warning" @click="saveAsPdf" :loading="savingFile">存为PDF</el-button>
                <el-button type="primary" size="small" @click="handleSave" :loading="saving">保存</el-button>
                <el-button size="small" @click="resetForm">重置</el-button>
              </div>
            </div>
          </template>

          <el-form :model="form" :rules="rules" ref="formRef" label-width="90px">
            <el-divider content-position="left">基本信息</el-divider>
            <el-row :gutter="16">
              <el-col :span="12">
                <el-form-item label="姓名" prop="name">
                  <el-input v-model="form.name" placeholder="请输入姓名" />
                </el-form-item>
              </el-col>
              <el-col :span="6">
                <el-form-item label="性别" prop="sex">
                  <el-radio-group v-model="form.sex">
                    <el-radio value="男">男</el-radio>
                    <el-radio value="女">女</el-radio>
                  </el-radio-group>
                </el-form-item>
              </el-col>
              <el-col :span="6">
                <el-form-item label="年龄" prop="age">
                  <el-input-number v-model="form.age" :min="16" :max="70" controls-position="right" />
                </el-form-item>
              </el-col>
            </el-row>
            <el-row :gutter="16">
              <el-col :span="12">
                <el-form-item label="手机号" prop="phone">
                  <el-input v-model="form.phone" placeholder="请输入手机号" />
                </el-form-item>
              </el-col>
              <el-col :span="12">
                <el-form-item label="邮箱" prop="email">
                  <el-input v-model="form.email" placeholder="请输入邮箱" />
                </el-form-item>
              </el-col>
            </el-row>
            <el-form-item label="地址" prop="address">
              <el-input v-model="form.address" placeholder="请输入地址" />
            </el-form-item>
            <el-form-item label="学历" prop="education">
              <el-select v-model="form.education" placeholder="请选择学历" style="width: 100%">
                <el-option value="高中及以下" label="高中及以下" />
                <el-option value="大专" label="大专" />
                <el-option value="本科" label="本科" />
                <el-option value="硕士" label="硕士" />
                <el-option value="博士" label="博士" />
              </el-select>
            </el-form-item>
            <el-form-item label="毕业学校" prop="school">
              <el-input v-model="form.school" placeholder="请输入毕业院校" />
            </el-form-item>
            <el-form-item label="主修课程" prop="majorCourses">
              <el-input v-model="form.majorCourses" type="textarea" :rows="2" placeholder="填写主修课程，如：数据结构、计算机网络、操作系统…" />
            </el-form-item>

            <el-divider content-position="left">经历信息</el-divider>
            <el-form-item label="工作经历" prop="workExperience">
              <el-input v-model="form.workExperience" type="textarea" :rows="4" placeholder="描述工作经历..." />
            </el-form-item>
            <el-form-item label="项目经历" prop="projectExperience">
              <el-input v-model="form.projectExperience" type="textarea" :rows="4" placeholder="描述项目经历..." />
            </el-form-item>

            <el-divider content-position="left">其他</el-divider>
            <el-form-item label="技能" prop="skill">
              <el-input v-model="form.skill" type="textarea" :rows="3" placeholder="列出专业技能..." />
            </el-form-item>
            <el-form-item label="爱好" prop="hobby">
              <el-input v-model="form.hobby" placeholder="兴趣爱好" />
            </el-form-item>
          </el-form>
        </el-card>

        <!-- 简历预览（html2canvas 截图 / html2pdf 导出 PDF 的目标 DOM） -->
        <el-card shadow="never" style="margin-top: 20px;">
          <template #header>
            <span>简历预览（导出效果）</span>
          </template>
          <div id="resumePreview" class="rp-wrapper">
            <!-- 头部 -->
            <div class="rp-header">
              <div class="rp-header-left">
                <h1 class="rp-name">{{ form.name || '姓名' }}</h1>
                <p class="rp-tagline">如果热情褪去，请把责任继续！</p>
              </div>
              <div class="rp-avatar">{{ (form.name || '?')[0] }}</div>
            </div>

            <!-- 基本信息网格 -->
            <div class="rp-info-grid">
              <div><span class="rp-label">姓　名：</span>{{ form.name || '—' }}</div>
              <div><span class="rp-label">出生年月：</span>—</div>
              <div><span class="rp-label">民　族：</span>{{ form.sex === '女' ? '汉' : '汉' }}</div>
              <div><span class="rp-label">身　高：</span>—</div>
              <div><span class="rp-label">现居地址：</span>{{ form.address || '—' }}</div>
              <div><span class="rp-label">政治面貌：</span>共青团员</div>
              <div><span class="rp-label">联系电话：</span>{{ form.phone || '—' }}</div>
              <div><span class="rp-label">毕业院校：</span>{{ form.school || '—' }}</div>
              <div><span class="rp-label">邮　箱：</span>{{ form.email || '—' }}</div>
              <div><span class="rp-label">学　历：</span>{{ form.education || '—' }}</div>
            </div>

            <!-- 教育背景 -->
            <div class="rp-section">
              <div class="rp-section-bar"><span class="rp-icon">&#128218;</span> 教育背景</div>
              <div class="rp-section-body">
                <div class="rp-timeline-head"><span>— — ~ 现在</span><span>{{ form.school || '学校' }}</span><span>{{ form.education || '专业' }}</span></div>
                <p class="rp-text"><span class="rp-courses-label">主修课程：</span>{{ form.majorCourses || '—' }}</p>
              </div>
            </div>

            <!-- 工作经历 -->
            <div class="rp-section">
              <div class="rp-section-bar"><span class="rp-icon">&#128188;</span> 工作经历</div>
              <div class="rp-section-body">
                <div class="rp-timeline-head"><span>— — ~ 现在</span><span>{{ form.name || '公司' }}</span><span>岗位</span></div>
                <ul class="rp-list">
                  <li v-if="form.workExperience">{{ form.workExperience.split('\n')[0] || '—' }}</li>
                  <li v-else>—</li>
                  <li v-if="form.workExperience && form.workExperience.split('\n').length > 1">{{ form.workExperience.split('\n')[1] }}</li>
                </ul>
              </div>
            </div>

            <!-- 项目经历 -->
            <div class="rp-section">
              <div class="rp-section-bar"><span class="rp-icon">&#128203;</span> 项目经历</div>
              <div class="rp-section-body">
                <div class="rp-timeline-head"><span>— — ~ 现在</span><span>{{ form.name || '项目' }}</span><span>角色</span></div>
                <ul class="rp-list">
                  <li v-if="form.projectExperience">{{ form.projectExperience.split('\n')[0] || '—' }}</li>
                  <li v-else>—</li>
                  <li v-if="form.projectExperience && form.projectExperience.split('\n').length > 1">{{ form.projectExperience.split('\n')[1] }}</li>
                </ul>
              </div>
            </div>

            <!-- 技能特长 -->
            <div class="rp-section">
              <div class="rp-section-bar"><span class="rp-icon">&#9989;</span> 技能特长</div>
              <div class="rp-section-body">
                <p class="rp-text">{{ form.skill || '—' }}</p>
              </div>
            </div>

            <!-- 自我评价 -->
            <div class="rp-section">
              <div class="rp-section-bar"><span class="rp-icon">&#9997;</span> 自我评价</div>
              <div class="rp-section-body">
                <p class="rp-text">{{ form.hobby || '—' }}</p>
              </div>
            </div>
          </div>
        </el-card>
      </el-col>

      <!-- 右侧：列表 -->
      <el-col :span="10">
        <el-card shadow="never">
          <template #header>
            <span>我的简历列表</span>
          </template>
          <el-table :data="tableData" border stripe size="small" empty-text="暂无简历，请新建">
            <el-table-column prop="name" label="姓名" width="70" />
            <el-table-column prop="education" label="学历" width="85" />
            <el-table-column prop="school" label="学校" width="120" />
            <el-table-column prop="phone" label="手机号" width="115" />
            <el-table-column label="操作" width="180" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="handleEdit(row)">编辑</el-button>
                <el-button link type="success" size="small" @click="handleView(row)">查看</el-button>
                <el-popconfirm title="确定删除？" @confirm="handleDelete(row)">
                  <template #reference>
                    <el-button link type="danger" size="small">删除</el-button>
                  </template>
                </el-popconfirm>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-col>
    </el-row>

    <!-- 查看简历弹窗：从 MongoDB 取图片 / PDF 展示 -->
    <el-dialog v-model="viewVisible" title="简历查看" width="720px" destroy-on-close>
      <div v-loading="viewLoading" element-loading-text="正在从数据库读取...">
        <template v-if="viewImageUrl">
          <h4 style="margin-bottom:8px;">图片版简历</h4>
          <img :src="viewImageUrl" alt="简历图片" class="view-img" />
        </template>
        <template v-if="viewPdfUrl">
          <h4 style="margin-top:16px; margin-bottom:8px;">PDF 版简历</h4>
          <iframe :src="viewPdfUrl" class="view-pdf" frameborder="0"></iframe>
          <el-button type="primary" style="margin-top:8px;" @click="downloadPdf">下载 PDF</el-button>
        </template>
        <el-empty v-if="!viewImageUrl && !viewPdfUrl && !viewLoading"
          description="该简历尚未生成图片/PDF，请先在左侧点击「存为图片」或「存为PDF」" />
      </div>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import html2canvas from 'html2canvas'
import html2pdf from 'html2pdf.js'
import { addResume, updateResume, deleteResume, listResumeByUser, saveResumeFile, getResumeFile, listResumeFiles } from '@/api/resume'

const formRef = ref(null)
const saving = ref(false)
const savingFile = ref(false)
const tableData = ref([])
const userId = ref(null)

// 查看弹窗状态
const viewVisible = ref(false)
const viewLoading = ref(false)
const viewImageUrl = ref('')
const viewPdfUrl = ref('')
const viewPdfBase64 = ref('')

const defaultForm = () => ({
  id: null,
  userId: null,
  name: '',
  sex: '男',
  age: null,
  phone: '',
  email: '',
  address: '',
  education: '',
  school: '',
  majorCourses: '',
  workExperience: '',
  projectExperience: '',
  skill: '',
  hobby: ''
})

const form = reactive(defaultForm())

const rules = {
  name: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  phone: [{ required: true, message: '请输入手机号', trigger: 'blur' }]
}

onMounted(() => {
  initUser()
  loadResume()
})

function initUser() {
  const user = JSON.parse(localStorage.getItem('user') || '{}')
  if (!user.id) {
    ElMessage.warning('未检测到登录信息，请先登录')
    return
  }
  userId.value = user.id
  form.userId = user.id
}

function loadResume() {
  if (!userId.value) return
  listResumeByUser(userId.value).then(res => {
    if (res.data.code === '200') {
      tableData.value = res.data.data || []
    }
  })
}

// 导出前必须先保存，拿到 resumeId 才能和 MongoDB 里的文件关联
async function ensureSaved() {
  if (!form.id) {
    ElMessage.warning('请先点击「保存」简历后再导出')
    return false
  }
  return true
}

// 存为图片：把预览区截图 -> PNG base64 -> 上传 MongoDB
async function saveAsImage() {
  if (!(await ensureSaved())) return
  savingFile.value = true
  try {
    const el = document.getElementById('resumePreview')
    const canvas = await html2canvas(el, { backgroundColor: '#ffffff', scale: 2 })
    const base64 = canvas.toDataURL('image/png').split(',')[1]
    const res = await saveResumeFile({
      resumeId: form.id,
      userId: userId.value,
      fileType: 'image',
      fileName: `${form.name || 'resume'}_简历.png`,
      data: base64
    })
    if (res.data.code === '200') ElMessage.success('已保存为图片到数据库')
    else ElMessage.error(res.data.msg || '保存失败')
  } catch (e) {
    console.error(e)
    ElMessage.error('生成图片失败')
  } finally {
    savingFile.value = false
  }
}

/**
 * 存为 PDF：
 * 原理 —— html2pdf.js 内部就是 "html2canvas(截DOM成图) + jsPDF(把图塞进PDF页面)"。
 * 所以它和存为图片用的是同一个 #resumePreview 预览区，
 * 只是输出格式不同：一个出 PNG，一个出 PDF。
 */
async function saveAsPdf() {
  if (!(await ensureSaved())) return
  savingFile.value = true
  try {
    const el = document.getElementById('resumePreview')
    // html2pdf 返回 Promise<Pdf>
    const pdfBlob = await html2pdf().set({
      margin: [10, 10, 10, 10],
      filename: `${form.name || 'resume'}_简历.pdf`,
      image: { type: 'jpeg', quality: 0.98 },
      html2canvas: { scale: 2, useCORS: true },
      jsPDF: { unit: 'mm', format: 'a4', orientation: 'portrait' }
    }).from(el).outputPdf('blob')

    // Blob -> base64 字符串，原样存进 Mongo
    const reader = new FileReader()
    await new Promise((resolve) => {
      reader.onloadend = resolve
      reader.readAsDataURL(pdfBlob)
    })
    // reader.result 是 "data:application/pdf;base64,xxxxx"，去掉前缀
    const base64 = reader.result.split(',')[1]

    const res = await saveResumeFile({
      resumeId: form.id,
      userId: userId.value,
      fileType: 'pdf',
      fileName: `${form.name || 'resume'}_简历.pdf`,
      data: base64
    })
    if (res.data.code === '200') ElMessage.success('已保存为PDF到数据库')
    else ElMessage.error(res.data.msg || '保存失败')
  } catch (e) {
    console.error(e)
    ElMessage.error('生成PDF失败')
  } finally {
    savingFile.value = false
  }
}

/**
 * 查看：从 MongoDB 拉取该简历的图片 / PDF。
 * 图片用 <img src="data:image/png;base64,..."> 直接渲染。
 * PDF 用 data URL 给 <iframe src="data:..."> 浏览器原生渲染（所有现代浏览器都支持）。
 */
async function handleView(row) {
  if (!row.id) {
    ElMessage.warning('请先保存简历')
    return
  }
  viewVisible.value = true
  viewLoading.value = true
  viewImageUrl.value = ''
  viewPdfUrl.value = ''
  viewPdfBase64.value = ''
  try {
    const listRes = await listResumeFiles({ resumeId: row.id })
    const files = listRes.data.data || []
    const types = files.map(f => f.fileType)

    if (types.includes('image')) {
      const r = await getResumeFile({ resumeId: row.id, fileType: 'image' })
      viewImageUrl.value = 'data:image/png;base64,' + r.data.data.data
    }
    if (types.includes('pdf')) {
      const r = await getResumeFile({ resumeId: row.id, fileType: 'pdf' })
      viewPdfBase64.value = r.data.data.data
      // 用 data URL 让 iframe 直接渲染 PDF（浏览器内置 PDF 渲染器）
      viewPdfUrl.value = 'data:application/pdf;base64,' + r.data.data.data
    }
    if (!types.length) {
      ElMessage.info('该简历尚未生成图片/PDF，请先点击「存为图片」或「存为PDF」')
    }
  } catch (e) {
    console.error(e)
    ElMessage.error('查看失败')
  } finally {
    viewLoading.value = false
  }
}

// 把 base64 转成 Blob 触发下载 PDF
function downloadPdf() {
  if (!viewPdfBase64.value) return
  const byteChars = atob(viewPdfBase64.value)
  const bytes = new Uint8Array(byteChars.length)
  for (let i = 0; i < byteChars.length; i++) bytes[i] = byteChars.charCodeAt(i)
  const blob = new Blob([bytes], { type: 'application/pdf' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = '简历.pdf'
  a.click()
  URL.revokeObjectURL(url)
}

async function handleSave() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  saving.value = true
  try {
    const api = form.id ? updateResume : addResume
    const res = await api({ ...form })
    if (res.data.code === '200') {
      ElMessage.success(form.id ? '更新成功' : '保存成功')
      loadResume()
      if (!form.id) resetForm()
    } else {
      ElMessage.error(res.data.msg || '保存失败')
    }
  } finally {
    saving.value = false
  }
}

function handleEdit(row) {
  Object.assign(form, row)
}

async function handleDelete(row) {
  const res = await deleteResume(row.id)
  if (res.data.code === '200') {
    ElMessage.success('删除成功')
    if (form.id === row.id) resetForm()
    loadResume()
  } else {
    ElMessage.error(res.data.msg || '删除失败')
  }
}

function resetForm() {
  Object.assign(form, defaultForm())
  form.userId = userId.value
  formRef.value?.clearValidate()
}
</script>

<style scoped>
.resume-container {
  padding: 20px;
  min-height: calc(100vh - 60px);
  background-color: #f5f7fa;
}
.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

/* ========== 简历预览样式（参考常见简历模板，导出时就是这个样子）========== */
.rp-wrapper {
  background: #fff;
  color: #333;
  font-family: "Microsoft YaHei", "PingFang SC", sans-serif;
  line-height: 1.7;
  padding: 32px 36px;
  max-width: 800px;
  margin: 0 auto;
  border: 1px solid #eee;
  border-radius: 4px;
}

/* ---- 头部 ---- */
.rp-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  margin-bottom: 18px;
  padding-bottom: 14px;
  border-bottom: 3px solid #5b8fa8;
}
.rp-name {
  margin: 0;
  font-size: 28px;
  font-weight: bold;
  color: #2c5f72;
  letter-spacing: 2px;
}
.rp-tagline {
  margin: 4px 0 0;
  font-size: 13px;
  color: #888;
}
.rp-avatar {
  width: 80px;
  height: 80px;
  border-radius: 50%;
  background: linear-gradient(135deg, #5b8fa8, #8ab4c8);
  color: #fff;
  font-size: 32px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  margin-left: 16px;
}

/* ---- 信息网格 ---- */
.rp-info-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 6px 24px;
  font-size: 13.5px;
  margin-bottom: 22px;
  padding: 14px 18px;
  background: #f7fafb;
  border-radius: 4px;
}
.rp-label {
  color: #666;
  font-weight: 500;
}

/* ---- 分段标题栏（带图标）---- */
.rp-section { margin-bottom: 16px; }
.rp-section-bar {
  background: linear-gradient(135deg, #5b8fa8, #7aa8bc);
  color: #fff;
  padding: 6px 14px;
  font-size: 15px;
  font-weight: bold;
  border-radius: 3px 3px 0 0;
  position: relative;
}
.rp-section-bar::after {
  content: '';
  position: absolute;
  right: -10px; top: 0;
  border-width: 19px 0 19px 10px;
  border-style: solid;
  border-color: transparent transparent transparent #5b8fa8;
}
.rp-icon { margin-right: 6px; }

/* ---- 分段内容 ---- */
.rp-section-body {
  padding: 12px 16px;
  border-left: 2px solid #d0dde3;
  border-right: 1px solid #eee;
  border-bottom: 1px solid #eee;
  background: #fff;
  font-size: 13.5px;
}
.rp-text { margin: 0; white-space: pre-line; }
.rp-courses-label { color: #666; }

/* ---- 时间线头部 ---- */
.rp-timeline-head {
  display: flex;
  gap: 28px;
  font-weight: bold;
  color: #444;
  margin-bottom: 6px;
  font-size: 13.5px;
}

/* ---- 列表 ---- */
.rp-list {
  margin: 0;
  padding-left: 18px;
  list-style-type: none;
}
.rp-list li::before {
  content: '\276F';
  color: #5b8fa8;
  font-weight: bold;
  margin-right: 6px;
}

/* ---- 查看弹窗 ---- */
.view-img {
  width: 100%;
  border: 1px solid #eee;
  border-radius: 4px;
}
.view-pdf {
  width: 100%;
  height: 600px;
  border: 1px solid #ddd;
  border-radius: 4px;
}
</style>
