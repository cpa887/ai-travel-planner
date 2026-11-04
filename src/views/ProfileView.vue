<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import {
  type ChangePasswordForm,
  type ProfileForm,
  useAuthStore,
} from '../stores/auth'
import http from '../api/http'
import MessageToast from '../components/MessageToast.vue'
import { useTimedMessage } from '../composables/useTimedMessage'
import { getApiErrorMessage } from '../utils/apiError'

const authStore = useAuthStore()
const router = useRouter()

const profileForm = ref<ProfileForm>({
  nickname: '',
  email: '',
  bio: '',
})

const passwordForm = ref<ChangePasswordForm>({
  oldPassword: '',
  newPassword: '',
  confirmPassword: '',
})

const selectedAvatar = ref<File | null>(null)
const avatarPreview = ref<string | null>(null)
const savingProfile = ref(false)
const uploadingAvatar = ref(false)
const changingPassword = ref(false)

// 新提示重新计时，离开页面时自动清理。
const { message, show: showMessage } = useTimedMessage(2000)
// 错误提示与成功提示共用 Toast，展示时间稍长便于阅读。
const { message: errorMessage, show: showError } = useTimedMessage(3000)

const displayedAvatar = computed(() => {
  return avatarPreview.value || authStore.user?.avatarUrl || ''
})

onMounted(() => {
  // 路由已完成身份恢复，这里只填充表单，不重复请求用户信息。
  const user = authStore.user
  if (!user) return

  profileForm.value = {
    nickname: user.nickname,
    email: user.email ?? '',
    bio: user.bio ?? '',
  }
})

onUnmounted(() => {
  // 离开页面时释放尚未上传的本地预览资源。
  clearAvatarPreview()
})

function clearMessages() {
  message.value = ''
  errorMessage.value = ''
}

async function saveProfile() {
  clearMessages()
  savingProfile.value = true

  try {
    await authStore.updateProfile(profileForm.value)
    showMessage('个人资料修改成功')
  } catch (error: unknown) {
    showError(getApiErrorMessage(
      error,
      '个人资料修改失败，请检查输入',
    ))
  } finally {
    savingProfile.value = false
  }
}

/**
 * 释放本地预览资源，不删除服务器上的头像。
 */
function clearAvatarPreview() {
  if (avatarPreview.value) {
    URL.revokeObjectURL(avatarPreview.value)
    avatarPreview.value = null
  }
}

function selectAvatar(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]

  if (!file) {
    return
  }

  // 替换图片前，释放上一张图片的本地预览资源。
  clearAvatarPreview()
  selectedAvatar.value = file
  avatarPreview.value = URL.createObjectURL(file)
}

async function uploadAvatar() {
  if (!selectedAvatar.value) {
    showError('请先选择头像文件')
    return
  }

  clearMessages()
  uploadingAvatar.value = true

  try {
    const formData = new FormData()
    formData.append('file', selectedAvatar.value)

    const response = await http.post(
      '/api/users/me/avatar',
      formData,
      {
        headers: {
          'Content-Type': 'multipart/form-data',
        },
      },
    )

    authStore.user = response.data
    localStorage.setItem(
      'travel_user',
      JSON.stringify(response.data),
    )

    selectedAvatar.value = null
    clearAvatarPreview()
    showMessage('头像上传成功')
  } catch (error: unknown) {
    showError(getApiErrorMessage(
      error,
      '头像上传失败，请稍后重试。',
    ))
  } finally {
    uploadingAvatar.value = false
  }
}

async function changePassword() {
  clearMessages()
  changingPassword.value = true

  try {
    await authStore.changePassword(passwordForm.value)

    authStore.logout()
    await router.push('/login')
  } catch (error: unknown) {
    showError(getApiErrorMessage(
      error,
      '密码修改失败，请检查旧密码和新密码',
    ))
  } finally {
    changingPassword.value = false
  }
}

function handleLogout() {
  authStore.logout()
  router.push('/')
}
</script>

<template>
  <main class="profile-page">
    <nav class="navigation">
      <RouterLink to="/" class="btn btn-primary">返回</RouterLink>

      <button
        type="button"
        class="link-button"
        @click="handleLogout"
      >
        退出登录
      </button>
    </nav>

    <section v-if="authStore.user" class="profile-card">
      <span class="eyebrow">TRAVEL · 个人中心</span>
      <h1>个人中心</h1>

      <div class="avatar-section">
        <div class="avatar-frame">
          <img
            v-if="displayedAvatar"
            :src="displayedAvatar"
            alt="用户头像"
            class="avatar-preview"
          >

          <div
            v-else
            class="avatar-placeholder"
          >
            {{ authStore.user.nickname.slice(0, 1) }}
          </div>
        </div>

        <div class="avatar-content">
          <strong>用户头像</strong>

          <div class="avatar-actions">
            <!-- 隐藏原生文件选择框，用自定义按钮样式触发。 -->
            <label class="btn avatar-file-button">
              选择图片
              <input
                class="avatar-file-input"
                type="file"
                accept="image/jpeg,image/png,image/webp"
                @change="selectAvatar"
              >
            </label>

            <button
              type="button"
              class="btn btn-primary"
              :disabled="uploadingAvatar || !selectedAvatar"
              @click="uploadAvatar"
            >
              {{ uploadingAvatar ? '上传中...' : '上传头像' }}
            </button>

            <!-- 选择状态提示：未选或已选文件名。 -->
            <span class="avatar-file-name">
              {{ selectedAvatar ? selectedAvatar.name : '未选择文件' }}
            </span>
          </div>

          <small>支持 JPG、PNG、WEBP，文件不超过 2MB</small>
        </div>
      </div>

      <form class="profile-form" @submit.prevent="saveProfile">
        <label>
          用户名
          <input
            :value="authStore.user.username"
            type="text"
            disabled
          >
        </label>

        <label>
          昵称
          <input
            v-model="profileForm.nickname"
            type="text"
            maxlength="50"
            required
          >
        </label>

        <label>
          邮箱
          <input
            v-model="profileForm.email"
            type="email"
            maxlength="255"
          >
        </label>

        <label>
          个人简介
          <textarea
            v-model="profileForm.bio"
            maxlength="1000"
            rows="4"
          />
        </label>

        <div class="form-actions">
          <button
            type="submit"
            class="btn btn-primary"
            :disabled="savingProfile"
          >
            {{ savingProfile ? '保存中...' : '保存个人资料' }}
          </button>
        </div>
      </form>

      <form
        class="password-form"
        @submit.prevent="changePassword"
      >
        <h2>修改密码</h2>

        <label>
          旧密码
          <input
            v-model="passwordForm.oldPassword"
            type="password"
            required
          >
        </label>

        <label>
          新密码
          <input
            v-model="passwordForm.newPassword"
            type="password"
            minlength="6"
            required
          >
        </label>

        <label>
          确认新密码
          <input
            v-model="passwordForm.confirmPassword"
            type="password"
            minlength="6"
            required
          >
        </label>

        <div class="form-actions">
          <button
            type="submit"
            class="btn btn-primary"
            :disabled="changingPassword"
          >
            {{ changingPassword ? '修改中...' : '修改密码' }}
          </button>
        </div>
      </form>

      <MessageToast :message="message" variant="primary" />

      <MessageToast :message="errorMessage" variant="danger" />
    </section>

    <p v-else>正在加载用户信息...</p>
  </main>
</template>

<style scoped>
.profile-page {
  width: min(100% - 2rem, 880px);
  margin: 0 auto;
  padding: 2rem 0 4rem;
  color: var(--color-text);
}

.navigation {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 1.5rem;
}

/* 退出按钮：交互反馈与首页一致，颜色保留个人中心的蓝色 */
.link-button {
  padding: 0;
  border: 0;
  background: transparent;
  color: var(--color-primary);
  font: inherit;
  /* 放在 font 后，避免字重被重置。 */
  font-weight: 600;
  text-decoration: none;
  cursor: pointer;
}

.link-button:hover,
.link-button:focus-visible {
  text-decoration: underline;
}

.profile-card {
  padding: clamp(1.5rem, 4vw, 3rem);
  border: 1px solid var(--color-border);
  border-radius: 1.5rem;
  background:
    linear-gradient(145deg, #ffffff 0%, #f7fbff 100%);
  box-shadow: 0 18px 45px var(--color-primary-shadow-strong);
}

.eyebrow {
  color: var(--color-primary);
  font-size: var(--font-size-xs);
  font-weight: 700;
  letter-spacing: 0.16em;
}

h1 {
  margin: 0.5rem 0 2rem;
  color: var(--color-text);
  font-size: var(--font-size-display);
}

h2 {
  margin: 0 0 1rem;
  color: var(--color-text);
  font-size: var(--font-size-subtitle);
}

.avatar-section {
  display: flex;
  align-items: center;
  gap: 1.5rem;
  margin-bottom: 2rem;
  padding: 1.25rem;
  border: 1px solid var(--color-border);
  border-radius: 1rem;
  background: var(--color-primary-soft);
}

.avatar-frame {
  flex: 0 0 auto;
}

.avatar-preview,
.avatar-placeholder {
  width: 96px;
  height: 96px;
  border-radius: 50%;
}

.avatar-preview {
  display: block;
  object-fit: cover;
  border: 4px solid var(--color-primary-soft-hover);
  background: #fff;
}

.avatar-placeholder {
  display: grid;
  place-items: center;
  border: 4px solid var(--color-primary-soft-hover);
  background: linear-gradient(
    135deg,
    var(--color-primary),
    var(--color-primary-active)
  );
  color: #fff;
  font-size: 2.2rem;
  font-weight: 700;
}

.avatar-content {
  display: grid;
  flex: 1;
  gap: 0.7rem;
}

.avatar-content strong {
  color: var(--color-text);
  font-size: var(--font-size-body);
}

.avatar-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.75rem;
}

/* 中蓝底白字：白字清晰可读，又比右侧深蓝的「上传头像」浅一档，有层次感。 */
.avatar-file-button {
  position: relative;
  display: inline-flex;
  gap: 0;
  border-color: var(--color-primary-hover);
  background: var(--color-primary-hover);
  color: #fff;
  font-size: var(--font-size-body);
  font-weight: 600;
}

.avatar-file-button:hover {
  border-color: var(--color-primary);
  background: var(--color-primary);
}

.avatar-file-button:active {
  border-color: var(--color-primary-active);
  background: var(--color-primary-active);
}

/* 视觉上隐藏原生文件选择框，但保留键盘聚焦能力。 */
.avatar-file-input {
  position: absolute;
  width: 1px;
  height: 1px;
  margin: -1px;
  padding: 0;
  border: 0;
  overflow: hidden;
  clip: rect(0 0 0 0);
  white-space: nowrap;
}

/* 仅键盘聚焦时高亮按钮；鼠标点击已由弹出的文件选择框提供反馈，不再显示描边。 */
.avatar-file-button:has(.avatar-file-input:focus-visible) {
  outline: 2px solid var(--color-primary);
  outline-offset: 3px;
}

.avatar-file-name {
  max-width: 220px;
  overflow: hidden;
  color: var(--color-text-muted);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.avatar-content small {
  color: var(--color-text-muted);
}

.profile-form,
.password-form {
  display: grid;
  gap: 1rem;
}

.profile-form {
  margin-bottom: 2rem;
}

.password-form {
  margin-top: 2rem;
  padding-top: 2rem;
  border-top: 1px solid var(--color-border);
}

label {
  display: grid;
  gap: 0.45rem;
  color: var(--color-text-secondary);
  font-size: var(--font-size-small);
  font-weight: 500;
}

input,
textarea {
  width: 100%;
  box-sizing: border-box;
  padding: 0.75rem 0.85rem;
  border: 1px solid var(--color-border-strong);
  border-radius: 0.65rem;
  outline: none;
  background: #fff;
  color: var(--color-text);
  font: inherit;
  transition: border-color 0.2s, box-shadow 0.2s;
}

textarea {
  resize: vertical;
}

input:focus,
textarea:focus {
  outline: none;
  border-color: var(--color-primary);
  box-shadow: 0 0 0 3px var(--color-primary-ring);
}

input:disabled {
  background: var(--color-primary-soft);
  color: var(--color-text-muted);
}

.form-actions {
  display: flex;
  justify-content: center;
  grid-column: 1 / -1;
  margin-top: 0.25rem;
}

/* 确认新密码单独占一行，文字居中显示 */
.password-form label:nth-child(4) {
  text-align: center;
}

@media (min-width: 700px) {
  .profile-form,
  .password-form {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .profile-form label:nth-child(1),
  .profile-form label:nth-child(4),
  .password-form h2 {
    grid-column: 1 / -1;
  }

  /* 确认新密码整项居中，输入框宽度与上方两列保持一致 */
  .password-form label:nth-child(4) {
    grid-column: 1 / -1;
    width: calc(50% - 0.5rem);
    justify-self: center;
  }
}

@media (max-width: 600px) {
  .avatar-section {
    align-items: flex-start;
  }

  .avatar-actions {
    align-items: stretch;
    flex-direction: column;
  }

  .avatar-actions button,
  .avatar-file-button {
    width: 100%;
  }
}
</style>