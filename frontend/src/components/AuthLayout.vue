<script setup lang="ts">
import { RouterLink } from 'vue-router'
</script>

<template>
  <main class="auth-layout">
    <section class="auth-story" aria-label="TRAVEL 旅行规划">
      <RouterLink class="auth-brand" to="/">
        <span aria-hidden="true">行</span>
        <strong>TRAVEL</strong>
      </RouterLink>

      <div class="story-copy">
        <p class="story-label">探索目的地 · AI 规划行程</p>
        <h2>把向往的远方，<br>变成下一段旅程。</h2>
        <p>收藏心动的风景，安排每日行程，让旅行从一个想法开始。</p>
      </div>

      <img
        src="/images/travel-hero.jpg"
        alt="群山与森林环绕的蓝绿色湖泊"
        width="1600"
        height="900"
      >
    </section>

    <div class="auth-content">
      <slot />
    </div>
  </main>
</template>

<style scoped>
.auth-layout {
  display: grid;
  grid-template-columns: 1.05fr 1fr;
  width: min(calc(100% - 2rem), 1100px);
  min-height: 640px;
  margin: clamp(1rem, 5vh, 4rem) auto;
  overflow: hidden;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-card);
  background: var(--color-surface);
  box-shadow: var(--shadow-raised);
}

.auth-story {
  position: relative;
  isolation: isolate;
  display: flex;
  flex-direction: column;
  min-width: 0;
  padding: clamp(1.5rem, 4vw, 3rem);
  overflow: hidden;
  background: var(--color-auth-fallback);
}

.auth-brand {
  display: inline-flex;
  align-items: center;
  align-self: flex-start;
  gap: var(--space-3);
  color: var(--color-text);
  text-decoration: none;
  letter-spacing: 0.12em;
}

.auth-brand > span {
  display: grid;
  place-items: center;
  width: 40px;
  height: 40px;
  border-radius: var(--radius-control);
  background: var(--color-accent);
  color: var(--color-surface);
  font-size: var(--font-size-subtitle);
  font-weight: 600;
}

.auth-brand:focus-visible {
  outline: 2px solid var(--color-accent);
  outline-offset: 4px;
}

/* 品牌在顶部，旅行介绍靠底部，中间展示风景。 */
.story-copy {
  margin: auto 0 0;
  padding-top: var(--space-8);
}

.story-label {
  color: var(--color-accent);
  font-size: var(--font-size-xs);
  font-weight: 600;
}

.story-copy h2 {
  margin: var(--space-3) 0;
  color: var(--color-text);
  font-size: clamp(1.5rem, 3vw, 2rem);
  line-height: 1.5;
}

.story-copy p {
  margin: 0;
  line-height: 1.8;
}

.story-copy > p:last-child {
  color: var(--color-text-secondary);
  font-size: var(--font-size-small);
}

/* 风景铺满左侧，使用深色遮罩承载白色文字。 */
.auth-story img {
  position: absolute;
  inset: 0;
  z-index: -2;
  display: block;
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: center;
}

.auth-story::before {
  content: '';
  position: absolute;
  inset: 0;
  z-index: -1;
  background: var(--background-auth-overlay);
  pointer-events: none;
}

/* 覆盖原来的深色文字，保持照片上各层文字清楚可读。 */
.auth-story .auth-brand,
.auth-story .story-copy h2 {
  color: var(--color-text-on-photo);
}

.auth-story .story-label,
.auth-story .story-copy > p:last-child {
  color: var(--color-text-on-photo-secondary);
}

.auth-story .auth-brand:focus-visible {
  outline-color: var(--color-text-on-photo);
}

.auth-content {
  display: flex;
  align-items: center;
  min-width: 0;
  padding: clamp(1.5rem, 4vw, 3rem);
}

/* 小屏压缩品牌区，让用户尽快看到登录或注册表单。 */
@media (max-width: 760px) {
  .auth-layout {
    grid-template-columns: minmax(0, 1fr);
    min-height: auto;
  }

  .auth-story {
    min-height: 220px;
    padding: var(--space-6);
  }

  .story-copy {
    margin: var(--space-6) 0 0;
  }

  .story-copy h2 {
    font-size: var(--font-size-subtitle);
  }
}
</style>