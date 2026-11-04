<script setup lang="ts">
import { RouterLink } from 'vue-router'
import AdminEntityManager from '../components/AdminEntityManager.vue'

// 分类管理复用公共的列表与表单流程。
const entityConfig = {
  apiPath: '/api/admin/scenic-categories',
  entityName: '分类',
  listTitle: '分类列表',
  searchPlaceholder: '输入分类名称',
  searchLabel: '搜索分类名称',
  emptyText: '暂无分类。',
  noMatchText: '没有找到匹配的分类。',
  nameLabel: '分类名称',
  descriptionLabel: '分类描述',
  createTitle: '新增分类',
  editTitle: '编辑分类',
  saveButtonText: '保存分类',
  deleteTitle: '删除分类',
  deleteMessage: (name: string) =>
    `确定要删除分类“${name}”吗？删除后无法恢复。`,
  createSuccess: '分类新增成功',
  updateSuccess: '分类修改成功',
  deleteSuccess: '分类删除成功',
  nameRequired: '分类名称不能为空',
  saveError: '分类保存失败',
  deleteError: '分类删除失败',
  duplicateError: '分类名称已存在，或分类正在被景点使用',
  inUseError: '该分类仍被景点使用，不能删除',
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

      <RouterLink to="/admin/scenic-tags">
        标签管理
      </RouterLink>
    </nav>

    <h1>景点分类管理</h1>

    <AdminEntityManager :config="entityConfig" />
  </main>
</template>
