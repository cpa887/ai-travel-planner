<template>
  <RouterView v-slot="{ Component, route }">
    <!--
      路径变化时重新创建页面，避免共用编辑组件时残留上一份表单。
      仅改变查询参数不会重建页面，例如聊天恢复后清除对话定位参数。
    -->
    <component :is="Component" :key="route.path" />
  </RouterView>
</template>
