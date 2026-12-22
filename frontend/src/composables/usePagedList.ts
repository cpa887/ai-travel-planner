import { ref } from 'vue'

import type { PageResponse } from '../types/pagination'
import { getApiErrorMessage } from '../utils/apiError'

/**
 * 分页列表的通用状态与加载逻辑。
 * 包含 requestId 守卫、删除后回退最后一页、翻页与修改每页数量。
 * 筛选条件由各页面持有，fetcher 被调用时读取已提交的条件。
 */
export function usePagedList<T>(
  fetcher: (
    page: number,
    pageSize: number,
  ) => Promise<PageResponse<T>>,
  errorText: string,
) {
  const records = ref<T[]>([])
  const page = ref(1)
  // 与 PaginationBar 下拉框的默认选项保持一致。
  const pageSize = ref(8)
  const total = ref(0)
  const pages = ref(0)
  const loading = ref(false)
  const errorMessage = ref('')
  let requestId = 0

  /** 加载当前页，旧请求的响应不会覆盖新结果。 */
  async function load() {
    const currentRequestId = ++requestId
    const requestedPage = page.value

    loading.value = true
    errorMessage.value = ''

    try {
      const data = await fetcher(requestedPage, pageSize.value)

      // 只处理最新请求，旧响应不覆盖当前页面。
      if (currentRequestId !== requestId) return

      const lastPage = Math.max(1, data.pages)

      // 删除后当前页可能已不存在，回退到最后一页重新加载。
      if (requestedPage > lastPage) {
        page.value = lastPage
        await load()
        return
      }

      records.value = data.records
      page.value = data.page
      pageSize.value = data.pageSize
      total.value = data.total
      pages.value = data.pages
    } catch (error: unknown) {
      // 保留旧请求保护，忽略过期请求的错误。
      if (currentRequestId !== requestId) return

      errorMessage.value = getApiErrorMessage(error, errorText)
    } finally {
      // 旧请求结束时，不能关闭新请求的加载状态。
      if (currentRequestId === requestId) {
        loading.value = false
      }
    }
  }

  /** 切换页码。 */
  function changePage(targetPage: number) {
    if (
      targetPage < 1
      || targetPage > pages.value
      || targetPage === page.value
      || loading.value
    ) {
      return
    }

    page.value = targetPage
    void load()
  }

  /** 修改每页数量时只重置页码，沿用已提交的筛选条件。 */
  function changePageSize() {
    page.value = 1
    void load()
  }

  return {
    records,
    page,
    pageSize,
    total,
    pages,
    loading,
    errorMessage,
    load,
    changePage,
    changePageSize,
  }
}
