<script setup lang="ts">
import AdminLayout from '../components/AdminLayout.vue'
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
  <AdminLayout title="标签管理">
    <div class="admin-page admin-page--compact">
      <header class="admin-page-intro">
        <h1>景点标签管理</h1>
        <p>维护景点特色标签，便于按兴趣和出游需求筛选目的地。</p>
      </header>
      <AdminEntityManager :config="entityConfig" />
    </div>
  </AdminLayout>
</template>

