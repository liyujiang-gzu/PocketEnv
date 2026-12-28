import { createSSRApp } from 'vue'
import './styles/site.css'
import DesktopPage from './pages/DesktopPage.vue'
import { initTheme } from './composables/useTheme'

initTheme()

createSSRApp(DesktopPage).mount('#app')
