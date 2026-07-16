import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { resolve } from 'path'

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': resolve(__dirname, 'src')
    }
  },
  server: {
    port: 5173,
    proxy: {
      '/api': {                               // 1. 看到以 /api 开头的请求
        target: 'http://localhost:8080',      // 2. 转发到后端
        changeOrigin: true,
        rewrite: (path) => path.replace(/^\/api/, '')
                                              // 3. 把 /api 删掉
      }
    }
  }
})
