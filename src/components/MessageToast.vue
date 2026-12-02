<script setup lang="ts">
import { computed } from 'vue'

const props = withDefaults(
  defineProps<{
    /** 提示文案，为空时不渲染。 */
    message: string
    /** 外观：primary 蓝底白字（默认），success 绿底白字，danger 红底白字。 */
    variant?: 'primary' | 'success' | 'danger'
  }>(),
  {
    variant: 'primary',
  },
)

// 错误提示用 alert，其余保持 status。
const role = computed(() =>
  props.variant === 'danger' ? 'alert' : 'status',
)
</script>

<template>
  <Transition name="toast">
    <div
      v-if="message"
      class="success-toast"
      :class="`success-toast--${variant}`"
      :role="role"
    >
      {{ message }}
    </div>
  </Transition>
</template>

<style scoped>
.success-toast {
  position: fixed;
  top: 50%;
  left: 50%;
  z-index: 1000;
  transform: translate(-50%, -50%);
}

.success-toast--primary {
  max-width: calc(100vw - 2rem);
  box-sizing: border-box;
  padding: 0.85rem 1.5rem;
  border-radius: 0.6rem;
  background: var(--color-primary);
  color: var(--color-on-primary);
  text-align: center;
  box-shadow: var(--shadow-toast);
  pointer-events: none;
}

.success-toast--success {
  z-index: 10;
  padding: 1rem 1.5rem;
  border-radius: 0.8rem;
  background: var(--color-success);
  box-shadow: 0 16px 40px var(--color-success-shadow-strong);
  color: var(--color-on-success);
  font-weight: 700;
}

.success-toast--danger {
  min-width: 220px;
  padding: 1rem 1.5rem;
  border-radius: 0.85rem;
  background: var(--color-danger);
  box-shadow: 0 18px 45px var(--color-danger-shadow-strong);
  color: var(--color-on-danger);
  font-size: var(--font-size-body);
  font-weight: 700;
  text-align: center;
}

.toast-enter-active,
.toast-leave-active {
  transition:
    opacity 0.25s ease,
    transform 0.25s ease;
}

.toast-enter-from,
.toast-leave-to {
  opacity: 0;
  transform: translate(-50%, -44%);
}

.success-toast--primary.toast-enter-from,
.success-toast--primary.toast-leave-to {
  transform: translate(-50%, calc(-50% - 10px));
}
</style>
