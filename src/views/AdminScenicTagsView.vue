<script setup lang="ts">
import { RouterLink } from 'vue-router'
import AdminEntityManager from '../components/AdminEntityManager.vue'

// 标签管理复用公共的列表与表单流程。
const entityConfig = {
  apiPath: '/api/admin/scenic-tags',
  entityName: '标签',
  listTitle: '标签列表',
  searchPlaceholder: '输入标签名称',
  searchLabel: '搜索标签名称',
  emptyText: '暂无标签。',
  noMatchText: '没有找到匹配的标签。',
  nameLabel: '标签名称',
  descriptionLabel: '标签描述',
  createTitle: '新增标签',
  editTitle: '编辑标签',
  saveButtonText: '保存标签',
  deleteTitle: '删除标签',
  deleteMessage: (name: string) =>
    `确定要删除标签“${name}”吗？删除后无法恢复。`,
  createSuccess: '标签新增成功',
  updateSuccess: '标签修改成功',
  deleteSuccess: '标签删除成功',
  nameRequired: '标签名称不能为空',
  saveError: '标签保存失败',
  deleteError: '标签删除失败',
  duplicateError: '标签名称已存在',
  inUseError: '该标签仍被景点使用，不能删除',
}
</script>

<template>
  <main class="page admin-page">
    <nav class="page-navigation">
      <RouterLink to="/">
        景点首页
      </RouterLink>

      <RouterLink to="/admin/scenic-spots">
        景点管理
      </RouterLink>

      <RouterLink to="/admin/scenic-categories">
        分类管理
      </RouterLink>
    </nav>

    <h1>景点标签管理</h1>

    <AdminEntityManager :config="entityConfig" />
  </main>
</template>
