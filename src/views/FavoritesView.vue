<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { ElImage } from 'element-plus'
import AppHeader from '../components/AppHeader.vue'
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

    <div class="favorites-heading">
      <div>
        <h1>我的收藏</h1>
        <p>把心动的风景留下，作为下一次出发的灵感。</p>
      </div>

      <RouterLink to="/" class="btn btn-accent-secondary">
        继续探索景点 →
      </RouterLink>
    </div>

     <div v-if="loading" class="favorites-state" role="status">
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
      class="favorites-state"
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
        class="favorite-card"
      >
        <ElImage
          class="cover-image"
          :src="favorite.coverImageUrl || ''"
          :alt="favorite.name"
          fit="cover"
          loading="lazy"
        >
          <template #placeholder>
            <div class="cover-placeholder" role="status">
              图片加载中…
            </div>
          </template>

          <template #error>
            <div class="cover-placeholder">
              <strong>风景，待你亲自发现</strong>
              <span>暂无可展示的景点图片</span>
            </div>
          </template>
        </ElImage>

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
  grid-template-columns: repeat(auto-fill, minmax(min(100%, 260px), 1fr));
  gap: var(--space-6);
}

.favorite-card {
  display: flex;
  flex-direction: column;
  min-width: 0;
  overflow: hidden;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-card);
  background: var(--color-surface);
  box-shadow: var(--shadow-card);
  transition: border-color 0.18s, box-shadow 0.18s;
}

.favorite-card:hover,
.favorite-card:focus-within {
  border-color: var(--color-accent-border-strong);
  box-shadow: var(--shadow-raised);
}

.cover-image {
  display: block;
  width: 100%;
  aspect-ratio: 16 / 10;
  object-fit: cover;
}

.favorite-content {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: var(--space-3);
  min-width: 0;
  padding: var(--space-6);
  overflow-wrap: anywhere;
}

.favorite-content .actions {
  flex-wrap: wrap;
  margin-top: auto;
  padding-top: var(--space-2);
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

.favorites-page {
  width: min(
    calc(100% - var(--page-gutter) - var(--page-gutter)),
    var(--container-width)
  );
  padding-block: var(--space-8) var(--space-12);
}

.favorites-heading {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-4);
  margin-bottom: var(--space-6);
}

.favorites-heading h1 {
  margin: 0 0 var(--space-2);
  color: var(--color-text);
  font-size: var(--font-size-title);
  line-height: 1.3;
}

.favorites-heading p {
  margin: 0;
  color: var(--color-text-secondary);
  font-size: var(--font-size-small);
  line-height: 1.7;
}

.cover-placeholder {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: var(--space-2);
  width: 100%;
  height: 100%;
  padding: var(--space-4);
  background: var(--color-accent-soft);
  color: var(--color-accent-text-muted);
  font-size: var(--font-size-xs);
  text-align: center;
}

.cover-placeholder strong {
  color: var(--color-accent-text);
  font-size: var(--font-size-small);
  font-weight: 600;
}

.favorites-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: var(--space-4);
  min-height: 260px;
  padding: var(--space-8) var(--space-4);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-card);
  background: var(--color-surface);
  color: var(--color-text-secondary);
  text-align: center;
}

.favorites-state strong {
  color: var(--color-text);
  font-size: var(--font-size-subtitle);
  font-weight: 600;
}

.favorites-state p {
  margin: 0;
  line-height: 1.7;
}

.error-message {
  margin-bottom: var(--space-6);
}

.error-message p {
  margin: 0 0 var(--space-3);
}
</style>