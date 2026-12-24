import { createSSRApp } from 'vue'
import './styles/doc.css'
import AgreementDoc from './pages/AgreementDoc.vue'
import { initTheme } from './composables/useTheme'

initTheme()

createSSRApp(AgreementDoc).mount('#app')
