import { onUnmounted, ref } from 'vue'

/**
 * 管理自动消失的提示，每个页面拥有独立状态。
 * 请在组件 setup 中调用。
 */
export function useTimedMessage(duration = 2000) {
  const message = ref('')
  let timer: ReturnType<typeof setTimeout> | undefined
  let disposed = false

  function clear() {
    if (timer !== undefined) {
      clearTimeout(timer)
      timer = undefined
    }

    message.value = ''
  }

  function show(text: string) {
    // 页面卸载后，忽略迟到的异步操作提示。
    if (disposed) return

    // 新提示重新计时，避免被上一条提示的定时器提前清除。
    clear()
    message.value = text
    timer = setTimeout(clear, duration)
  }

  onUnmounted(() => {
    disposed = true
    clear()
  })

  return { message, show }
}
