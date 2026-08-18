<template>
  <div class="chat-root">
    <div class="app-bg"></div>

    <aside :class="['sidebar', { collapsed: sidebarCollapsed }]">
      <header class="sidebar-header" v-show="!sidebarCollapsed">
        <div class="logo">
          <span class="logo-icon">🤖</span>
          <span class="logo-text">灵伴 AI</span>
        </div>
        <button class="btn-new-chat" @click="createNewChat">
          <span class="btn-new-icon">＋</span>
          <span>新对话</span>
        </button>
      </header>
      <div class="sidebar-header mini-header" v-show="sidebarCollapsed">
        <button class="btn-new-chat mini-only" @click="createNewChat" title="新对话">＋</button>
      </div>

      <div class="conv-list" ref="convListEl">
        <div
          v-for="c in sortedConversations"
          :key="c.id"
          :class="['conv-item', { active: activeConversationId === c.id }]"
          @click="switchConversation(c.id)"
        >
          <div class="conv-main">
            <template v-if="editingConvId === c.id && !sidebarCollapsed">
              <input
                ref="renameInputRef"
                v-model="editingTitle"
                class="conv-title-input"
                @keydown.enter="confirmRename"
                @keydown.esc="cancelRename"
                @blur="confirmRename"
              />
            </template>
            <template v-else>
              <div class="conv-title" v-show="!sidebarCollapsed" @dblclick="startRename(c)">{{ c.title || '新对话' }}</div>
            </template>
            <div class="conv-title mini-title" v-show="sidebarCollapsed" :title="c.title || '新对话'">💬</div>
            <div class="conv-preview" v-show="!sidebarCollapsed">{{ c.preview || '开始新的对话吧' }}</div>
            <div class="conv-time" v-show="!sidebarCollapsed">{{ formatTime(c.updatedAt) }}</div>
          </div>
          <button
            class="conv-rename"
            title="重命名会话"
            @click.stop="startRename(c)"
            v-show="!sidebarCollapsed && editingConvId !== c.id"
          >✏️</button>
          <button
            class="conv-del"
            title="删除会话"
            @click.stop="deleteConversation(c.id)"
            v-show="!sidebarCollapsed && editingConvId !== c.id"
          >🗑</button>
        </div>
      </div>

      <footer class="sidebar-footer">
        <button class="sidebar-collapse" @click="sidebarCollapsed = !sidebarCollapsed" :title="sidebarCollapsed ? '展开' : '收起'">
          <span v-show="!sidebarCollapsed">« 收起</span>
          <span v-show="sidebarCollapsed">»</span>
        </button>

        <div class="user-block" v-if="userInfo" v-show="!sidebarCollapsed">
          <div class="user-row">
            <div :class="['user-avatar-sm', { 'is-guest': userInfo.role === 'guest' }]">
              {{ userInfo.role === 'guest' ? 'HR' : (userInfo.username?.[0] || 'U').toUpperCase() }}
            </div>
            <div class="user-meta">
              <div class="user-name">{{ userInfo.username }}</div>
              <div class="user-role">{{ userInfo.role === 'guest' ? 'HR 访客' : (userInfo.role === 'admin' ? '管理员' : '普通用户') }}</div>
            </div>
          </div>
          <div class="user-actions">
            <button v-if="userInfo.role === 'guest'" class="user-btn danger" @click="endGuestMode" title="结束访客会话并清理所有数据">
              🧹 结束访客
            </button>
            <button v-else class="user-btn" @click="doLogout" title="退出登录">🚪 退出</button>
          </div>
        </div>
      </footer>
    </aside>

    <main :class="['chat-main', { sidebarCollapsed: sidebarCollapsed }]">
      <header class="chat-header">
        <div class="header-left">
          <span class="header-pill active">💬 对话</span>
          <span
            v-if="isLocalhost"
            class="header-pill"
            @click="goKnowledge"
            title="仅本机可访问 RAG 知识库实时库"
          >📚 知识库</span>
        </div>
        <div class="header-right">
          <div class="model-selector" title="切换模型">
            <span class="model-label">模型</span>
            <select v-model="selectedModel" class="model-select" @change="onModelChanged">
              <option value="deepseek-chat">DeepSeek Chat (V3)</option>
              <option value="deepseek-reasoner">DeepSeek Reasoner (R1)</option>
              <option value="qwen-max">Qwen Max (通义千问)</option>
              <option value="qwen-turbo">Qwen Turbo (通义千问)</option>
            </select>
          </div>
        </div>
      </header>

      <section class="chat-content" ref="messagesContainer">
        <div v-if="isWelcomeState" class="welcome-card">
          <div class="welcome-hero">
            <div class="hero-icon">✨</div>
            <h1>你好，我是 <span class="brand">灵伴 AI</span></h1>
            <p class="hero-desc">
              基于 <strong>Java / Spring Boot</strong> 打造的通用智能体对话平台。<br>
              支持 <strong>RAG 知识库 · Function Calling 工具调度 · 长短期记忆 · SSE 流式输出</strong>。
            </p>
          </div>
          <div class="feature-grid">
            <div class="feature-item">
              <div class="f-icon">🌤</div>
              <div class="f-title">实时天气查询</div>
              <div class="f-desc">调用 wttr.in 免 Key 获取任意城市天气预报</div>
            </div>
            <div class="feature-item">
              <div class="f-icon">🔍</div>
              <div class="f-title">网络搜索</div>
              <div class="f-desc">Tavily 优先 → Bing 降级，双引擎覆盖最新资讯</div>
            </div>
            <div class="feature-item">
              <div class="f-icon">🧮</div>
              <div class="f-title">计算 / 代码执行</div>
              <div class="f-desc">精确算术运算，Java Nashorn 执行 JS 代码片段</div>
            </div>
            <div class="feature-item">
              <div class="f-icon">🕐</div>
              <div class="f-title">时间 / URL</div>
              <div class="f-desc">获取当前时间、检测网站存活、抓取网页正文</div>
            </div>
          </div>
          <div class="chips-block">
            <div class="chips-title">🚀 一键体验（点击发送）</div>
            <div class="chips-row">
              <button class="chip" v-for="(q, i) in quickQuestions" :key="i" @click="sendQuick(q)">
                <span class="chip-icon">{{ q.icon }}</span>
                <span class="chip-text">{{ q.text }}</span>
              </button>
            </div>
          </div>
        </div>

        <template v-else>
          <div v-for="msg in messages" :key="msg.id" :class="['message', msg.role]">
            <div v-if="msg.role === 'user'" class="user-side">
              <div class="user-avatar">{{ userInfo?.username?.[0]?.toUpperCase() || '我' }}</div>
              <div class="bubble user-bubble">
                <div v-if="msg.attachments && msg.attachments.length" class="user-atts">
                  <template v-for="(att, i) in msg.attachments" :key="i">
                    <img v-if="att.type==='image'" :src="att.content" class="user-att-img" />
                    <span v-else class="user-att-doc">📄 {{ att.filename }}</span>
                  </template>
                </div>
                <div class="text user-text">{{ msg.content }}</div>
              </div>
            </div>
            <div v-else class="assistant-side">
              <div class="assistant-avatar">🤖</div>
              <div class="assistant-wrapper">
                <div v-if="msg.toolCalls && msg.toolCalls.some(tc => tc.type !== 'thought')" class="tool-timeline">
                  <div class="tt-header tt-collapsible" @click="msg._expanded = !msg._expanded">
                    <span class="tt-dot"></span>
                    <span class="tt-summary">
                      <span v-if="!msg._expanded && countToolCalls(msg) > 0" class="tt-summary-main">
                        🧠 使用了 <strong>{{ countToolCalls(msg) }}</strong> 个工具
                        <template v-for="(tc, i) in toolCallNames(msg)" :key="i">
                          <span class="tt-tool-chip">{{ tc }}</span>
                        </template>
                      </span>
                      <span v-else>Agent 思考与行动链路</span>
                    </span>
                    <span class="tt-count">
                      <span v-if="msg.durationMs" class="tt-duration">{{ formatDuration(msg.durationMs) }}</span>
                      <span class="tt-toggle">{{ msg._expanded ? '▼ 收起' : '▶ 展开详情' }}</span>
                    </span>
                  </div>
                  <div v-show="msg._expanded" class="tt-body">
                    <template v-for="(tc, idx) in msg.toolCalls" :key="idx">
                      <div v-if="tc.type !== 'thought'" class="tt-step" :class="'step-type-' + tc.type">
                        <div class="tt-step-rail">
                          <div class="tt-step-dot" :class="'dot-' + tc.type"></div>
                          <div v-if="idx < msg.toolCalls.length - 1" class="tt-step-line"></div>
                        </div>
                        <div class="tt-step-content" :class="'content-' + tc.type">
                          <template v-if="tc.type === 'tool_call'">
                            <div class="tt-label call-label">🔧 调用工具</div>
                            <div class="tt-tool-name">{{ tc.tool }}</div>
                            <pre v-if="tc.args" class="tt-args">{{ beautifyArgs(tc.args) }}</pre>
                          </template>
                          <template v-else-if="tc.type === 'tool_result'">
                            <div class="tt-label result-label">✅ 工具返回 · {{ tc.tool }}</div>
                            <pre class="tt-result">{{ truncate(tc.content, 600) }}</pre>
                          </template>
                          <template v-else-if="tc.type === 'tool_error'">
                            <div class="tt-label error-label">❌ 工具错误</div>
                            <div class="tt-text error-text">{{ tc.content }}</div>
                          </template>
                          <template v-else-if="tc.type === 'reflection'">
                            <div class="tt-label reflection-label">🪞 反思</div>
                            <pre class="tt-result">{{ truncate(tc.content, 300) }}</pre>
                          </template>
                        </div>
                      </div>
                    </template>
                  </div>
                </div>
                <div v-if="msg.content" class="bubble assistant-bubble">
                  <div v-if="msg.modelTag" class="assistant-model-tag" :class="'tag-' + (msg.modelTag.startsWith('qwen') ? 'qwen' : 'deepseek')">
                    {{ msg.modelTag.startsWith('qwen') ? '🧠 ' : '🤖 ' }}{{ msg.modelTag }}
                  </div>
                  <div class="text" v-html="msg.html"></div>
                </div>
                <div v-if="msg.loading && !msg.content" class="loading-indicator">
                  <span class="dot"></span><span class="dot"></span><span class="dot"></span>
                  <span class="loading-text">AI 思考中...</span>
                </div>
                <div v-if="msg.durationMs || msg.timestamp" class="msg-meta">
                  <span v-if="msg.durationMs" class="meta-duration">⏱ {{ formatDuration(msg.durationMs) }}</span>
                  <span v-if="msg.timestamp" class="meta-time">{{ formatTime(msg.timestamp) }}</span>
                </div>
              </div>
            </div>
          </div>
        </template>
      </section>

      <footer class="input-area">
        <div v-if="attachments.length > 0" class="attachment-preview">
          <div v-for="(att, idx) in attachments" :key="idx" class="attachment-chip">
            <img v-if="att.type === 'image'" :src="att.content" class="att-thumb" />
            <span v-else class="att-icon">📄</span>
            <span class="att-name">{{ att.filename }}</span>
            <button class="att-remove" @click="removeAttachment(idx)">×</button>
          </div>
        </div>
        <div class="input-row">
          <button class="btn-upload" @click="triggerFileInput" :disabled="loading" title="上传文件">📎</button>
          <input ref="fileInput" type="file" accept="image/*,.pdf,.doc,.docx,.txt,.md,.json,.csv,.log,.xml,.yaml,.yml" @change="handleFileSelect" style="display:none" multiple />
          <textarea
            v-model="inputText"
            placeholder="输入你的问题... (Enter 发送，Shift+Enter 换行)"
            @keydown.enter.prevent.exact="sendMessage"
            @keydown.shift.enter="allowNewline"
            :disabled="loading"
            rows="1"
          ></textarea>
          <button @click="sendMessage" :disabled="loading || (!inputText.trim() && attachments.length === 0)" class="btn-send" title="发送 (Enter)">
            🚀
          </button>
        </div>
        <div class="input-tips">🌐 支持图片 / PDF / Word 上传 · 📚 结合 RAG 知识库 · 🔧 自动调用合适工具</div>
      </footer>
    </main>

    <transition name="fade">
      <div v-if="showError" class="toast error-toast">
        <span class="toast-icon">❌</span>
        <span>{{ errorMsg }}</span>
      </div>
    </transition>
    <transition name="fade">
      <div v-if="showInfo" class="toast info-toast">
        <span class="toast-icon">ℹ️</span>
        <span>{{ infoMsg }}</span>
      </div>
    </transition>
  </div>
</template>

<script setup>
import { ref, computed, watch, nextTick, onMounted, onBeforeUnmount } from 'vue'
import { useRouter } from 'vue-router'
import { marked } from 'marked'
import DOMPurify from 'dompurify'
import axios from 'axios'

marked.setOptions({ breaks: true, gfm: true })
function renderMarkdown(text) {
  try { return DOMPurify.sanitize(marked.parse(text || '')) }
  catch (e) { return DOMPurify.sanitize(text || '') }
}

const router = useRouter()

// ========== 用户 & 路由导航 ==========
function parseUserFromStorage() {
  try {
    const raw = localStorage.getItem('user')
    if (raw) {
      const parsed = JSON.parse(raw)
      if (parsed && parsed.token) return parsed
    }
  } catch (e) {}
  return null
}

const userInfo = ref(parseUserFromStorage())
const isLocalhost = ref(false)

// 统一取合法 userId：仅接受整数；历史脏数据（如字符串 'guest'）一律视为 null，
// 后端会自动从 JWT 解析用户身份，避免 Integer 反序列化失败导致对话卡死。
function safeUid() {
  const uid = userInfo.value?.userId
  return Number.isInteger(uid) ? uid : null
}

function goHome() { router.push('/') }
function goKnowledge() {
  if (!isLocalhost.value) {
    showErrorMsg('⚠️ 知识库功能仅在本机 localhost 环境下可用')
    return
  }
  router.push('/knowledge')
}

// ========== axios ==========
const http = axios.create({ baseURL: '/' })
http.interceptors.request.use(
  (config) => {
    if (userInfo.value?.token) config.headers.Authorization = 'Bearer ' + userInfo.value.token
    return config
  },
  (err) => Promise.reject(err)
)
http.interceptors.response.use(
  (res) => res,
  (err) => {
    if (err?.response?.status === 401) {
      localStorage.removeItem('user')
      userInfo.value = null
      router.replace('/')
    }
    return Promise.reject(err)
  }
)

// ========== 多会话 - 按用户ID 完全隔离存储 ==========
const ALL_CONV_KEY = computed(() => {
  const uid = safeUid() ?? 'anon'
  return `agent_conv_u${uid}_v3`
})
const ACTIVE_ID_KEY = computed(() => {
  const uid = safeUid() ?? 'anon'
  return `agent_active_u${uid}`
})

const conversations = ref([])
const activeConversationId = ref(null)
const sidebarCollapsed = ref(false)
const convListEl = ref(null)
const editingConvId = ref(null)
const editingTitle = ref('')
const renameInputRef = ref(null)

const sortedConversations = computed(() =>
  [...conversations.value].sort((a, b) => (b.updatedAt || 0) - (a.updatedAt || 0))
)
const activeConv = computed(() => conversations.value.find(c => c.id === activeConversationId.value))
const messages = computed({
  get: () => activeConv.value ? activeConv.value.messages : [],
  set: (v) => {
    if (!activeConv.value) return
    activeConv.value.messages = v
    updateConvMeta(activeConv.value)
  }
})
const isWelcomeState = computed(() => {
  if (!activeConv.value) return true
  const msgs = activeConv.value.messages
  if (msgs.length === 0) return true
  if (msgs.length === 1 && msgs[0].role === 'assistant' && msgs[0]._welcome) return true
  return false
})

function uid() { return 's_' + Date.now().toString(36) + Math.random().toString(36).slice(2, 7) }
function welcomeMsg() {
  return {
    id: Date.now(),
    role: 'assistant',
    _welcome: true,
    content: '你好！有什么我可以帮你的？可以点击下方的快捷问题一键体验哦 👇',
    html: renderMarkdown('你好！有什么我可以帮你的？可以点击下方的**快捷问题**一键体验哦 👇'),
    toolCalls: [],
    loading: false
  }
}
function createNewChat() {
  const id = uid()
  const conv = { id, title: '新对话', updatedAt: Date.now(), preview: '', messages: [welcomeMsg()] }
  conversations.value.unshift(conv)
  activeConversationId.value = id
  saveAllConversations()
  nextTick(scrollToBottom)
  return conv
}
function updateConvMeta(conv) {
  if (!conv) return
  conv.updatedAt = Date.now()
  const lastUser = [...conv.messages].reverse().find(m => m.role === 'user')
  if (lastUser) {
    const text = lastUser.content.replace(/\n/g, ' ').trim()
    conv.preview = text.slice(0, 26) + (text.length > 26 ? '…' : '')
    if (conv.title === '新对话' || !conv.title) conv.title = text.slice(0, 12) + (text.length > 12 ? '…' : '')
  } else {
    conv.preview = ''
  }
}
function switchConversation(id) {
  activeConversationId.value = id
  saveAllConversations()
  nextTick(scrollToBottom)
}
async function deleteConversation(id) {
  const idx = conversations.value.findIndex(c => c.id === id)
  if (idx < 0) return
  if (!confirm(`确定删除会话「${conversations.value[idx].title}」吗？`)) return
  try {
    const uidVal = safeUid()
    const qs = uidVal != null ? `userId=${uidVal}&` : ''
    await http.delete(`/api/agent/conversation?${qs}conversationId=${encodeURIComponent(id)}`)
  } catch (e) { console.warn('Failed to clear backend memory:', e) }
  conversations.value.splice(idx, 1)
  if (conversations.value.length === 0) createNewChat()
  else if (activeConversationId.value === id) activeConversationId.value = conversations.value[0].id
  saveAllConversations()
}
function startRename(c) {
  editingConvId.value = c.id
  editingTitle.value = c.title || '新对话'
  nextTick(() => {
    const el = renameInputRef.value
    if (el) { el.focus(); el.select() }
  })
}
function confirmRename() {
  const id = editingConvId.value
  if (!id) return
  const conv = conversations.value.find(c => c.id === id)
  if (conv) {
    const t = editingTitle.value.trim()
    if (t) conv.title = t
  }
  editingConvId.value = null
  editingTitle.value = ''
  saveAllConversations()
}
function cancelRename() {
  editingConvId.value = null
  editingTitle.value = ''
}
function formatTime(ts) {
  if (!ts) return ''
  const d = new Date(ts); const now = new Date()
  const sameDay = d.toDateString() === now.toDateString()
  const pad = (n) => String(n).padStart(2, '0')
  if (sameDay) return `${pad(d.getHours())}:${pad(d.getMinutes())}`
  return `${d.getMonth()+1}/${d.getDate()}`
}
function saveAllConversations() {
  try {
    const cleaned = conversations.value.map(c => ({
      id: c.id, title: c.title, updatedAt: c.updatedAt, preview: c.preview,
      messages: c.messages
        .filter(m => m.content || (m.toolCalls && m.toolCalls.length > 0))
        .map(m => ({ ...m, loading: false }))
    }))
    localStorage.setItem(ALL_CONV_KEY.value, JSON.stringify(cleaned))
    localStorage.setItem(ACTIVE_ID_KEY.value, activeConversationId.value || '')
  } catch (e) { console.warn('Save conv failed:', e) }
}
function loadAllConversations() {
  try {
    const raw = localStorage.getItem(ALL_CONV_KEY.value)
    if (raw) {
      const parsed = JSON.parse(raw)
      conversations.value = parsed.map(c => ({
        ...c,
        messages: (c.messages || []).map(m => ({ ...m, loading: false }))
      }))
      const active = localStorage.getItem(ACTIVE_ID_KEY.value)
      if (active && conversations.value.find(c => c.id === active)) {
        activeConversationId.value = active
      } else {
        activeConversationId.value = conversations.value[0]?.id || null
      }
    }
    if (conversations.value.length === 0) createNewChat()
  } catch (e) {
    console.warn('Load conv failed:', e)
    conversations.value = []
    createNewChat()
  }
}

let saveTimer = null
watch(conversations, () => {
  clearTimeout(saveTimer)
  saveTimer = setTimeout(saveAllConversations, 600)
}, { deep: true })

// ========== 快捷问题 ==========
const quickQuestions = [
  { icon: '🕒', text: '现在的准确时间是几点几分？' },
  { icon: '🧮', text: '帮我计算 1234 × 5678，写出算式和结果' },
  { icon: '🌤', text: '北京今天天气怎么样？温度、天气状况' },
  { icon: '🔍', text: '搜索一下 Spring Boot 3.5 的主要新特性' }
]

// ========== 基础状态 ==========
const inputText = ref('')
const loading = ref(false)
const selectedModel = ref('qwen-turbo')
const messagesContainer = ref(null)
const errorMsg = ref(''); const showError = ref(false)
const infoMsg = ref(''); const showInfo = ref(false)
const attachments = ref([])
const fileInput = ref(null)
const uploading = ref(false)

function beautifyArgs(args) {
  if (!args) return ''
  if (typeof args === 'string') { try { return JSON.stringify(JSON.parse(args), null, 2) } catch { return args } }
  try { return JSON.stringify(args, null, 2) } catch { return String(args) }
}
function truncate(str, n) {
  if (!str) return ''
  if (str.length <= n) return str
  return str.slice(0, n) + `\n... (已截断 ${str.length - n} 字符，用于展示)`
}

// ========== 附件 ==========
function triggerFileInput() { if (uploading.value || loading.value) return; fileInput.value?.click() }
function removeAttachment(idx) { attachments.value.splice(idx, 1) }
async function handleFileSelect(e) {
  const files = Array.from(e.target.files || [])
  if (files.length === 0) return
  uploading.value = true
  for (const file of files) {
    const filename = file.name
    const lower = filename.toLowerCase()
    if (lower.match(/\.(jpg|jpeg|png|gif|webp|bmp)$/)) {
      const dataUrl = await readFileAsBase64(file)
      attachments.value.push({ type: 'image', content: dataUrl, filename })
      if (!selectedModel.value.startsWith('qwen')) {
        showInfoMsg(`提示：当前模型 ${selectedModel.value} 不支持图片识别，建议切换为 Qwen Plus/Max ✅`)
      }
      continue
    }
    if (lower.match(/\.(txt|md|json|csv|log|xml|yaml|yml)$/)) {
      const text = await file.text()
      attachments.value.push({ type: 'document', content: text, filename })
      continue
    }
    try {
      const formData = new FormData()
      formData.append('file', file)
      const res = await fetch('/api/agent/upload', {
        method: 'POST',
        headers: userInfo.value?.token ? { Authorization: 'Bearer ' + userInfo.value.token } : {},
        body: formData
      })
      const data = await res.json()
      if (data.error) showErrorMsg(`${filename}: ${data.error}`)
      else attachments.value.push({ type: data.type || 'document', content: data.content, filename })
    } catch (err) { showErrorMsg(`${filename} 上传失败: ${err.message}`) }
  }
  uploading.value = false
  e.target.value = ''
}
function readFileAsBase64(file) {
  return new Promise((resolve) => {
    const reader = new FileReader()
    reader.onload = () => resolve(reader.result)
    reader.readAsDataURL(file)
  })
}
function allowNewline() { /* allow default newline on shift+enter */ }

// ========== 发送 ==========
function sendQuick(q) { inputText.value = q.text; sendMessage() }
let _toastT = null
function showErrorMsg(msg) {
  errorMsg.value = msg; showError.value = true
  clearTimeout(_toastT); _toastT = setTimeout(() => (showError.value = false), 5000)
}
function showInfoMsg(msg) {
  infoMsg.value = msg; showInfo.value = true
  clearTimeout(_toastT); _toastT = setTimeout(() => (showInfo.value = false), 4000)
}
function onModelChanged() {
  const m = selectedModel.value
  const tip = m.startsWith('qwen') ? '（阿里云百炼）支持图片识别 ✅' : '（DeepSeek）纯文本模型，无法识别图片 ⚠️'
  const labelMap = {
    'deepseek-chat': 'DeepSeek Chat (V3)',
    'deepseek-reasoner': 'DeepSeek Reasoner',
    'qwen-max': 'Qwen Max',
    'qwen-turbo': 'Qwen Turbo'
  }
  showInfoMsg(`已切换模型：${labelMap[m] || m} ${tip}`)
}
async function sendMessage() {
  const text = inputText.value.trim()
  if (loading.value || !activeConv.value) return
  if (!text && attachments.value.length === 0) { showErrorMsg('请输入消息内容或上传文件后再发送'); return }

  const conv = activeConv.value
  let displayText = text
  if (attachments.value.length > 0) {
    const attSummary = attachments.value.map(a =>
      a.type === 'image' ? `🖼️ ${a.filename}` : `📄 ${a.filename}`
    ).join('，')
    displayText = text ? `${text}\n\n📎 附件: ${attSummary}` : `📎 附件: ${attSummary}`
  }
  if (conv.messages.length === 1 && conv.messages[0]._welcome) conv.messages.splice(0, 1)

  const sentAttachments = [...attachments.value]
  const userMsg = {
    id: Date.now(),
    role: 'user',
    content: displayText,
    html: renderMarkdown(displayText),
    attachments: sentAttachments.map(a => ({ ...a }))
  }
  conv.messages.push(userMsg)
  inputText.value = ''
  attachments.value = []
  updateConvMeta(conv)
  scrollToBottom()

  const assistantMsg = {
    id: Date.now() + 1,
    role: 'assistant',
    content: '',
    html: '',
    toolCalls: [],
    loading: true,
    _expanded: false
  }
  conv.messages.push(assistantMsg)
  const msg = conv.messages[conv.messages.length - 1]
  loading.value = true
  scrollToBottom()

  let success = false
  try {
    await sendWithStream(text || '请分析我上传的文件', msg, sentAttachments, conv.id)
    success = true
  } catch (streamError) {
    console.warn('Stream failed, trying sync:', streamError)
    msg.loading = false
    try {
      await sendWithSync(text || '请分析我上传的文件', msg, sentAttachments, conv.id)
      success = true
    } catch (syncError) {
      showErrorMsg('请求失败：' + (syncError.message || '网络异常'))
    }
  } finally {
    loading.value = false
    msg.loading = false
    if (!success && !msg.content && msg.toolCalls.length === 0) {
      msg.content = '⚠️ 请求失败，请检查网络或稍后重试。'
      msg.html = renderMarkdown(msg.content)
    }
    updateConvMeta(conv)
    scrollToBottom()
  }
}

async function sendWithStream(text, msg, atts = [], convId) {
  const headers = { 'Content-Type': 'application/json' }
  if (userInfo.value?.token) headers.Authorization = 'Bearer ' + userInfo.value.token
  const uidVal = safeUid()
  const response = await fetch('/api/agent/stream', {
    method: 'POST',
    headers,
    body: JSON.stringify({
      userId: uidVal,
      sessionId: convId,
      conversationId: convId,
      guestSessionId: userInfo.value?.guestSessionId || undefined,
      model: selectedModel.value,
      message: text,
      attachments: atts.length > 0 ? atts : undefined
    })
  })
  if (response.status === 401) {
    localStorage.removeItem('user')
    userInfo.value = null
    router.replace('/')
    throw new Error('登录已过期，请重新登录')
  }
  if (!response.ok) {
    const body = await response.text()
    throw new Error(`HTTP ${response.status}: ${body || '请求失败'}`)
  }
  const reader = response.body.getReader()
  const decoder = new TextDecoder()
  let buffer = ''
  while (true) {
    const { done, value } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true })
    const lines = buffer.split('\n')
    buffer = lines.pop() || ''
    for (const line of lines) {
      if (!line.startsWith('data:')) continue
      const rawData = line.substring(5).trim()
      if (!rawData) continue
      try {
        const event = JSON.parse(rawData)
        handleSseEvent(event, msg)
      } catch (e) { console.warn('Parse SSE error:', e, rawData) }
    }
  }
}
function handleSseEvent(event, msg) {
  switch (event.type) {
    case 'thought': msg.toolCalls.push({ type: 'thought', content: event.content }); break
    case 'tool_call': msg.toolCalls.push({ type: 'tool_call', tool: event.tool || event.toolName, args: event.args || event.toolArgs }); break
    case 'tool_result': msg.toolCalls.push({ type: 'tool_result', tool: event.tool || event.toolName, content: event.content }); break
    case 'tool_error': msg.toolCalls.push({ type: 'tool_error', content: event.content }); break
    case 'reflection': msg.toolCalls.push({ type: 'reflection', content: event.content }); break
    case 'token':
      msg.content += event.content
      if (!msg.timestamp) msg.timestamp = Date.now()
      try { msg.html = renderMarkdown(msg.content) } catch (e) { msg.html = DOMPurify.sanitize(msg.content) }
      break
    case 'model_tag': msg.modelTag = event.content; break
    case 'done':
      msg.loading = false
      if (event.durationMs != null) msg.durationMs = event.durationMs
      break
    case 'error':
      msg.content += '\n\n**错误:** ' + event.content
      msg.html = renderMarkdown(msg.content)
      msg.loading = false
      break
  }
  scrollToBottom()
}
function countToolCalls(msg) { return (msg.toolCalls || []).filter(tc => tc.type === 'tool_call').length }
function toolCallNames(msg) { return (msg.toolCalls || []).filter(tc => tc.type === 'tool_call').map(tc => tc.tool) }
function formatDuration(ms) {
  if (ms == null) return ''
  if (ms < 1000) return ms + 'ms'
  if (ms < 60000) return (ms / 1000).toFixed(1) + 's'
  const m = Math.floor(ms / 60000); const s = ((ms % 60000) / 1000).toFixed(0)
  return m + 'm' + s + 's'
}
async function sendWithSync(text, msg, atts = [], convId) {
  const headers = { 'Content-Type': 'application/json' }
  if (userInfo.value?.token) headers.Authorization = 'Bearer ' + userInfo.value.token
  const uidVal = safeUid()
  const response = await fetch('/api/agent/send', {
    method: 'POST',
    headers,
    body: JSON.stringify({
      userId: uidVal, sessionId: convId, conversationId: convId,
      guestSessionId: userInfo.value?.guestSessionId || undefined,
      model: selectedModel.value, message: text,
      attachments: atts.length > 0 ? atts : undefined
    })
  })
  if (response.status === 401) {
    localStorage.removeItem('user'); userInfo.value = null; router.replace('/')
    throw new Error('登录已过期，请重新登录')
  }
  const data = await response.json()
  msg.content = data.content
  msg.html = renderMarkdown(data.content)
  if (data.modelTag) msg.modelTag = data.modelTag
}
function scrollToBottom() {
  nextTick(() => {
    if (messagesContainer.value) messagesContainer.value.scrollTop = messagesContainer.value.scrollHeight
  })
}

// ========== 登出 / 结束访客 ==========
function doLogout() {
  localStorage.removeItem('user')
  localStorage.removeItem(ALL_CONV_KEY.value)
  localStorage.removeItem(ACTIVE_ID_KEY.value)
  userInfo.value = null
  showInfoMsg('已退出登录')
  setTimeout(() => router.push('/'), 400)
}
async function endGuestMode() {
  const sid = userInfo.value?.guestSessionId
  try { if (sid) await http.post('/api/auth/guest/cleanup', { guestSessionId: sid }) }
  catch (e) { console.warn('Cleanup guest failed:', e) }
  localStorage.removeItem('user')
  localStorage.removeItem(ALL_CONV_KEY.value)
  localStorage.removeItem(ACTIVE_ID_KEY.value)
  userInfo.value = null
  conversations.value = []
  activeConversationId.value = null
  showInfoMsg('访客模式已结束，所有数据（本地+后端）已清理')
  setTimeout(() => router.push('/'), 600)
}

// ========== 启动 ==========
onMounted(async () => {
  // 【关键修复】重新从 localStorage 读取用户信息（避免 keep-alive / 缓存导致的旧值不刷新）
  userInfo.value = parseUserFromStorage()
  // 未登录 → 跳转回主页（路由守卫应该已拦截，但双重保险）
  if (!userInfo.value) {
    router.replace('/')
    return
  }
  // 加载当前用户的专属会话
  loadAllConversations()

  // 本机检测（决定是否显示知识库入口）
  try {
    const res = await http.get('/api/system/env')
    const data = res.data?.data || res.data
    if (typeof data?.isLocalhost === 'boolean') isLocalhost.value = data.isLocalhost
  } catch (e) { console.warn('Get env failed:', e); isLocalhost.value = false }
})

// before unload (for SPA on route leave also): cleanup loading state timers
onBeforeUnmount(() => {
  clearTimeout(saveTimer)
  clearTimeout(_toastT)
})
</script>

<style scoped>
.chat-root {
  display: flex;
  width: 100%;
  height: 100vh;
  background: #0a0a14;
  color: #e0e0e0;
  font-family: -apple-system, "Segoe UI", "PingFang SC", "Microsoft YaHei", Roboto, Helvetica, Arial, sans-serif;
  overflow: hidden;
}
.app-bg {
  position: fixed;
  inset: 0;
  background:
    radial-gradient(circle at 20% 0%, rgba(64,158,255,0.08), transparent 45%),
    radial-gradient(circle at 90% 90%, rgba(139,92,246,0.08), transparent 50%);
  pointer-events: none;
  z-index: 0;
}

/* ===== Sidebar ===== */
.sidebar {
  position: relative;
  width: 260px;
  flex-shrink: 0;
  background: rgba(15, 22, 38, 0.92);
  backdrop-filter: blur(6px);
  border-right: 1px solid #1a2333;
  display: flex;
  flex-direction: column;
  transition: width 0.2s ease;
  overflow: hidden;
  z-index: 2;
}
.sidebar.collapsed { width: 52px; }
.sidebar-header {
  display: flex;
  flex-direction: column;
  padding: 14px 12px 12px;
  gap: 12px;
  min-height: 100px;
  border-bottom: 1px solid #1a2333;
  flex-shrink: 0;
}
.sidebar-header.mini-header { padding: 12px 6px; min-height: 48px; }
.logo {
  display: flex;
  align-items: center;
  gap: 8px;
}
.logo-icon { font-size: 22px; }
.logo-text {
  font-size: 15px;
  font-weight: 700;
  background: linear-gradient(135deg, #409EFF, #a78bfa);
  -webkit-background-clip: text;
  -webkit-text-fill-color: transparent;
  background-clip: text;
}
.btn-new-chat {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  padding: 10px 12px;
  background: linear-gradient(135deg, #409EFF, #2a7bd1);
  color: white;
  border: none;
  border-radius: 10px;
  cursor: pointer;
  font-size: 14px;
  font-weight: 600;
  transition: all 0.2s;
}
.btn-new-chat:hover { transform: translateY(-1px); box-shadow: 0 4px 14px rgba(64,158,255,0.4); }
.btn-new-icon { font-size: 16px; line-height: 1; }
.btn-new-chat.mini-only { width: 40px; height: 40px; padding: 0; margin: 0 auto; }

.conv-list {
  flex: 1;
  overflow-y: auto;
  padding: 10px 8px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.conv-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px;
  border-radius: 8px;
  cursor: pointer;
  transition: all 0.15s;
  position: relative;
}
.conv-item:hover { background: #1a2333; }
.conv-item.active {
  background: rgba(64, 158, 255, 0.14);
  box-shadow: inset 2px 0 0 #409EFF;
}
.conv-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}
.conv-title { font-size: 13.5px; color: #fff; font-weight: 500; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.mini-title { text-align: center; font-size: 18px; }
.conv-preview { font-size: 11.5px; color: #7d8594; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.conv-time { font-size: 11px; color: #5f6775; }
.conv-del {
  background: transparent; border: none;
  color: #555; cursor: pointer;
  padding: 2px 6px; border-radius: 4px;
  font-size: 15px; line-height: 1;
}
.conv-del:hover { color: #ff6b6b; background: rgba(255,107,107,0.1); }
.conv-rename {
  background: transparent; border: none;
  color: #555; cursor: pointer;
  padding: 2px 6px; border-radius: 4px;
  font-size: 14px; line-height: 1;
  opacity: 0;
  transition: opacity 0.15s;
}
.conv-item:hover .conv-rename { opacity: 1; }
.conv-rename:hover { color: #409EFF; background: rgba(64,158,255,0.12); }
.conv-title-input {
  width: 100%;
  background: rgba(0,0,0,0.25);
  border: 1px solid #409EFF;
  border-radius: 4px;
  color: #fff;
  font-size: 13.5px;
  padding: 3px 6px;
  outline: none;
  font-family: inherit;
}

.sidebar-footer {
  border-top: 1px solid #1a2333;
  padding: 10px 12px;
  flex-shrink: 0;
}
.sidebar-collapse {
  width: 100%;
  padding: 6px 8px;
  margin-bottom: 10px;
  background: transparent;
  border: 1px solid #1a2333;
  border-radius: 6px;
  color: #8a919f;
  font-size: 12px;
  cursor: pointer;
}
.sidebar-collapse:hover { color: #fff; border-color: #2a3a5c; }

.user-block { display: flex; flex-direction: column; gap: 10px; }
.user-row { display: flex; align-items: center; gap: 10px; }
.user-avatar-sm {
  width: 38px; height: 38px;
  border-radius: 50%;
  background: linear-gradient(135deg, #409EFF, #a78bfa);
  color: white;
  display: flex; align-items: center; justify-content: center;
  font-weight: 700; font-size: 14px;
  flex-shrink: 0;
}
.user-avatar-sm.is-guest { background: linear-gradient(135deg, #e6a23c, #f06c00); }
.user-meta { flex: 1; min-width: 0; }
.user-name { font-size: 13.5px; font-weight: 600; color: #fff; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.user-role { font-size: 11.5px; color: #7d8594; }
.user-actions { display: flex; gap: 8px; }
.user-btn {
  flex: 1;
  padding: 7px 10px;
  background: rgba(255,255,255,0.04);
  border: 1px solid #1a2333;
  border-radius: 6px;
  color: #c4c9d4;
  font-size: 12.5px;
  cursor: pointer;
  transition: all 0.2s;
}
.user-btn:hover { background: rgba(64,158,255,0.1); border-color: rgba(64,158,255,0.3); color: #fff; }
.user-btn.danger { border-color: #4a2020; color: #f08080; }
.user-btn.danger:hover { background: rgba(255,107,107,0.08); border-color: #6b2a2a; color: #ff8080; }

/* ===== Chat Main ===== */
.chat-main {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-width: 0;
  background: transparent;
  position: relative;
  z-index: 1;
  transition: all 0.2s ease;
}
.chat-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 10px 20px;
  background: rgba(15, 22, 38, 0.9);
  backdrop-filter: blur(6px);
  border-bottom: 1px solid #1a2333;
  min-height: 52px;
  gap: 16px;
  flex-wrap: wrap;
  flex-shrink: 0;
  z-index: 3;
}
.header-left { display: flex; align-items: center; gap: 8px; }
.header-right { display: flex; align-items: center; gap: 8px; }
.header-pill {
  background: transparent;
  border: 1px solid transparent;
  color: #aaa;
  padding: 7px 14px;
  border-radius: 8px;
  cursor: pointer;
  font-size: 13.5px;
  transition: all 0.2s;
  font-weight: 500;
}
.header-pill:hover { color: #fff; background: rgba(64,158,255,0.08); border-color: rgba(64,158,255,0.2); }
.header-pill.active { color: #fff; background: rgba(64,158,255,0.18); border-color: rgba(64,158,255,0.4); }
.header-pill.disabled { color: #5f6775; cursor: not-allowed; }
.header-pill.disabled:hover { background: transparent; border-color: transparent; color: #5f6775; }

.model-selector {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 12px;
  background: rgba(255,255,255,0.04);
  border: 1px solid #1a2333;
  border-radius: 8px;
}
.model-label { font-size: 12px; color: #8a919f; }
.model-select {
  background: transparent;
  color: #e0e0e0;
  border: none;
  outline: none;
  font-size: 13px;
  cursor: pointer;
  max-width: 180px;
}
.model-select option { background: #0f1626; color: #e0e0e0; }

/* ===== Chat content ===== */
.chat-content {
  flex: 1;
  overflow-y: auto;
  padding: 24px;
  scroll-behavior: smooth;
}
.welcome-card {
  max-width: 820px;
  margin: 0 auto;
  padding: 30px 20px;
}
.welcome-hero { text-align: center; padding: 20px 0 30px; }
.welcome-hero .hero-icon { font-size: 48px; margin-bottom: 10px; }
.welcome-hero h1 {
  font-size: 32px;
  margin: 0 0 14px;
  font-weight: 700;
  background: linear-gradient(135deg, #409EFF, #a78bfa);
  -webkit-background-clip: text;
  -webkit-text-fill-color: transparent;
  background-clip: text;
}
.welcome-hero .brand { font-weight: 800; }
.hero-desc {
  font-size: 15px;
  line-height: 1.8;
  color: #a0a6b3;
  max-width: 640px;
  margin: 0 auto;
}

.feature-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 14px;
  margin: 30px 0;
}
@media (max-width: 900px) { .feature-grid { grid-template-columns: repeat(2, 1fr); } }
.feature-item {
  padding: 18px 14px;
  background: rgba(15, 22, 38, 0.6);
  border: 1px solid #1a2333;
  border-radius: 12px;
  text-align: center;
  transition: all 0.2s;
}
.feature-item:hover { transform: translateY(-2px); border-color: rgba(64,158,255,0.3); }
.f-icon { font-size: 28px; margin-bottom: 8px; }
.f-title { font-size: 14px; font-weight: 600; color: #fff; margin-bottom: 4px; }
.f-desc { font-size: 12px; color: #8a919f; line-height: 1.5; }

.chips-block { margin-top: 26px; }
.chips-title { font-size: 14px; color: #a0a6b3; margin-bottom: 12px; text-align: center; }
.chips-row {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 10px;
}
.chip {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 16px;
  background: rgba(15, 22, 38, 0.7);
  border: 1px solid #1a2333;
  border-radius: 20px;
  color: #c4c9d4;
  font-size: 13px;
  cursor: pointer;
  transition: all 0.2s;
}
.chip:hover {
  background: rgba(64,158,255,0.1);
  border-color: rgba(64,158,255,0.3);
  color: #fff;
  transform: translateY(-1px);
}
.chip-icon { font-size: 15px; }

/* ===== Messages ===== */
.message {
  max-width: 900px;
  margin: 0 auto 24px;
}
.user-side { display: flex; justify-content: flex-end; gap: 10px; align-items: flex-start; }
.assistant-side { display: flex; gap: 10px; align-items: flex-start; }
.user-avatar, .assistant-avatar {
  width: 34px; height: 34px;
  border-radius: 50%;
  display: flex; align-items: center; justify-content: center;
  flex-shrink: 0;
  font-size: 13px;
  font-weight: 700;
}
.user-avatar {
  background: linear-gradient(135deg, #409EFF, #2a7bd1);
  color: white;
}
.assistant-avatar {
  background: rgba(15, 22, 38, 0.9);
  border: 1px solid #2a3446;
  font-size: 18px;
}
.bubble {
  max-width: 78%;
  padding: 12px 16px;
  border-radius: 12px;
  font-size: 14px;
  line-height: 1.65;
}
.user-bubble {
  background: linear-gradient(135deg, rgba(64,158,255,0.85), rgba(58,132,225,0.85));
  color: white;
  border-top-right-radius: 4px;
}
.user-text { color: white; white-space: pre-wrap; word-break: break-word; }
.user-atts { margin-bottom: 8px; display: flex; flex-wrap: wrap; gap: 8px; }
.user-att-img { max-width: 180px; max-height: 180px; border-radius: 8px; }
.user-att-doc {
  display: inline-block;
  padding: 6px 10px;
  background: rgba(255,255,255,0.12);
  border-radius: 6px;
  font-size: 12.5px;
}
.assistant-bubble {
  background: rgba(15, 22, 38, 0.85);
  border: 1px solid #1a2333;
  border-top-left-radius: 4px;
  color: #d8dce4;
}
.assistant-wrapper { flex: 1; max-width: 82%; min-width: 0; }
.assistant-model-tag {
  display: inline-block;
  padding: 2px 10px;
  margin-bottom: 8px;
  border-radius: 10px;
  font-size: 11.5px;
  font-weight: 600;
}
.tag-qwen { background: rgba(103,194,58,0.15); color: #85ce61; border: 1px solid rgba(103,194,58,0.3); }
.tag-deepseek { background: rgba(139,92,246,0.15); color: #b59cf4; border: 1px solid rgba(139,92,246,0.3); }

.text :deep(p) { margin: 0 0 8px; }
.text :deep(p:last-child) { margin-bottom: 0; }
.text :deep(pre) {
  background: #0a0f1a;
  padding: 12px;
  border-radius: 8px;
  overflow-x: auto;
  border: 1px solid #1a2333;
  margin: 8px 0;
  font-size: 13px;
  line-height: 1.55;
}
.text :deep(code) {
  background: rgba(64,158,255,0.1);
  padding: 2px 6px;
  border-radius: 4px;
  font-size: 13px;
  color: #7cb4ff;
}
.text :deep(pre code) { background: transparent; padding: 0; color: #c4c9d4; }
.text :deep(ul), .text :deep(ol) { padding-left: 22px; margin: 8px 0; }
.text :deep(table) { border-collapse: collapse; margin: 8px 0; }
.text :deep(th), .text :deep(td) {
  border: 1px solid #1a2333;
  padding: 6px 10px;
  font-size: 13px;
}
.text :deep(th) { background: rgba(64,158,255,0.08); }

.loading-indicator {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 10px 14px;
  background: rgba(15, 22, 38, 0.85);
  border: 1px solid #1a2333;
  border-radius: 10px;
  border-top-left-radius: 4px;
  display: inline-flex;
}
.loading-indicator .dot {
  width: 6px; height: 6px; border-radius: 50%;
  background: #409EFF;
  animation: bounce 1.2s infinite;
}
.loading-indicator .dot:nth-child(2) { animation-delay: 0.15s; }
.loading-indicator .dot:nth-child(3) { animation-delay: 0.3s; }
.loading-text { font-size: 13px; color: #8a919f; margin-left: 4px; }
@keyframes bounce {
  0%, 80%, 100% { transform: scale(0.6); opacity: 0.5; }
  40% { transform: scale(1); opacity: 1; }
}

.msg-meta { margin-top: 6px; display: flex; gap: 10px; font-size: 11.5px; color: #5f6775; }

/* Tool Timeline */
.tool-timeline {
  background: rgba(15, 22, 38, 0.7);
  border: 1px solid #1a2333;
  border-radius: 10px;
  margin-bottom: 10px;
  overflow: hidden;
  max-width: 100%;
}
.tt-header {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 12px;
  background: rgba(64,158,255,0.05);
  border-bottom: 1px solid #1a2333;
}
.tt-collapsible { cursor: pointer; }
.tt-dot { width: 8px; height: 8px; border-radius: 50%; background: #409EFF; flex-shrink: 0; }
.tt-summary { flex: 1; font-size: 12.5px; color: #c4c9d4; }
.tt-summary-main strong { color: #409EFF; }
.tt-tool-chip {
  display: inline-block;
  padding: 1px 7px;
  margin: 0 2px;
  background: rgba(103,194,58,0.12);
  color: #85ce61;
  border-radius: 10px;
  font-size: 11px;
  margin-left: 6px;
}
.tt-count {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 11.5px;
  color: #7d8594;
  flex-shrink: 0;
}
.tt-toggle { cursor: pointer; color: #8a919f; }
.tt-body { padding: 10px 12px; }
.tt-step { display: flex; gap: 10px; }
.tt-step-rail { width: 18px; flex-shrink: 0; display: flex; flex-direction: column; align-items: center; padding-top: 3px; }
.tt-step-dot { width: 10px; height: 10px; border-radius: 50%; flex-shrink: 0; }
.tt-step-line { flex: 1; width: 2px; background: #1a2333; margin: 4px 0; }
.dot-tool_call { background: #409EFF; }
.dot-tool_result { background: #67c23a; }
.dot-tool_error { background: #f56c6c; }
.dot-reflection { background: #e6a23c; }
.tt-step-content { flex: 1; min-width: 0; padding: 0 0 10px 0; }
.tt-label { font-size: 11.5px; font-weight: 700; margin-bottom: 4px; }
.call-label { color: #409EFF; }
.result-label { color: #85ce61; }
.error-label { color: #f56c6c; }
.reflection-label { color: #e6a23c; }
.tt-tool-name { font-size: 13px; font-weight: 600; color: #d8dce4; margin-bottom: 4px; }
.tt-args, .tt-result {
  background: #0a0f1a;
  border: 1px solid #1a2333;
  padding: 8px 10px;
  border-radius: 6px;
  font-size: 12.5px;
  color: #b0b8c8;
  overflow-x: auto;
  max-height: 320px;
  overflow-y: auto;
  margin: 0;
  white-space: pre-wrap;
  word-break: break-word;
}
.tt-text { font-size: 13px; }
.error-text { color: #f56c6c; }

/* ===== Input ===== */
.input-area {
  padding: 10px 20px 14px;
  flex-shrink: 0;
  border-top: 1px solid #1a2333;
  background: rgba(15, 22, 38, 0.92);
  backdrop-filter: blur(6px);
}
.attachment-preview {
  display: flex;
  gap: 8px;
  margin-bottom: 8px;
  flex-wrap: wrap;
}
.attachment-chip {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 5px 10px;
  background: rgba(255,255,255,0.05);
  border: 1px solid #1a2333;
  border-radius: 6px;
  font-size: 12px;
  color: #c4c9d4;
}
.att-thumb { width: 30px; height: 30px; object-fit: cover; border-radius: 4px; }
.att-icon { font-size: 16px; }
.att-name { max-width: 140px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.att-remove {
  background: transparent; border: none;
  color: #7d8594; cursor: pointer;
  font-size: 16px; line-height: 1;
  padding: 0 2px;
}
.att-remove:hover { color: #ff6b6b; }

.input-row {
  display: flex;
  align-items: flex-end;
  gap: 8px;
  max-width: 900px;
  margin: 0 auto;
  background: rgba(10, 15, 26, 0.95);
  border: 1px solid #1a2333;
  border-radius: 14px;
  padding: 6px 8px 6px 6px;
  transition: border-color 0.2s;
}
.input-row:focus-within { border-color: rgba(64,158,255,0.5); }
.btn-upload, .btn-send {
  width: 40px; height: 40px;
  border: none;
  border-radius: 10px;
  background: transparent;
  cursor: pointer;
  font-size: 18px;
  flex-shrink: 0;
  transition: all 0.2s;
  display: flex; align-items: center; justify-content: center;
}
.btn-upload:hover { background: rgba(255,255,255,0.05); }
.btn-send {
  background: linear-gradient(135deg, #409EFF, #2a7bd1);
  color: white;
}
.btn-send:hover:not(:disabled) { transform: translateY(-1px); box-shadow: 0 4px 12px rgba(64,158,255,0.4); }
.btn-send:disabled { opacity: 0.4; cursor: not-allowed; }
.btn-upload:disabled { opacity: 0.4; cursor: not-allowed; }

textarea {
  flex: 1;
  min-height: 40px;
  max-height: 180px;
  padding: 10px 12px;
  background: transparent;
  border: none;
  outline: none;
  resize: none;
  font-family: inherit;
  font-size: 14px;
  color: #e0e0e0;
  line-height: 1.5;
}
textarea::placeholder { color: #5f6775; }
textarea:disabled { opacity: 0.5; cursor: not-allowed; }

.input-tips {
  text-align: center;
  font-size: 11.5px;
  color: #5f6775;
  margin-top: 8px;
}

/* ===== Toasts ===== */
.toast {
  position: fixed;
  top: 22px;
  left: 50%;
  transform: translateX(-50%);
  padding: 12px 20px;
  border-radius: 10px;
  font-size: 14px;
  z-index: 10000;
  display: flex;
  align-items: center;
  gap: 8px;
  box-shadow: 0 6px 20px rgba(0,0,0,0.4);
}
.toast-icon { font-size: 16px; }
.error-toast { background: #5a2020; color: #ffb8b8; border: 1px solid #7c2a2a; }
.info-toast { background: #1a3a5f; color: #b8d8ff; border: 1px solid #2a5080; }

.fade-enter-active, .fade-leave-active { transition: opacity 0.2s, transform 0.2s; }
.fade-enter-from, .fade-leave-to { opacity: 0; transform: translate(-50%, -10px); }
</style>
