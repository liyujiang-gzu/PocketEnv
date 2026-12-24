import { createSSRApp } from 'vue'
import './styles/doc.css'
import PrivacyDoc from './pages/PrivacyDoc.vue'
import { initTheme } from './composables/useTheme'

initTheme()

createSSRApp(PrivacyDoc).mount('#app')
