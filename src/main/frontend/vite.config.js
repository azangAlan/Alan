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
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
        rewrite: (path) => path.replace(/^\/api/, ''),
        // ★★★ 关键修复：彻底禁用代理对 SSE 的缓冲 ★★★
        configure: (proxy) => {
          // 拦截代理响应：SSE 流必须实时转发，禁止任何层缓冲
          proxy.on('proxyRes', (proxyRes, req, res) => {
            const ct = proxyRes.headers['content-type'] || ''
            if (ct.includes('text/event-stream') || (req.url && req.url.includes('/chat/stream'))) {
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
