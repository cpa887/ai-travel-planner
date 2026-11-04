<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import {
  getFavoriteList,
  removeFavorite,
  type FavoriteScenicSpot,
} from '../api/favorites'
import { getApiErrorMessage } from '../utils/apiError'

const favorites = ref<FavoriteScenicSpot[]>([])
const loading = ref(true)
const removingId = ref<number | null>(null)
const errorMessage = ref('')

/**
 * 加载当前用户的景点收藏。
 */
async function loadFavorites() {
  loading.value = true
  errorMessage.value = ''

  try {
    const response = await getFavoriteList()
    favorites.value = response.data
  } catch (error: unknown) {
    errorMessage.value = getApiErrorMessage(
      error,
      '收藏列表加载失败，请稍后重试。',
    )
  } finally {
    loading.value = false
  }
}

/**
 * 取消收藏。
 */
async function cancelFavorite(favorite: FavoriteScenicSpot) {
  removingId.value = favorite.scenicSpotId
  errorMessage.value = ''

  try {
    await removeFavorite(favorite.scenicSpotId)

    favorites.value = favorites.value.filter(
      (item) =>
        item.scenicSpotId !== favorite.scenicSpotId,
    )
  } catch (error: unknown) {
    errorMessage.value = getApiErrorMessage(
      error,
      '取消收藏失败，请稍后重试。',
    )
  } finally {
    removingId.value = null
  }
}

onMounted(loadFavorites)
</script>

<template>
  <main class="page page--narrow">
    <div class="page-header">
      <RouterLink to="/" class="btn btn-primary back-button">
        返回
      </RouterLink>

      <h1>我的收藏</h1>
    </div>

    <p v-if="loading">
      正在加载收藏...
    </p>

    <p
      v-else-if="errorMessage"
      class="error"
    >
      {{ errorMessage }}
    </p>

    <p
      v-else-if="favorites.length === 0"
      class="empty"
    >
      你还没有收藏任何景点。
    </p>

    <section
      v-else
      class="favorite-list"
    >
      <article
        v-for="favorite in favorites"
        :key="favorite.favoriteId"
        class="favorite-card"
      >
        <img
          v-if="favorite.coverImageUrl"
          :src="favorite.coverImageUrl"
          :alt="favorite.name"
          class="cover-image"
        >

        <div class="favorite-content">
          <span class="city">
            {{ favorite.city }}
          </span>

          <h2>{{ favorite.name }}</h2>

          <p
            v-if="!favorite.available"
            class="unavailable"
          >
            已下架，不可查看
          </p>

          <div class="actions">
            <RouterLink
              v-if="favorite.available"
              :to="{
                name: 'scenic-spot-detail',
                params: {
                  id: favorite.scenicSpotId,
                },
              }"
              class="btn btn-primary"
            >
              查看详情
            </RouterLink>

            <button
              type="button"
              class="btn btn-primary"
              :disabled="
                removingId === favorite.scenicSpotId
              "
              @click="cancelFavorite(favorite)"
            >
              {{
                removingId === favorite.scenicSpotId
                  ? '处理中...'
                  : '取消收藏'
              }}
            </button>
          </div>
        </div>
      </article>
    </section>
  </main>
</template>

<style scoped>
.favorite-list {
  display: grid;
  gap: 1rem;
}

.favorite-card {
  display: flex;
  gap: 1rem;
  padding: 1rem;
  border: 1px solid var(--color-border);
  border-radius: 1rem;
  background: #fff;
}

.cover-image {
  width: 180px;
  height: 120px;
  object-fit: cover;
  border-radius: 0.75rem;
}

.favorite-content {
  flex: 1;
}

.city {
  color: var(--color-primary);
  font-weight: 500;
}

.favorite-content h2 {
  margin: 0.4rem 0;
  font-size: var(--font-size-subtitle);
}

.unavailable {
  color: var(--color-danger);
}

.actions {
  display: flex;
  gap: 0.75rem;
  align-items: center;
}

.empty {
  margin-top: 2rem;
  color: var(--color-text-muted);
}
</style>