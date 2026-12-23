import { createApp } from 'vue'
import './styles/site.css'
import App from './App.vue'
import { initTheme } from './composables/useTheme'

// 模块加载即初始化主题，避免浅色页面先闪一帧深色（原 theme.js 在 head 同步执行）。
initTheme()

createApp(App).mount('#app')
