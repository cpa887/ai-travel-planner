/**
 * 景点、分类、标签相关接口类型。
 * 列表、详情、选项和提交表单结构不同，分别保留独立类型，不强行合并。
 */

/**
 * 景点分类。
 * 管理端分类列表和景点详情内嵌的完整结构。
 */
export interface ScenicCategory {
  id: number
  name: string
  description: string | null
}

/**
 * 分类选项。
 * 下拉和筛选只依赖 id 和 name，作为完整分类结构的投影。
 */
export type ScenicCategoryOption = Pick<ScenicCategory, 'id' | 'name'>

/**
 * 景点标签。
 * 管理端标签列表和景点详情内嵌的完整结构。
 */
export interface ScenicTag {
  id: number
  name: string
  description: string | null
}

/**
 * 标签选项。
 * 多选和筛选只依赖 id 和 name，作为完整标签结构的投影。
 */
export type ScenicTagOption = Pick<ScenicTag, 'id' | 'name'>

/**
 * 管理端景点列表项。
 */
export interface AdminScenicSpot {
  id: number
  name: string
  city: string
  description: string | null
  detail: string | null
  address: string | null
  openingHours: string | null
  suggestedMinutes: number | null
  coverImageUrl: string | null
  status: 'ON_SALE' | 'OFF_SALE'
  viewCount: number
}

/**
 * 首页公开景点列表项。
 */
export interface ScenicSpotSummary {
  id: number
  name: string
  city: string
  description: string | null
  coverImageUrl: string | null
}

/**
 * 景点搜索选项。
 */
export interface ScenicSpotOption {
  id: number
  name: string
  city: string
}

/**
 * 公开景点详情。
 */
export interface ScenicSpotDetail {
  id: number
  name: string
  city: string
  description: string | null
  detail: string | null
  address: string | null
  openingHours: string | null
  suggestedMinutes: number | null
  coverImageUrl: string | null
  status: string
  viewCount: number
  createdAt: string
  updatedAt: string
  category: ScenicCategory | null
  tags: ScenicTag[]
}

/**
 * 新增和编辑景点的表单结构。
 */
export interface ScenicSpotForm {
  name: string
  city: string
  description: string
  detail: string
  address: string
  openingHours: string
  suggestedMinutes: number | null
  coverImageUrl: string
  // 一个景点只能选择一个分类
  categoryId: number | null
  // 一个景点可以选择多个标签
  tagIds: number[]
}

/**
 * 新增和编辑分类的表单结构。
 */
export interface ScenicCategoryForm {
  name: string
  description: string
}

/**
 * 新增和编辑标签的表单结构。
 */
export interface ScenicTagForm {
  name: string
  description: string
}
