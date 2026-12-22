<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRouter } from 'vue-router'

import AppHeader from '../components/AppHeader.vue'
import {
  useAuthStore,
  type ChangePasswordForm,
  type ProfileForm,
} from '../stores/auth'
import http from '../api/http'
import MessageToast from '../components/MessageToast.vue'
import { useTimedMessage } from '../composables/useTimedMessage'
import { getApiErrorMessage } from '../utils/apiError'

const authStore = useAuthStore()
const router = useRouter()
type ProfilePanel = 'profile' | 'avatar' | 'security'

// 切换展示区域，表单中的未保存内容继续保留。
const activePanel = ref<ProfilePanel>('profile')

const panelTitles: Record<ProfilePanel, string> = {
  profile: '个人资料',
  avatar: '修改头像',
  security: '账户安全',
}

const profileMenu: { key: ProfilePanel; label: string }[] = [
  { key: 'profile', label: '个人资料' },
  { key: 'avatar', label: '修改头像' },
  { key: 'security', label: '账户安全' },
]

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
// 图片加载失败时使用文字头像；选择新图片后可重新展示。
const failedAvatarUrl = ref('')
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

</script>

<template>
  <main class="profile-page">
    <AppHeader logout-to="/" />

    <header class="profile-heading portal-banner">
      <div>
        <h1>个人中心</h1>
        <p>管理头像、个人资料与账户安全。</p>
      </div>
    </header>

    <section v-if="authStore.user" class="profile-card">

      <div class="avatar-section">
        <div class="avatar-frame">
          <img
            v-if="displayedAvatar && failedAvatarUrl !== displayedAvatar"
            :src="displayedAvatar"
            alt="用户头像"
            class="avatar-preview"
            @error="failedAvatarUrl = displayedAvatar"
          >

          <div
            v-else
            class="avatar-placeholder"
          >
            {{ (authStore.user.nickname?.trim() || authStore.user.username || '旅').slice(0, 1) }}
          </div>
        </div>

        <div class="avatar-content">
          <strong>
            {{ authStore.user.nickname?.trim() || authStore.user.username }}
          </strong>

          <nav class="profile-menu" aria-label="个人中心功能">
            <button
              v-for="item in profileMenu"
              :key="item.key"
              type="button"
              :class="{ 'is-active': activePanel === item.key }"
              :aria-pressed="activePanel === item.key"
              @click="activePanel = item.key"
            >
              {{ item.label }}
            </button>
          </nav>
        </div>
      </div>
    <div class="profile-details">
      <div class="profile-section-heading">
          <h2>{{ panelTitles[activePanel] }}</h2>
          <p v-if="activePanel === 'profile'">
            用户名不可修改，其他资料修改后请保存。
          </p>
          <p v-else-if="activePanel === 'security'">
            使用旧密码验证身份后，设置新的登录密码。
          </p>
        </div>

        <form
          v-show="activePanel === 'profile'"
          class="profile-form"
          @submit.prevent="saveProfile"
        >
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
            class="btn btn-accent"
            :disabled="savingProfile"
          >
            {{ savingProfile ? '保存中...' : '保存个人资料' }}
          </button>
        </div>
      </form>
        <div v-show="activePanel === 'avatar'" class="avatar-editor">
          <p>选择图片后，可在左侧预览，确认后点击上传。</p>

          <div class="avatar-actions">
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
              class="btn btn-accent"
              :disabled="uploadingAvatar || !selectedAvatar"
              @click="uploadAvatar"
            >
              {{ uploadingAvatar ? '上传中...' : '上传头像' }}
            </button>

            <span class="avatar-file-name">
              {{ selectedAvatar ? selectedAvatar.name : '未选择文件' }}
            </span>
          </div>

          <p>支持 JPG、PNG、WEBP，文件不超过 2MB。</p>
        </div>
        <form
          v-show="activePanel === 'security'"
          class="password-form"
          @submit.prevent="changePassword"
        >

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
              class="btn btn-accent-secondary"
              :disabled="changingPassword"
            >
              {{ changingPassword ? '修改中...' : '修改密码' }}
            </button>
          </div>
        </form>
     </div>

      <MessageToast :message="message" variant="primary" />

      <MessageToast :message="errorMessage" variant="danger" />
    </section>

    <p v-else>正在加载用户信息...</p>
  </main>
</template>

<style scoped>
.profile-page {
  width: min(
    calc(100% - var(--page-gutter) - var(--page-gutter)),
    var(--container-width)
  );
  margin: 0 auto;
  padding-block: var(--space-8) var(--space-12);
  color: var(--color-text);
}

.profile-page > .profile-heading,
.profile-page > .profile-card {
  max-width: var(--container-width);
  margin-inline: auto;
  box-sizing: border-box;
}

/* 外层只负责分栏，卡片外观分别交给左右区域。 */
.profile-card {
  display: grid;
  grid-template-columns: 240px minmax(0, 1fr);
  align-items: start;
  gap: var(--space-6);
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
  flex-wrap: wrap;
  gap: var(--space-6);
  margin-bottom: var(--space-8);
  padding: var(--space-6);
  border: 1px solid var(--color-accent-border);
  border-radius: var(--radius-card);
  background: var(--color-accent-soft);
}

.avatar-frame {
  flex: 0 0 auto;
}

.avatar-preview,
.avatar-placeholder {
  width: 88px;
  height: 88px;
  border: 4px solid var(--color-surface);
  border-radius: 50%;
}

.avatar-preview {
  display: block;
  object-fit: cover;
  background: var(--color-surface);
}

.avatar-placeholder {
  display: grid;
  place-items: center;
  background: var(--color-accent);
  color: var(--color-surface);
  font-size: var(--font-size-title);
  font-weight: 600;
}

.avatar-content {
  display: grid;
  flex: 1 1 240px;
  min-width: 0;
  gap: var(--space-3);
  overflow-wrap: anywhere;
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

/* 选图为准备操作，上传为主操作。 */
.avatar-file-button {
  position: relative;
  display: inline-flex;
  gap: 0;
  border-color: var(--color-accent-border-strong);
  background: var(--color-surface);
  color: var(--color-accent-active);
  font-size: var(--font-size-body);
  font-weight: 600;
}

.avatar-file-button:hover {
  border-color: var(--color-accent);
  background: var(--color-accent-soft);
}

.avatar-file-button:active {
  border-color: var(--color-accent-active);
  background: var(--color-accent-border);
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
  outline: 2px solid var(--color-accent);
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

.security-section {
  padding-top: 1.25rem;
  border-top: 1px solid var(--color-border);
}

.security-section > summary {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 1rem;
  padding: 0.5rem 0;
  color: var(--color-text);
  list-style: none;
  cursor: pointer;
}

.security-section > summary::-webkit-details-marker {
  display: none;
}

.security-section > summary h2 {
  margin: 0;
  font-size: var(--font-size-subtitle);
}

.security-section > summary::after {
  content: '修改密码 ＋';
  color: var(--color-accent);
  font-size: var(--font-size-small);
  font-weight: 500;
}

.security-section[open] > summary::after {
  content: '收起 −';
}

.security-section > summary:focus-visible {
  outline: 2px solid var(--color-accent);
  outline-offset: 4px;
}

.security-section .password-form {
  margin-top: 1.25rem;
  padding-top: 0;
  border-top: 0;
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
  background: var(--color-control-background);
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
  border-color: var(--color-accent);
  box-shadow: 0 0 0 3px var(--color-accent-ring);
}

input:disabled {
  background: var(--color-surface-soft);
  color: var(--color-text-muted);
}

.form-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: var(--space-3);
  grid-column: 1 / -1;
  margin-top: var(--space-2);
}

@media (min-width: 700px) {
  .profile-form {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  /* 邮箱和简介独占一行，用户名与昵称并排。 */
  .profile-form > label:nth-of-type(3),
  .profile-form > label:nth-of-type(4) {
    grid-column: 1 / -1;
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

.profile-section-heading {
  margin-bottom: var(--space-6);
}

.profile-section-heading h2 {
  margin: 0 0 var(--space-2);
}

.profile-section-heading p {
  margin: 0;
  color: var(--color-text-muted);
  font-size: var(--font-size-small);
  line-height: 1.7;
}

/* 左侧账号区域与右侧资料区域分别呈现。 */
.profile-card > .avatar-section,
.profile-details {
  min-width: 0;
  padding: var(--space-6);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-card);
  background: var(--color-surface);
  box-shadow: var(--shadow-card);
}

/* 头像区纵向排列，避免上传操作挤占资料区域。 */
.profile-card > .avatar-section {
  flex-direction: column;
  align-items: center;
  flex-wrap: nowrap;
  margin-bottom: 0;
  text-align: center;
}

.profile-card .avatar-content {
  flex: initial;
  width: 100%;
}

.profile-card .avatar-actions {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
}

.profile-card .avatar-actions .btn {
  width: 100%;
}

.profile-card .avatar-content small {
  line-height: 1.7;
}

/* 窄屏按阅读顺序排列，避免两栏挤压输入框。 */
@media (max-width: 900px) {
  .profile-card {
    grid-template-columns: minmax(0, 1fr);
  }
}

/* 左侧功能菜单。 */
.profile-menu {
  display: grid;
  gap: var(--space-2);
  margin-top: var(--space-4);
}

.profile-menu button {
  padding: var(--space-3) var(--space-4);
  border: 0;
  border-radius: var(--radius-control);
  background: transparent;
  color: var(--color-text-secondary);
  font: inherit;
  text-align: left;
  cursor: pointer;
}

.profile-menu button:hover {
  background: var(--color-accent-soft);
}

.profile-menu button.is-active {
  background: var(--color-accent);
  color: var(--color-on-primary);
  font-weight: 600;
}

.profile-menu button:focus-visible {
  outline: 2px solid var(--color-accent);
  outline-offset: 2px;
}

/* 右侧内容保持适度宽度，菜单切换时保留基本高度。 */
.profile-details {
  min-height: 440px;
}

.profile-details > .profile-form,
.profile-details > .password-form,
.profile-details > .avatar-editor {
  max-width: 640px;
}

/* 头像上传在右侧横向排列，不沿用左侧的整行按钮。 */
.profile-details .avatar-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
}

.profile-details .avatar-actions .btn {
  width: auto;
}

.avatar-editor > p {
  color: var(--color-text-muted);
  font-size: var(--font-size-small);
  line-height: 1.7;
}

/* 密码按填写顺序纵向排列，避免输入框过宽。 */
.profile-details > .password-form {
  grid-template-columns: minmax(0, 1fr);
  max-width: 440px;
}

.password-form > .form-actions {
  justify-content: flex-start;
}
</style>