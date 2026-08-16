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
  // ★ 生产构建：输出到后端 Spring Boot 的 static 目录
  // 这样后端启动后直接托管前端，不用单独起 Nginx/Vite
  build: {
    outDir: resolve(__dirname, '../resources/static'),
    emptyOutDir: true,
    assetsDir: 'assets'
  },
  server: {
    port: 5173,
    host: '0.0.0.0', // 开发模式也允许局域网访问
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
        // ★★★ 关键修复：彻底禁用代理对 SSE 的缓冲 ★★★
        configure: (proxy) => {
          // 拦截代理响应：SSE 流必须实时转发，禁止任何层缓冲
          proxy.on('proxyRes', (proxyRes, req, res) => {
            const ct = proxyRes.headers['content-type'] || ''
            if (ct.includes('text/event-stream')) {
              // ★★ 告诉所有中间件/反向代理不要缓存这条响应 ★★
              proxyRes.headers['cache-control'] = 'no-cache, no-store, must-revalidate'
              proxyRes.headers['pragma'] = 'no-cache'
              proxyRes.headers['connection'] = 'keep-alive'
              proxyRes.headers['x-accel-buffering'] = 'no'  // nginx
              proxyRes.headers['proxy-buffering'] = 'off'    // 通用代理

              // ★★ 同时在面向浏览器的响应上也写这些头 ★★
              res.setHeader('Content-Type', 'text/event-stream; charset=utf-8')
              res.setHeader('Cache-Control', 'no-cache, no-store, must-revalidate')
              res.setHeader('Connection', 'keep-alive')
              res.setHeader('X-Accel-Buffering', 'no')

              console.log('[Vite-Proxy] SSE 响应头已注入 → 实时转发模式')
            }
          })
        }
      }
    }
  }
})
