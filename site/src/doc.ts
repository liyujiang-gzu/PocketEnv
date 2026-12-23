import { createApp } from 'vue'
import './styles/doc.css'
import DocApp from './DocApp.vue'
import { initTheme } from './composables/useTheme'

initTheme()

createApp(DocApp).mount('#app')
