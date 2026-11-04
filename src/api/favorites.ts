import http from './http'

/**
 * 收藏列表中的景点信息。
 */
export interface FavoriteScenicSpot {
  favoriteId: number
  scenicSpotId: number
  name: string
  city: string
  coverImageUrl: string | null
  scenicSpotStatus: string
  available: boolean
  createdAt: string
}

/**
 * 收藏景点。
 */
export function addFavorite(scenicSpotId: number) {
  return http.post(`/api/favorites/scenic-spots/${scenicSpotId}`)
}

/**
 * 取消收藏景点。
 */
export function removeFavorite(scenicSpotId: number) {
  return http.delete(`/api/favorites/scenic-spots/${scenicSpotId}`)
}

/**
 * 查询当前用户是否收藏某个景点。
 */
export function getFavoriteStatus(scenicSpotId: number) {
  return http.get<{ favorite: boolean }>(
    `/api/favorites/scenic-spots/${scenicSpotId}/status`,
  )
}

/**
 * 查询当前用户的景点收藏列表。
 */
export function getFavoriteList() {
  return http.get<FavoriteScenicSpot[]>(
    '/api/favorites/scenic-spots',
  )
}