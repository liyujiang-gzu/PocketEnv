import { createSSRApp } from 'vue'
import './styles/site.css'
import ComparePage from './pages/ComparePage.vue'
import { initTheme } from './composables/useTheme'

// 对比独立页面：与首页/专业版共用主题/语言偏好，客户端 hydration 接管交互。
initTheme()

createSSRApp(ComparePage).mount('#app')
