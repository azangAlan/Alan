<template>
  <div class="knowledge-container">
    <!-- 顶部导航胶囊（保证可跳回对话 / 主页） -->
    <nav class="knowledge-top-nav">
      <span class="header-pill" @click="goHome" title="返回主页">🏠 主页</span>
      <span class="header-pill" @click="goAgent" title="返回对话">💬 对话</span>
      <span
        v-if="isLocalhost"
        class="header-pill active"
        title="仅本机 (localhost / 127.0.0.1) 可访问 RAG 知识库实时库"
      >📚 知识库</span>
    </nav>

    <div class="knowledge-header">
      <h2>📚 知识库管理</h2>
      <button @click="refreshStats" class="btn-refresh">🔄 刷新</button>
    </div>

    <!-- 统计信息 -->
    <div class="stats-panel">
      <div class="stat-item">
        <span class="stat-label">📄 文档数</span>
        <span class="stat-value">{{ stats.documentCount }}</span>
      </div>
      <div class="stat-item">
        <span class="stat-label">📊 状态</span>
        <span class="stat-value" :class="stats.isEmpty ? 'empty' : 'ready'">
          {{ stats.isEmpty ? '暂无数据' : '就绪' }}
        </span>
      </div>
    </div>

    <!-- 上传文档 -->
    <div class="section">
      <h3>📤 上传文档</h3>
      
      <!-- 文件上传 -->
      <div class="file-upload-area">
        <label for="fileInput" class="file-label">
          <span class="file-icon">📁</span>
          <span>点击选择文件 或 拖拽到这里</span>
          <span class="file-hint">支持 .txt / .md / .json / .csv / .log 等文本文件</span>
        </label>
        <input 
          id="fileInput" 
          type="file" 
          accept=".txt,.md,.json,.csv,.log,.xml,.yml,.yaml,.html,.css,.js,.ts,.py,.java,.sql"
          @change="handleFileSelect"
          style="display: none"
        />
      </div>

      <div class="upload-form">
        <input 
          v-model="docName" 
          placeholder="文档名称（如：产品手册.txt）" 
          class="input-doc-name"
        />
        <textarea 
          v-model="docContent" 
          placeholder="在此粘贴文档内容，或从上方选择文件..."
          class="input-doc-content"
        ></textarea>
        <div class="upload-actions">
          <button @click="uploadDocument" :disabled="uploading" class="btn-upload">
            {{ uploading ? '上传中...' : '🚀 上传并向量化' }}
          </button>
          <span v-if="uploadedFile" class="file-info">
            📎 {{ uploadedFile.name }} ({{ uploadedFile.size }} bytes)
          </span>
        </div>
      </div>
    </div>

    <!-- 文档列表 -->
    <div class="section">
      <h3>📋 文档列表</h3>
      <div v-if="documents.length === 0" class="empty-state">
        💡 暂无文档。请先上传一些知识文档。
      </div>
      <div v-else class="doc-list">
        <div v-for="doc in documents" :key="doc" class="doc-item">
          <span class="doc-name">📄 {{ doc }}</span>
          <button @click="deleteDocument(doc)" class="btn-delete">🗑 删除</button>
        </div>
      </div>
    </div>

    <!-- 语义检索测试 -->
    <div class="section">
      <h3>🔍 语义检索测试</h3>
      <div class="search-form">
        <input 
          v-model="searchQuery" 
          placeholder="输入查询内容测试语义搜索..."
          @keydown.enter="testSearch"
          class="input-search"
        />
        <button @click="testSearch" :disabled="searching" class="btn-search">
          {{ searching ? '搜索中...' : '🔍 搜索' }}
        </button>
      </div>
      <div v-if="searchResults.length > 0" class="results-list">
        <div v-for="(result, idx) in searchResults" :key="idx" class="result-item">
          <div class="result-header">
            <span class="result-score">⭐ 相似度: {{ (result.score * 100).toFixed(1) }}%</span>
            <span class="result-doc">📄 {{ result.documentName }}</span>
          </div>
          <div class="result-content">{{ result.content }}</div>
        </div>
      </div>
      <div v-else-if="searching === false && searchQuery && searchResults.length === 0" class="empty-state">
        未找到相关内容
      </div>
    </div>

    <!-- 状态提示 -->
    <div v-if="statusMsg" class="status-msg" :class="statusType">
      {{ statusMsg }}
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'

const router = useRouter()

// ========== 本机检测（localhost / 127.0.0.1 才显示知识库按钮） ==========
const LOCAL_HOSTS = ['localhost', '127.0.0.1', '0.0.0.0']
const isLocalhost = computed(() => {
  try { return LOCAL_HOSTS.includes(window.location.hostname) }
  catch (e) { return false }
})

function goHome() { router.push('/home') }
function goAgent() { router.push('/agent') }

const stats = ref({ documentCount: 0, documents: [], isEmpty: true })
const documents = ref([])
const docName = ref('')
const docContent = ref('')
const uploading = ref(false)
const uploadedFile = ref(null)
const searchQuery = ref('')
const searching = ref(false)
const searchResults = ref([])
const statusMsg = ref('')
const statusType = ref('info')

onMounted(() => {
  // 双重保险：非本机直接跳回主页（路由守卫也拦了，这里兜底）
  if (!isLocalhost.value) {
    router.replace('/home')
    return
  }
  refreshStats()
})

async function refreshStats() {
  try {
    const res = await fetch('/api/rag/stats')
    const data = await res.json()
    stats.value = data
    documents.value = data.documents || []
  } catch (e) {
    showStatus('加载统计信息失败: ' + e.message, 'error')
  }
}

function handleFileSelect(event) {
  const file = event.target.files[0]
  if (!file) return

  // 检查文件大小（最大 10MB）
  if (file.size > 10 * 1024 * 1024) {
    showStatus('文件过大（>10MB），请选择更小的文件', 'error')
    return
  }

  const reader = new FileReader()
  reader.onload = (e) => {
    const content = e.target.result
    docContent.value = content
    if (!docName.value) {
      docName.value = file.name
    }
    uploadedFile.value = file
    showStatus(`文件加载成功: ${file.name} (${content.length} 字符)`, 'success')
  }
  reader.onerror = () => {
    showStatus('文件读取失败', 'error')
  }
  reader.readAsText(file, 'UTF-8')
}

async function uploadDocument() {
  if (!docName.value.trim() || !docContent.value.trim()) {
    showStatus('请输入文档名称和内容', 'error')
    return
  }
  
  uploading.value = true
  try {
    const res = await fetch('/api/rag/documents', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        documentName: docName.value,
        content: docContent.value
      })
    })
    const data = await res.json()
    
    if (res.ok) {
      showStatus(`上传成功: ${data.chunkCount} 个文本块已向量化`, 'success')
      docName.value = ''
      docContent.value = ''
      refreshStats()
    } else {
      showStatus('上传失败: ' + (data.error || '未知错误'), 'error')
    }
  } catch (e) {
    showStatus('上传出错: ' + e.message, 'error')
  } finally {
    uploading.value = false
  }
}

async function deleteDocument(name) {
  if (!confirm(`确定删除文档 "${name}" 吗？`)) return
  
  try {
    await fetch(`/api/rag/documents/${encodeURIComponent(name)}`, { method: 'DELETE' })
    showStatus(`已删除: ${name}`, 'success')
    refreshStats()
  } catch (e) {
    showStatus('删除失败: ' + e.message, 'error')
  }
}

async function testSearch() {
  if (!searchQuery.value.trim()) return
  
  searching.value = true
  searchResults.value = []
  try {
    const res = await fetch('/api/rag/search', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ query: searchQuery.value, topK: 3 })
    })
    const data = await res.json()
    searchResults.value = data.value || data
  } catch (e) {
    showStatus('搜索失败: ' + e.message, 'error')
  } finally {
    searching.value = false
  }
}

function showStatus(msg, type) {
  statusMsg.value = msg
  statusType.value = type
  setTimeout(() => { statusMsg.value = '' }, 5000)
}
</script>

<style scoped>
.knowledge-container {
  min-height: 100vh;
  overflow-y: auto;
  padding: 20px 20px 60px;
  background: #0a0a14;
  color: #e0e0e0;
  font-family: -apple-system, "Segoe UI", "PingFang SC", "Microsoft YaHei", Roboto, Helvetica, Arial, sans-serif;
}

/* ===== 顶部导航胶囊（和对话页保持同样风格） ===== */
.knowledge-top-nav {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 4px 18px;
}
.header-pill {
  display: inline-flex;
  align-items: center;
  padding: 6px 14px;
  font-size: 13px;
  color: #b8bfcc;
  background: rgba(255, 255, 255, 0.04);
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 999px;
  cursor: pointer;
  user-select: none;
  transition: all 0.2s ease;
}
.header-pill:hover {
  background: rgba(64, 158, 255, 0.12);
  color: #fff;
  border-color: rgba(64, 158, 255, 0.35);
}
.header-pill.active {
  background: linear-gradient(135deg, rgba(64, 158, 255, 0.18), rgba(139, 92, 246, 0.18));
  color: #fff;
  border-color: rgba(64, 158, 255, 0.55);
  cursor: default;
}

.knowledge-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 20px;
}

.knowledge-header h2 {
  margin: 0;
  font-size: 20px;
  color: #fff;
}

.btn-refresh {
  padding: 6px 16px;
  background: #2d2d44;
  border: 1px solid #333;
  color: #fff;
  border-radius: 6px;
  cursor: pointer;
  font-size: 13px;
}

.btn-refresh:hover { background: #3d3d54; }

.stats-panel {
  display: flex;
  gap: 20px;
  margin-bottom: 24px;
}

.stat-item {
  background: #16213e;
  padding: 12px 24px;
  border-radius: 8px;
  border: 1px solid #0f3460;
}

.stat-label {
  display: block;
  font-size: 12px;
  color: #888;
  margin-bottom: 4px;
}

.stat-value {
  font-size: 20px;
  font-weight: bold;
  color: #fff;
}

.stat-value.empty { color: #f56c6c; }
.stat-value.ready { color: #67c23a; }

.section {
  background: rgba(255, 255, 255, 0.02);
  border: 1px solid rgba(255, 255, 255, 0.06);
  border-radius: 10px;
  padding: 20px;
  margin-bottom: 24px;
}
.section h3 {
  margin: 0 0 16px;
  font-size: 16px;
  color: #fff;
}

.file-upload-area { margin-bottom: 16px; }
.file-label {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  padding: 28px;
  border: 2px dashed rgba(64, 158, 255, 0.3);
  border-radius: 10px;
  cursor: pointer;
  transition: all 0.2s;
}
.file-label:hover {
  border-color: rgba(64, 158, 255, 0.6);
  background: rgba(64, 158, 255, 0.06);
}
.file-icon { font-size: 28px; }
.file-hint { font-size: 12px; color: #888; }

.upload-form {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.input-doc-name,
.input-doc-content,
.input-search {
  background: #0e1525;
  border: 1px solid rgba(255, 255, 255, 0.08);
  color: #e0e0e0;
  border-radius: 6px;
  padding: 10px 12px;
  font-size: 13px;
  font-family: inherit;
  outline: none;
  transition: border-color 0.2s;
}
.input-doc-name:focus,
.input-doc-content:focus,
.input-search:focus {
  border-color: rgba(64, 158, 255, 0.6);
}
.input-doc-content {
  min-height: 120px;
  resize: vertical;
}
.upload-actions {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-top: 4px;
}
.btn-upload,
.btn-search {
  background: linear-gradient(135deg, #409EFF, #8b5cf6);
  color: #fff;
  border: none;
  padding: 9px 18px;
  border-radius: 6px;
  font-size: 13px;
  cursor: pointer;
  transition: opacity 0.2s;
}
.btn-upload:disabled,
.btn-search:disabled { opacity: 0.55; cursor: not-allowed; }
.file-info { font-size: 12px; color: #a0a6b3; }

.empty-state {
  padding: 20px;
  text-align: center;
  color: #888;
  background: rgba(255, 255, 255, 0.02);
  border-radius: 6px;
}

.doc-list { display: flex; flex-direction: column; gap: 8px; }
.doc-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 14px;
  background: #16213e;
  border-radius: 6px;
  border: 1px solid rgba(255, 255, 255, 0.04);
}
.doc-name { font-size: 13px; color: #e0e0e0; }
.btn-delete {
  background: rgba(245, 108, 108, 0.15);
  color: #f56c6c;
  border: 1px solid rgba(245, 108, 108, 0.3);
  padding: 4px 10px;
  border-radius: 4px;
  cursor: pointer;
  font-size: 12px;
}
.btn-delete:hover { background: rgba(245, 108, 108, 0.25); }

.search-form {
  display: flex;
  gap: 8px;
  margin-bottom: 16px;
}
.input-search { flex: 1; }

.results-list { display: flex; flex-direction: column; gap: 10px; }
.result-item {
  background: #16213e;
  border: 1px solid rgba(64, 158, 255, 0.2);
  border-radius: 8px;
  padding: 12px 14px;
}
.result-header {
  display: flex;
  justify-content: space-between;
  font-size: 12px;
  color: #888;
  margin-bottom: 6px;
}
.result-score { color: #e6a23c; font-weight: 600; }
.result-doc { color: #409EFF; }
.result-content {
  font-size: 13px;
  line-height: 1.7;
  color: #d0d4dc;
  white-space: pre-wrap;
  word-break: break-word;
}

.status-msg {
  position: fixed;
  top: 20px;
  left: 50%;
  transform: translateX(-50%);
  padding: 10px 18px;
  border-radius: 6px;
  font-size: 13px;
  z-index: 999;
}
.status-msg.info { background: rgba(64, 158, 255, 0.2); color: #409EFF; border: 1px solid rgba(64, 158, 255, 0.4); }
.status-msg.success { background: rgba(103, 194, 58, 0.2); color: #67c23a; border: 1px solid rgba(103, 194, 58, 0.4); }
.status-msg.error { background: rgba(245, 108, 108, 0.2); color: #f56c6c; border: 1px solid rgba(245, 108, 108, 0.4); }
</style>
