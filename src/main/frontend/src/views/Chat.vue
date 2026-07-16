<template>
  <div class="chat-container">
    <el-card shadow="never" class="chat-main">
      <template #header>
        <div class="card-header">
          <span><el-icon><ChatDotRound /></el-icon> AI 智能助手</span>
          <div>
            <el-button size="small" @click="router.push('/home')">返回首页</el-button>
            <el-button size="small" type="danger" plain @click="clearHistory">清空对话</el-button>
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
          <div class="bubble" v-html="renderMarkdown(msg.content)"></div>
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
          @keydown.enter.exact.prevent="sendMessage" :disabled="loading" resize="none" />
        <el-button type="primary" :icon="Promotion" circle :loading="loading" @click="sendMessage"
          style="margin-left: 10px; align-self: flex-end;" />
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { ref, nextTick, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ChatDotRound, Loading, Promotion } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { chat } from '@/api/chat'

const router = useRouter()

const messages = ref([])
const inputText = ref('')
const loading = ref(false)
const messageListRef = ref(null)

onMounted(() => {
  const saved = JSON.parse(localStorage.getItem('chat_history') || '[]')
  if (saved.length > 0) messages.value = saved
})

function scrollToBottom() {
  nextTick(() => {
    if (messageListRef.value) {
      messageListRef.value.scrollTop = messageListRef.value.scrollHeight
    }
  })
}

function saveHistory() {
  localStorage.setItem('chat_history', JSON.stringify(messages.value))
}

function renderMarkdown(text) {
  // 简单换行处理，后续可引入 marked 库
  return text.replace(/\n/g, '<br/>')
}

async function sendMessage() {
  const text = inputText.value.trim()
  if (!text || loading.value) return

  messages.value.push({ role: 'user', content: text })
  inputText.value = ''
  saveHistory()
  scrollToBottom()

  loading.value = true
  try {
    const res = await chat({
      message: text,
      userId: JSON.parse(localStorage.getItem('user') || '{}').id
    })

    // 兼容后端不同返回格式
    const reply = res.data?.data || res.data?.reply || res.data || '抱歉，我无法回答这个问题。'
    messages.value.push({ role: 'assistant', content: typeof reply === 'string' ? reply : JSON.stringify(reply) })
    saveHistory()
  } catch (err) {
    console.error(err)
    messages.value.push({ role: 'assistant', content: '网络异常，请稍后重试。' })
    saveHistory()
  } finally {
    loading.value = false
    scrollToBottom()
  }
}

function clearHistory() {
  messages.value = []
  saveHistory()
  ElMessage.info('对话已清空')
}
</script>

<style scoped>
.chat-container {
  height: calc(100vh - 60px);
  padding: 20px;
  box-sizing: border-box;
}

.chat-main {
  height: 100%;
  display: flex;
  flex-direction: column;
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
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

.avatar-user {
  background: #409EFF;
  color: #fff;
}

.avatar-assistant {
  background: #67C23A;
  color: #fff;
}

.bubble {
  max-width: 65%;
  padding: 10px 14px;
  border-radius: 8px;
  line-height: 1.6;
  word-break: break-word;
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
