<template>
  <div class="home-root">
    <div class="home-bg"></div>

    <div class="home-content">
      <!-- Welcome Hero -->
      <section class="hero">
        <div class="hero-icon">✨</div>
        <h1 class="hero-title">
          你好，我是 <span class="brand">灵伴 AI</span>
        </h1>
        <p class="hero-desc">
          基于 <strong>Java / Spring Boot</strong> 打造的通用智能体对话平台。<br>
          支持 <strong>RAG 知识库 · Function Calling 工具调度 · 长短期记忆 · SSE 流式输出</strong>。
        </p>
      </section>

      <!-- Auth Entry Buttons (Main Focus) -->
      <section class="auth-block">
        <h2 class="auth-title">🚀 立即开始</h2>
        <div class="auth-buttons">
          <button class="auth-btn primary" @click="showLogin = true">
            <span class="auth-icon">👤</span>
            <span class="auth-label">登录</span>
            <span class="auth-hint">已有账号直接进入</span>
          </button>
          <button class="auth-btn secondary" @click="showRegister = true">
            <span class="auth-icon">📝</span>
            <span class="auth-label">注册</span>
            <span class="auth-hint">注册永久保留记忆</span>
          </button>
          <button class="auth-btn guest" @click="enterGuestMode">
            <span class="auth-icon">🧑‍💼</span>
            <span class="auth-label">HR 访客模式</span>
            <span class="auth-hint">免注册体验，退出自动清理数据</span>
          </button>
        </div>
      </section>

      <!-- Project Brief Intro -->
      <section class="arch-intro">
        <h3 class="section-title">🎯 项目简介</h3>
        <p class="section-text">
          基于 <strong>Java 17 + Spring Boot 3.5</strong> 自研的通用智能体 ReAct Agent 全链路实现。
          支持 <strong>RAG 知识库 · 工具调度 · 长短期记忆</strong>，可一键通过 cpolar 公网访问。
        </p>

        <h3 class="section-title">🧱 核心模块</h3>
        <ul class="kw-list">
          <li><strong>Function Calling 引擎</strong>：自研单流 API，1 次 HTTP 并发识别 tool_calls 与 content delta，<em>消除首 token 延迟 3~5s</em></li>
          <li><strong>8 个内建工具</strong>：Tavily/Bing 双降级搜索、天气、计算器、代码执行、URL 抓取等。CompletableFuture 并行 + 30s 超时 + 2 次指数退避 + Redis TTL 缓存</li>
          <li><strong>RAG 向量知识库</strong>：TextSplitter → DashScope 向量化 → MongoDB 存储。ToolNecessityGate 命中后跳过工具调用节省 40% 成本</li>
          <li><strong>三层记忆系统</strong>：短期（Redis List）+ 实体（Redis Hash）+ 长期（异步摘要向量化），<em>cosine 相似度 + 时间戳加权</em></li>
          <li><strong>SSE 真流式前端</strong>：Vue 3 + Marked 增量 Markdown（容错语法）+ DOMPurify XSS 防护，localStorage 持久化</li>
          <li><strong>用户隔离</strong>：JWT 认证 + MyBatis/MySQL 用户体系，HR 游客模式自动清理数据，<em>每个用户对话与记忆完全独立</em></li>
        </ul>

        <h3 class="section-title">🧩 技术栈</h3>
        <div class="tech-grid">
          <div class="tech-card"><strong>后端</strong><span>Java 17 · Spring Boot 3.5 · MyBatis · LangChain4j</span></div>
          <div class="tech-card"><strong>存储</strong><span>Redis · MongoDB · MySQL</span></div>
          <div class="tech-card"><strong>LLM</strong><span>DeepSeek R1 · Qwen · DashScope Embedding</span></div>
          <div class="tech-card"><strong>前端</strong><span>Vue 3 · Vite · Marked · DOMPurify</span></div>
          <div class="tech-card"><strong>协议</strong><span>HTTP · SSE (text/event-stream) · RESTful JSON</span></div>
          <div class="tech-card"><strong>部署</strong><span>Spring Boot JAR · cpolar 内网穿透 · public-mode</span></div>
        </div>
      </section>
    </div>

    <!-- 登录弹窗 -->
    <transition name="fade">
      <div v-if="showLogin" class="modal-mask" @click.self="showLogin = false">
        <div class="modal-dialog">
          <header class="modal-header">
            <h3>👤 登录账号</h3>
            <button class="close-btn" @click="showLogin = false">×</button>
          </header>
          <div class="modal-body">
            <div class="form-group">
              <label>用户名</label>
              <input v-model="loginForm.username" type="text" class="form-input" placeholder="请输入用户名" />
            </div>
            <div class="form-group">
              <label>密码</label>
              <input v-model="loginForm.password" type="password" class="form-input" placeholder="请输入密码" @keydown.enter="doLogin" />
            </div>
            <button class="modal-btn primary" @click="doLogin">登录</button>
            <p class="modal-tip">还没有账号？<a class="link" @click="showLogin = false; showRegister = true">立即注册</a></p>
          </div>
        </div>
      </div>
    </transition>

    <!-- 注册弹窗 -->
    <transition name="fade">
      <div v-if="showRegister" class="modal-mask" @click.self="showRegister = false">
        <div class="modal-dialog">
          <header class="modal-header">
            <h3>📝 注册账号</h3>
            <button class="close-btn" @click="showRegister = false">×</button>
          </header>
          <div class="modal-body">
            <div class="form-group">
              <label>用户名</label>
              <input v-model="registerForm.username" type="text" class="form-input" placeholder="请输入用户名" />
            </div>
            <div class="form-group">
              <label>密码</label>
              <input v-model="registerForm.password" type="password" class="form-input" placeholder="请输入密码" />
            </div>
            <div class="form-group">
              <label>确认密码</label>
              <input v-model="registerForm.confirmPassword" type="password" class="form-input" placeholder="请再次输入密码" @keydown.enter="doRegister" />
            </div>
            <button class="modal-btn primary" @click="doRegister">注册</button>
            <p class="modal-tip">已有账号？<a class="link" @click="showRegister = false; showLogin = true">立即登录</a></p>
          </div>
        </div>
      </div>
    </transition>

    <!-- 错误提示 -->
    <transition name="fade">
      <div v-if="showError" class="toast error-toast">
        <span class="toast-icon">❌</span>
        <span>{{ errorMsg }}</span>
      </div>
    </transition>

    <!-- 信息提示 -->
    <transition name="fade">
      <div v-if="showInfo" class="toast info-toast">
        <span class="toast-icon">ℹ️</span>
        <span>{{ infoMsg }}</span>
      </div>
    </transition>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import axios from 'axios'

const router = useRouter()

// ========== HTTP 封装 ==========
const http = axios.create({ baseURL: '/' })
http.interceptors.response.use(
  (res) => res,
  (err) => {
    if (err && err.response && err.response.status === 401) {
      localStorage.removeItem('user')
    }
    return Promise.reject(err)
  }
)

// ========== 状态 ==========
const showLogin = ref(false)
const showRegister = ref(false)
const loginForm = ref({ username: '', password: '' })
const registerForm = ref({ username: '', password: '', confirmPassword: '' })
const errorMsg = ref('')
const showError = ref(false)
const infoMsg = ref('')
const showInfo = ref(false)

let toastTimer = null
function showErrorMsg(msg) {
  errorMsg.value = msg
  showError.value = true
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => (showError.value = false), 3500)
}
function showInfoMsg(msg) {
  infoMsg.value = msg
  showInfo.value = true
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => (showInfo.value = false), 3000)
}

// ========== 登录 / 注册 / 访客 ==========
async function doLogin() {
  const { username, password } = loginForm.value
  if (!username || !password) { showErrorMsg('请输入用户名和密码'); return }
  try {
    const res = await http.post('/api/auth/login', { username, password })
    const data = res.data?.data || res.data
    const info = {
      userId: data.userId ?? data.user?.id,
      username: data.username || username,
      role: data.role || 'user',
      token: data.token
    }
    localStorage.setItem('user', JSON.stringify(info))
    loginForm.value = { username: '', password: '' }
    showLogin.value = false
    showInfoMsg(`登录成功，欢迎 ${info.username}！`)
    setTimeout(() => router.push('/agent'), 500)
  } catch (e) {
    const msg = e?.response?.data?.message || e?.message || '登录失败'
    showErrorMsg(msg)
  }
}

async function doRegister() {
  const { username, password, confirmPassword } = registerForm.value
  if (!username || !password) { showErrorMsg('请输入用户名和密码'); return }
  if (password !== confirmPassword) { showErrorMsg('两次输入的密码不一致'); return }
  try {
    await http.post('/api/auth/register', { username, password })
    showInfoMsg('注册成功，请登录')
    showRegister.value = false
    const uname = username
    registerForm.value = { username: '', password: '', confirmPassword: '' }
    loginForm.value.username = uname
    showLogin.value = true
  } catch (e) {
    const msg = e?.response?.data?.message || e?.message || '注册失败'
    showErrorMsg(msg)
  }
}

async function enterGuestMode() {
  try {
    const res = await http.post('/api/auth/guest', { label: 'HR' })
    const data = res.data?.data || res.data
    const info = {
      userId: data.userId ?? data.user?.id,
      username: data.username || 'HR访客',
      role: 'guest',
      guestSessionId: data.guestSessionId,
      token: data.token
    }
    localStorage.setItem('user', JSON.stringify(info))
    showInfoMsg(`已进入 HR 访客模式，会话ID: ${info.guestSessionId.slice(-6)}`)
    setTimeout(() => router.push('/agent'), 600)
  } catch (e) {
    const msg = e?.response?.data?.message || e?.message || '进入访客模式失败'
    showErrorMsg(msg)
  }
}

onMounted(() => {
  // 【路由锁定】强制停在主页，不再做任何自动跳转（即使已登录，也必须经过主页入口按钮进入）
  // 原因：需求明确"每次进入网页都自动跳转home页面，做路由拦截锁定"
  try { localStorage.getItem('user') /* 只读，不跳 */ } catch (e) {}
})
</script>

<style scoped>
.home-root {
  position: relative;
  min-height: 100vh;
  width: 100%;
  background: #0a0a14;
  color: #e0e0e0;
  font-family: -apple-system, "Segoe UI", "PingFang SC", "Microsoft YaHei", Roboto, Helvetica, Arial, sans-serif;
  overflow-x: hidden;
}
.home-bg {
  position: fixed;
  inset: 0;
  background:
    radial-gradient(circle at 20% 10%, rgba(64,158,255,0.15), transparent 50%),
    radial-gradient(circle at 80% 80%, rgba(139,92,246,0.12), transparent 50%);
  pointer-events: none;
}
.home-content {
  position: relative;
  max-width: 1080px;
  margin: 0 auto;
  padding: 60px 32px 80px;
}

/* Hero */
.hero { text-align: center; padding: 30px 0 50px; }
.hero-icon { font-size: 56px; margin-bottom: 12px; }
.hero-title {
  font-size: 42px;
  margin: 0 0 16px;
  font-weight: 700;
  background: linear-gradient(135deg, #409EFF, #a78bfa);
  -webkit-background-clip: text;
  -webkit-text-fill-color: transparent;
  background-clip: text;
}
.brand { font-weight: 800; }
.hero-desc {
  font-size: 17px;
  line-height: 1.8;
  color: #a0a6b3;
  max-width: 720px;
  margin: 0 auto;
}

/* Auth Buttons */
.auth-block {
  background: rgba(15, 22, 38, 0.7);
  border: 1px solid #1a2333;
  border-radius: 16px;
  padding: 32px;
  margin-bottom: 48px;
  backdrop-filter: blur(10px);
}
.auth-title {
  text-align: center;
  margin: 0 0 24px;
  font-size: 22px;
  color: #e0e0e0;
}
.auth-buttons {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 20px;
}
@media (max-width: 768px) { .auth-buttons { grid-template-columns: 1fr; } }
.auth-btn {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 28px 20px;
  border: 2px solid transparent;
  border-radius: 14px;
  background: linear-gradient(135deg, #111827, #0f1626);
  color: #e0e0e0;
  cursor: pointer;
  transition: all 0.25s ease;
}
.auth-btn:hover { transform: translateY(-3px); }
.auth-btn.primary {
  border-color: #409EFF;
  box-shadow: 0 4px 20px rgba(64,158,255,0.25);
}
.auth-btn.primary:hover { background: linear-gradient(135deg, #1e3a5f, #111827); }
.auth-btn.secondary { border-color: #67c23a; box-shadow: 0 4px 18px rgba(103,194,58,0.2); }
.auth-btn.secondary:hover { background: linear-gradient(135deg, #2a3d1e, #111827); }
.auth-btn.guest {
  border-color: #e6a23c;
  box-shadow: 0 4px 22px rgba(230,162,60,0.28);
}
.auth-btn.guest:hover { background: linear-gradient(135deg, #3d2e17, #111827); }
.auth-icon { font-size: 36px; }
.auth-label { font-size: 20px; font-weight: 700; }
.auth-hint { font-size: 12px; color: #8a919f; }

/* Architecture intro */
.arch-intro { }
.section-title {
  font-size: 20px;
  margin: 32px 0 14px;
  color: #f0f0f0;
  padding-left: 12px;
  border-left: 4px solid #409EFF;
}
.section-text {
  color: #a0a6b3;
  line-height: 1.8;
  margin: 0 0 8px;
}
.kw-list {
  list-style: none;
  padding: 0;
  margin: 0 0 8px;
}
.kw-list li {
  padding: 10px 14px;
  background: rgba(15, 22, 38, 0.5);
  border-radius: 8px;
  margin-bottom: 10px;
  color: #c4c9d4;
  line-height: 1.7;
  border-left: 3px solid #409EFF;
}
.kw-list em { color: #67c23a; font-style: normal; font-weight: 600; }
.tech-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 12px;
}
@media (max-width: 768px) { .tech-grid { grid-template-columns: 1fr 1fr; } }
.tech-card {
  padding: 14px 16px;
  background: rgba(15, 22, 38, 0.6);
  border-radius: 10px;
  border: 1px solid #1a2333;
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.tech-card strong { color: #409EFF; font-size: 14px; }
.tech-card span { color: #a0a6b3; font-size: 13px; line-height: 1.5; }

/* Modals & Toasts (reuse same style as Chat.vue) */
.modal-mask {
  position: fixed; inset: 0; background: rgba(0,0,0,0.65);
  display: flex; align-items: center; justify-content: center; z-index: 9999;
}
.modal-dialog {
  width: 420px; max-width: 92vw;
  background: #0f1626; border: 1px solid #1a2333;
  border-radius: 14px; overflow: hidden;
  box-shadow: 0 20px 60px rgba(0,0,0,0.5);
}
.modal-header {
  display: flex; justify-content: space-between; align-items: center;
  padding: 18px 24px; border-bottom: 1px solid #1a2333;
}
.modal-header h3 { margin: 0; font-size: 18px; }
.close-btn {
  background: none; border: none; color: #8a919f;
  font-size: 24px; cursor: pointer; line-height: 1;
}
.close-btn:hover { color: #fff; }
.modal-body { padding: 24px; }
.form-group { margin-bottom: 18px; }
.form-group label {
  display: block; margin-bottom: 6px;
  font-size: 13px; color: #a0a6b3;
}
.form-input {
  width: 100%; padding: 10px 14px;
  background: #111827; border: 1px solid #2a3446;
  border-radius: 8px; color: #e0e0e0;
  font-size: 14px; box-sizing: border-box;
}
.form-input:focus { outline: none; border-color: #409EFF; }
.modal-btn {
  width: 100%; padding: 12px;
  border: none; border-radius: 8px;
  font-size: 15px; font-weight: 600;
  cursor: pointer; transition: all 0.2s;
}
.modal-btn.primary {
  background: linear-gradient(135deg, #409EFF, #337ecc);
  color: white;
}
.modal-btn.primary:hover { opacity: 0.92; transform: translateY(-1px); }
.modal-tip { margin: 14px 0 0; text-align: center; font-size: 13px; color: #8a919f; }
.modal-tip .link { color: #409EFF; cursor: pointer; }

.toast {
  position: fixed; top: 24px; left: 50%; transform: translateX(-50%);
  padding: 12px 20px; border-radius: 10px;
  font-size: 14px; z-index: 10000;
  display: flex; align-items: center; gap: 8px;
  box-shadow: 0 6px 20px rgba(0,0,0,0.4);
}
.toast-icon { font-size: 16px; }
.error-toast { background: #5a2020; color: #ffb8b8; border: 1px solid #7c2a2a; }
.info-toast { background: #1a3a5f; color: #b8d8ff; border: 1px solid #2a5080; }

.fade-enter-active, .fade-leave-active { transition: opacity 0.2s; }
.fade-enter-from, .fade-leave-to { opacity: 0; }
</style>
