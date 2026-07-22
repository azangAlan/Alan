<template>
  <div class="chat-container">
    <div class="chat-layout">
      <!-- 左侧：会话列表（一个用户可建多个对话） -->
      <aside class="conv-sidebar">
        <div class="conv-sidebar-header">
          <span>对话列表</span>
          <el-button size="small" type="primary" :icon="Plus" @click="newConversation">新建</el-button>
        </div>
        <div class="conv-list">
          <div v-for="c in conversations" :key="c.id"
               :class="['conv-item', c.id === conversationId ? 'active' : '']"
               @click="switchConversation(c.id)">
            <span class="conv-title">{{ c.title }}</span>
            <el-button class="conv-del" link type="danger" size="small"
                       @click.stop="removeConversation(c.id)">删</el-button>
          </div>
          <div v-if="!conversations.length" class="conv-empty">暂无对话，点「新建」</div>
        </div>
      </aside>

      <!-- 右侧：聊天主区 -->
      <el-card shadow="never" class="chat-main">
        <template #header>
          <div class="card-header">
            <span><el-icon><ChatDotRound /></el-icon> AI 智能助手</span>
            <div class="header-actions">
              <el-select v-model="selectedModel" size="small" style="width: 160px"
                         placeholder="选择模型" @change="onModelChange">
                <el-option v-for="m in modelOptions" :key="m.value" :label="m.label" :value="m.value" />
              </el-select>
              <el-button size="small" @click="router.push('/home')">返回首页</el-button>
              <el-button size="small" type="danger" plain :disabled="!conversationId"
                         @click="removeConversation(conversationId)">删除该对话</el-button>
            </div>
          </div>
        </template>

        <!-- 消息列表 -->
        <div class="message-list" ref="messageListRef">
          <div v-if="messages.length === 0" class="empty-tip">
            <el-empty description="开始和 AI 聊天吧！" :image-size="120" />
          </div>
          <div v-for="(msg, idx) in messages" :key="idx" :class="['message-wrap', msg.role]">
            <el-avatar :size="36" :class="'avatar-' + msg.role">
              {{ msg.role === 'user' ? '我' : 'AI' }}
            </el-avatar>
            <div class="bubble">{{ msg.content }}</div>
          </div>
          <div v-if="loading" class="message-wrap assistant">
            <el-avatar :size="36" class="avatar-assistant">AI</el-avatar>
            <div class="bubble">
              <el-icon class="is-loading"><Loading /></el-icon> 思考中...
            </div>
          </div>
        </div>

        <!-- 输入区 -->
        <div class="input-area">
          <el-input v-model="inputText" type="textarea" :rows="2" placeholder="输入你的问题..."
            @keydown.enter.exact.prevent="sendMessage" :disabled="loading || !conversationId" resize="none" />
          <el-button type="primary" :icon="Promotion" circle :loading="loading" @click="sendMessage"
            :disabled="!conversationId" style="margin-left: 10px; align-self: flex-end;" />
        </div>
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { ref, nextTick, onMounted, computed, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ChatDotRound, Loading, Promotion, Plus } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { chat, chatStream, deleteConversation } from '@/api/chat'

const router = useRouter()

// 当前登录用户（无则 0）。会话列表 / 历史都按 userId 隔离，换账号互不串台
const currentUser = JSON.parse(localStorage.getItem('user') || '{}')
const currentUserId = currentUser.id ?? 0

const conversations = ref([])        // [{ id, title, createdAt }]
const conversationId = ref('')       // 当前激活的会话 ID
const messages = ref([])
const inputText = ref('')
const loading = ref(false)           // 控制"思考中..."与按钮 loading 态
const messageListRef = ref(null)

// localStorage 按 用户+会话 分桶
const storageKey = computed(() => `chat_history_${currentUserId}_${conversationId.value}`)
const convListKey = `chat_conversations_${currentUserId}`

// 可选模型列表（value 与后端 AssistantFactory 中的模型标识一致）
const modelOptions = [
  { value: 'deepseek-chat', label: 'DeepSeek' },
  { value: 'qwen-plus', label: '通义千问 Plus' },
  { value: 'qwen-max', label: '通义千问 Max' },
  { value: 'qwen-turbo', label: '通义千问 Turbo' },
]
// 记住用户上次选择的模型
const selectedModel = ref(localStorage.getItem('chat_selected_model') || 'deepseek-chat')
watch(selectedModel, v => localStorage.setItem('chat_selected_model', v))
function onModelChange() {
  const label = modelOptions.find(m => m.value === selectedModel.value)?.label || selectedModel.value
  ElMessage.success('已切换模型：' + label)
}

function uid() {
  return (window.crypto && crypto.randomUUID) ? crypto.randomUUID() : (Date.now() + '_' + Math.random().toString(16).slice(2))
}

function loadConversations() {
  try {
    conversations.value = JSON.parse(localStorage.getItem(convListKey) || '[]')
  } catch {
    conversations.value = []
  }
}

function saveConversations() {
  localStorage.setItem(convListKey, JSON.stringify(conversations.value))
}

function loadMessages() {
  const saved = JSON.parse(localStorage.getItem(storageKey.value) || '[]')
  messages.value = saved
}

function saveHistory() {
  localStorage.setItem(storageKey.value, JSON.stringify(messages.value))
}

// 新建对话：生成 ID，置为激活，清空消息
function newConversation() {
  const conv = { id: uid(), title: '新对话', createdAt: new Date().toLocaleString() }
  conversations.value.unshift(conv)
  conversationId.value = conv.id
  messages.value = []
  saveConversations()
}

// 切换对话：先切 ID，再加载对应历史
function switchConversation(id) {
  if (id === conversationId.value) return
  conversationId.value = id
  loadMessages()
}

// 删除某对话：清前端展示 + 清本地缓存 + 删后台 Mongo 数据
async function removeConversation(id) {
  if (!id) return
  try {
    await ElMessageBox.confirm('确定删除该对话？将同时清除后台保存的记录，不可恢复。', '删除对话', {
      type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消'
    })
  } catch {
    return // 用户取消
  }
  const key = `chat_history_${currentUserId}_${id}`
  localStorage.removeItem(key)
  try {
    await deleteConversation({ userId: currentUserId, conversationId: id })
  } catch (e) {
    console.error(e)
  }
  conversations.value = conversations.value.filter(c => c.id !== id)
  saveConversations()
  // 若删的是当前激活会话，自动选中另一个（没有则清空）
  if (conversationId.value === id) {
    if (conversations.value.length) {
      conversationId.value = conversations.value[0].id
      loadMessages()
    } else {
      conversationId.value = ''
      messages.value = []
    }
  }
  ElMessage.success('对话已删除')
}

function scrollToBottom() {
  nextTick(() => {
    if (messageListRef.value) {
      messageListRef.value.scrollTop = messageListRef.value.scrollHeight
    }
  })
}

async function sendMessage() {
  const text = inputText.value.trim()
  if (!text || loading.value || !conversationId.value) return

  // 首条消息自动作为对话标题
  const conv = conversations.value.find(c => c.id === conversationId.value)
  if (conv && (conv.title === '新对话' || !conv.title)) {
    conv.title = text.length > 12 ? text.slice(0, 12) + '\u2026' : text
    saveConversations()
  }

  messages.value.push({ role: 'user', content: text })
  inputText.value = ''
  saveHistory()
  scrollToBottom()

  // 添加空的 assistant 消息用于流式追加；从数组取出 Proxy 对象直接修改
  messages.value.push({ role: 'assistant', content: '' })
  const assistantMsg = messages.value[messages.value.length - 1]
  loading.value = true

  try {
    const response = await chatStream({
      message: text,
      userId: currentUserId,
      conversationId: conversationId.value,
      model: selectedModel.value,
    })

    if (!response.ok) {
      throw new Error(`HTTP ${response.status}: ${response.statusText}`)
    }

    const reader = response.body.getReader()
    const decoder = new TextDecoder()
    let buffer = ''
    let chunkCount = 0

    // 关键：关闭 loading 让 assistant 气泡显示出来
    loading.value = false

    while (true) {
      const { done, value } = await reader.read()
      if (done) break

      chunkCount++
      buffer += decoder.decode(value, { stream: true })
      const lines = buffer.split('\n')
      buffer = lines.pop() || ''

      for (const line of lines) {
        const trimmed = line.trim()
        if (!trimmed || !trimmed.startsWith('data:')) continue
        const payload = trimmed.slice(5).trim()
        if (payload === '[DONE]') continue
        assistantMsg.content += payload
      }

      scrollToBottom()
    }

    saveHistory()
  } catch (err) {
    console.error(err)
    if (!assistantMsg.content) {
      assistantMsg.content = '网络异常，请稍后重试。'
    }
    saveHistory()
  } finally {
    loading.value = false
    scrollToBottom()
  }
}

onMounted(() => {
  loadConversations()
  if (!conversations.value.length) {
    newConversation()
  } else {
    conversationId.value = conversations.value[0].id
    loadMessages()
  }
})
</script>

<style scoped>
.chat-container {
  height: calc(100vh - 60px);
  padding: 20px;
  box-sizing: border-box;
}
.chat-layout {
  display: flex;
  gap: 16px;
  height: 100%;
}

/* 左侧会话列表 */
.conv-sidebar {
  width: 220px;
  flex-shrink: 0;
  background: #fff;
  border-radius: 6px;
  display: flex;
  flex-direction: column;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.08);
  overflow: hidden;
}
.conv-sidebar-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 12px 12px;
  border-bottom: 1px solid #eee;
  font-weight: 600;
}
.conv-list {
  flex: 1;
  overflow-y: auto;
  padding: 8px;
}
.conv-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8px 10px;
  border-radius: 6px;
  cursor: pointer;
  margin-bottom: 4px;
}
.conv-item:hover { background: #f5f7fa; }
.conv-item.active { background: #ecf5ff; color: #409EFF; }
.conv-title {
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 14px;
}
.conv-del { margin-left: 6px; }
.conv-empty {
  text-align: center;
  color: #999;
  font-size: 13px;
  padding: 20px 0;
}

/* 右侧聊天区 */
.chat-main {
  flex: 1;
  min-width: 0;
  height: 100%;
  display: flex;
  flex-direction: column;
}
.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.header-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}
.message-list {
  flex: 1;
  overflow-y: auto;
  padding: 16px 0;
  background: #fafbfc;
  border-radius: 6px;
  margin-bottom: 16px;
}
.empty-tip {
  display: flex;
  justify-content: center;
  align-items: center;
  height: 300px;
}
.message-wrap {
  display: flex;
  gap: 10px;
  margin-bottom: 18px;
  padding: 0 16px;
}
.message-wrap.user {
  flex-direction: row-reverse;
}
.avatar-user { background: #409EFF; color: #fff; }
.avatar-assistant { background: #67C23A; color: #fff; }
.bubble {
  max-width: 65%;
  padding: 10px 14px;
  border-radius: 8px;
  line-height: 1.6;
  word-break: break-word;
  white-space: pre-wrap;       /* 保留换行和空格 */
  font-size: 14px;
}
.user .bubble {
  background: #409EFF;
  color: #fff;
  border-top-right-radius: 2px;
}
.assistant .bubble {
  background: #fff;
  color: #303133;
  border-top-left-radius: 2px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.08);
}

.input-area {
  display: flex;
  align-items: center;
}
</style>
