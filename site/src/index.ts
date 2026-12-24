import { createSSRApp } from 'vue'
import './styles/site.css'
import HomePage from './pages/HomePage.vue'
import { initTheme } from './composables/useTheme'

// 客户端模块加载即初始化主题（原 theme.js 在 head 同步执行的等价物，避免浅色先闪深色）。
initTheme()

// createSSRApp + mount：对 SSG 预渲染的静态正文做客户端 hydration，Vue 接管交互。
createSSRApp(HomePage).mount('#app')
