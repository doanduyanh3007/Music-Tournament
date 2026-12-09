import { createApp } from 'vue'
import { createPinia } from 'pinia'
import 'bootstrap/dist/css/bootstrap-grid.min.css'
import 'bootstrap/dist/css/bootstrap-utilities.min.css'
import App from './App.vue'
import './style.css'
import './experience.css'

const app = createApp(App)
app.use(createPinia())
app.mount('#app')
