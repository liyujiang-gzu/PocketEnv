import { createSSRApp } from 'vue'
import './styles/site.css'
import ProPage from './pages/ProPage.vue'
import { initTheme } from './composables/useTheme'

// 专业版独立页面：与首页共用主题/语言偏好，客户端 hydration 接管交互。
initTheme()

createSSRApp(ProPage).mount('#app')
