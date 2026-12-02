<script setup lang="ts">
import { ElImage } from 'element-plus'

withDefaults(defineProps<{ src?: string | null; shadeSide?: 'left' | 'right' }>(), {
  shadeSide: 'left',
})
</script>

<template>
  <!-- 装饰背景：页面内容已提供名称，避免重复朗读。 -->
  <div
    class="photo-card-background"
    :class="{ 'photo-card-background--shade-right': shadeSide === 'right' }"
    aria-hidden="true"
  >
    <ElImage :src="src || ''" alt="" fit="cover" loading="lazy">
      <template #placeholder><span class="photo-card-background__fallback" /></template>
      <template #error><span class="photo-card-background__fallback" /></template>
    </ElImage>
  </div>
</template>

<style scoped>
.photo-card-background {
  position: absolute;
  inset: 0;
  z-index: 0;
  overflow: hidden;
  border-radius: inherit;
  pointer-events: none;
  background: var(--color-photo-card-fallback);
}

.photo-card-background .el-image,
.photo-card-background__fallback {
  display: block;
  width: 100%;
  height: 100%;
}

.photo-card-background::after {
  content: '';
  position: absolute;
  inset: 0;
  background: var(--background-photo-card-overlay);
}

/* 收藏页：遮罩集中在右侧，左侧更多地保留原图。 */
.photo-card-background--shade-right::after {
  left: 30%;
  opacity: 0.75;
  transform: scaleX(-1);
}
</style>
