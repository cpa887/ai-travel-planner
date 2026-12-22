import { createApp } from 'vue'
import { createPinia } from 'pinia'

import App from './App.vue'
import router from './router'
import { useAuthStore } from './stores/auth'
import { setUnauthorizedHandler } from './api/http'

import 'element-plus/dist/index.css'
import './index.css'

const app = createApp(App)

const pinia = createPinia()
app.use(pinia)

// 在路由开始加载页面前注册，确保首次请求的 401 也能清理登录状态。
const authStore = useAuthStore(pinia)
setUnauthorizedHandler(() => {
  authStore.logout()
})

app.use(router)

app.mount('#root')