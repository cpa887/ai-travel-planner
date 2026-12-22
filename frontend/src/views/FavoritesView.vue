<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'

import AppHeader from '../components/AppHeader.vue'
import PhotoCardBackground from '../components/PhotoCardBackground.vue'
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
  <main class="page favorites-page">
    <AppHeader />

    <div class="favorites-heading portal-banner">
      <div>
        <h1>我的收藏</h1>
        <p>把心动的风景留下，作为下一次出发的灵感。</p>
      </div>

      <RouterLink to="/" class="btn btn-accent">
        继续探索景点 →
      </RouterLink>
    </div>

    <div v-if="loading" class="favorites-state collection-state" role="status">
      正在加载收藏…
    </div>

    <div
      v-if="!loading && errorMessage"
      class="error-message"
      role="alert"
    >
      <p>{{ errorMessage }}</p>
      <button
        v-if="favorites.length === 0"
        type="button"
        class="btn btn-accent-secondary"
        @click="loadFavorites"
      >
        重新加载
      </button>
    </div>

    <div
      v-if="!loading && !errorMessage && favorites.length === 0"
      class="favorites-state collection-state"
    >
      <strong>把心动的风景留在这里</strong>
      <p>还没有收藏景点，去发现你的下一站吧。</p>
      <RouterLink to="/" class="btn btn-accent">
        探索景点 →
      </RouterLink>
    </div>

    <section
      v-if="!loading && favorites.length > 0"
      class="favorite-list"
    >
      <article
        v-for="favorite in favorites"
        :key="favorite.favoriteId"
        class="favorite-card photo-card"
      >
        <PhotoCardBackground :src="favorite.coverImageUrl" shade-side="right" />

        <div class="favorite-content">
          <span class="location-tag">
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
              class="btn btn-accent"
            >
              查看详情
            </RouterLink>

            <button
              type="button"
              class="btn btn-accent-secondary"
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
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-6);
}

.favorite-card {
  display: flex;
  min-width: 0;
  min-height: 260px;
  background: var(--color-photo-card-fallback);
}

.favorite-content {
  position: relative;
  z-index: 2;
  display: flex;
  flex: 0 1 auto;
  width: max-content;
  max-width: 100%;
  margin-left: auto;
  box-sizing: border-box;
  flex-direction: column;
  justify-content: flex-end;
  align-items: flex-end;
  text-align: right;
  gap: var(--space-2);
  min-width: 0;
  padding: var(--space-6);
  padding-top: var(--space-12);
  color: var(--color-photo-card-text);
  overflow-wrap: anywhere;
}

.favorite-content > .location-tag {
  align-self: flex-end;
  max-width: 100%;
  background: var(--color-photo-caption);
  color: var(--color-accent-text);
}

.favorite-content h2 {
  margin: 0;
  color: var(--color-photo-card-text);
  font-size: var(--font-size-subtitle);
  line-height: 1.4;
}

.favorite-content .unavailable {
  margin: 0;
  color: var(--color-photo-card-muted);
}

.favorite-content .actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-3);
  margin-top: 0;
}

/* 次要操作使用浅底，让两个按钮在照片上都容易辨认。 */
.favorite-content .btn-accent-secondary {
  background: var(--color-photo-caption);
  color: var(--color-accent-text);
}

.favorite-content .btn-accent-secondary:hover:not(:disabled) {
  background: var(--color-accent-soft);
}

@media (max-width: 1100px) {
  .favorite-list {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 600px) {
  .favorite-content {
    padding: var(--space-4);
    padding-top: var(--space-12);
  }
}

.favorites-page {
  width: min(
    calc(100% - var(--page-gutter) - var(--page-gutter)),
    var(--container-width)
  );
  padding-block: var(--space-8) var(--space-12);
}

.error-message {
  margin-bottom: var(--space-6);
}

.error-message p {
  margin: 0 0 var(--space-3);
}

</style>
