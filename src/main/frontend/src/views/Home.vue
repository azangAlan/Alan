<template>
  <div class="home-container">
    <!-- 顶部导航 -->
    <el-menu mode="horizontal" :ellipsis="false" router background-color="#545c64" text-color="#fff"
      active-text-color="#ffd04b" class="nav-bar">
      <div class="logo">简历管理系统</div>
      <el-menu-item index="/home">首页</el-menu-item>
      <el-menu-item index="/resume">我的简历</el-menu-item>
      <el-menu-item index="/chat">AI 助手</el-menu-item>
      <el-menu-item index="/optimize">简历优化</el-menu-item>
      <el-menu-item index="/match">职位匹配</el-menu-item>
      <div class="nav-right">
        <span style="color: #fff; margin-right: 10px;">{{ currentUser?.name || currentUser?.username }}</span>
        <el-button type="warning" size="small" @click="handleLogout">退出登录</el-button>
      </div>
    </el-menu>

    <!-- 主内容区 -->
    <main class="main-content">
      <el-row :gutter="20" justify="center">
        <el-col :span="20">
          <!-- 欢迎区域 -->
          <el-card shadow="hover" class="welcome-card">
            <h1>欢迎回来，{{ currentUser?.name || '用户' }}！</h1>
            <p>这是你的个人简历管理平台，可以管理简历、获取 AI 优化建议、匹配职位。</p>
            <el-row :gutter="16" style="margin-top: 24px;">
              <el-col :span="8">
                <el-card shadow="hover" class="feature-card" @click="$router.push('/resume')">
                  <el-icon :size="40" color="#409EFF"><Document /></el-icon>
                  <h3>管理简历</h3>
                  <p>编辑和维护你的个人信息与工作经历</p>
                </el-card>
              </el-col>
              <el-col :span="8">
                <el-card shadow="hover" class="feature-card" @click="$router.push('/optimize')">
                  <el-icon :size="40" color="#67C23A"><MagicStick /></el-icon>
                  <h3>AI 优化</h3>
                  <p>利用 AI 智能优化你的简历内容</p>
                </el-card>
              </el-col>
              <el-col :span="8">
                <el-card shadow="hover" class="feature-card" @click="$router.push('/match')">
                  <el-icon :size="40" color="#E6A23C"><Aim /></el-icon>
                  <h3>职位匹配</h3>
                  <p>根据简历智能推荐匹配的岗位</p>
                </el-card>
              </el-col>
            </el-row>
          </el-card>
        </el-col>
      </el-row>
    </main>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Document, MagicStick, Aim } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'

const router = useRouter()
const currentUser = ref(null)

onMounted(() => {
  currentUser.value = JSON.parse(localStorage.getItem('user') || 'null')
  if (!currentUser.value) {
    router.push('/login')
  }
})

function handleLogout() {
  localStorage.removeItem('user')
  ElMessage.success('已退出登录')
  router.push('/login')
}
</script>

<style scoped>
.home-container {
  min-height: 100vh;
  background-color: #f5f7fa;
}

.nav-bar {
  position: sticky;
  top: 0;
  z-index: 100;
}

.logo {
  font-size: 18px;
  font-weight: bold;
  color: #fff;
  padding: 0 20px;
  line-height: 56px;
}

.nav-right {
  margin-left: auto;
  padding-right: 20px;
  display: flex;
  align-items: center;
}

.main-content {
  padding: 30px 0;
}

.welcome-card h1 {
  color: #303133;
  font-size: 28px;
}

.welcome-card p {
  color: #606266;
  font-size: 15px;
  margin-top: 8px;
}

.feature-card {
  text-align: center;
  cursor: pointer;
  transition: transform 0.3s;
  padding: 30px 20px;
}

.feature-card:hover {
  transform: translateY(-4px);
}

.feature-card h3 {
  margin: 12px 0 8px;
  color: #303133;
}

.feature-card p {
  color: #909399;
  font-size: 13px;
  line-height: 1.5;
}
</style>
