import { ElMessageBox } from 'element-plus'

interface ConfirmOptions {
  title?: string
  confirmText?: string
  danger?: boolean
}

/**
 * 确定返回 true；取消或关闭返回 false。
 */
export async function confirmAction(
  message: string,
  options: ConfirmOptions = {},
): Promise<boolean> {
  try {
    await ElMessageBox.confirm(
      message,
      options.title ?? '操作确认',
      {
        confirmButtonText: options.confirmText ?? '确定',
        cancelButtonText: '取消',
        type: options.danger ? 'warning' : 'info',
        customClass: 'app-confirm',
        closeOnClickModal: false,
        closeOnPressEscape: true,
        distinguishCancelAndClose: true,
      },
    )

    return true
  } catch (action) {
    if (action === 'cancel' || action === 'close') {
      return false
    }

    throw action
  }
}
