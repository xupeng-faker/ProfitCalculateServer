<template>
  <el-container style="height: 100vh">
    <el-header style="display: flex; align-items: center; border-bottom: 1px solid #eee">
      <strong style="margin-right: 24px">报表测算平台</strong>
      <el-menu
        mode="horizontal"
        class="app-top-menu"
        :default-active="active"
        router
        style="border: none; flex: 1"
      >
        <el-menu-item index="/profit-web/tasks">任务管理</el-menu-item>
        <el-menu-item index="/profit-web/summary">评测结果</el-menu-item>
        <template v-if="session.admin">
          <el-menu-item index="/profit-web/costs">成本录入</el-menu-item>
        </template>
      </el-menu>

      <div style="display: flex; align-items: center; gap: 12px; padding-right: 8px">
        <span v-if="session.userId" style="font-size: 13px; color: #666">
          {{ session.userId }}
          <el-tag v-if="session.admin" type="danger" size="small" style="margin-left: 6px">管理员</el-tag>
        </span>
        <el-button
          v-if="session.admin"
          size="small"
          type="primary"
          plain
          @click="openAdminDialog"
        >
          管理员配置
        </el-button>
      </div>
    </el-header>
    <el-main>
      <router-view />
    </el-main>
  </el-container>

  <!-- 管理员配置弹窗 -->
  <el-dialog v-model="adminDialogVisible" title="管理员配置" width="520px" :close-on-click-modal="false">
    <div style="margin-bottom: 16px; display: flex; gap: 8px">
      <el-input
        v-model="newAdminId"
        placeholder="输入要添加的 userId"
        clearable
        @keyup.enter="addAdmin"
        style="flex: 1"
      />
      <el-button type="primary" :loading="addingAdmin" @click="addAdmin">添加</el-button>
    </div>

    <el-table :data="adminList" v-loading="loadingAdmins" border style="width: 100%">
      <el-table-column prop="userId" label="userId" />
      <el-table-column prop="createTime" label="添加时间" width="180" />
      <el-table-column label="操作" width="80" align="center">
        <template #default="{ row }">
          <el-button
            type="danger"
            size="small"
            text
            :disabled="row.userId === session.userId"
            @click="removeAdmin(row.userId)"
          >
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { loadSession, session } from './auth/session'
import client from './api/client'

interface AdminUser {
  userId: string
  createTime: string
}

const route = useRoute()
const active = computed(() => {
  const p = route.path
  if (p.startsWith('/tasks')) return '/tasks'
  if (p.startsWith('/summary')) return '/summary'
  if (p.startsWith('/costs')) return '/costs'
  return p
})

onMounted(() => {
  loadSession()
})

// 管理员弹窗
const adminDialogVisible = ref(false)
const adminList = ref<AdminUser[]>([])
const loadingAdmins = ref(false)
const newAdminId = ref('')
const addingAdmin = ref(false)

async function openAdminDialog() {
  adminDialogVisible.value = true
  await fetchAdmins()
}

async function fetchAdmins() {
  loadingAdmins.value = true
  try {
    const { data } = await client.get<AdminUser[]>('/admin/users')
    adminList.value = data
  } catch {
    ElMessage.error('获取管理员列表失败')
  } finally {
    loadingAdmins.value = false
  }
}

async function addAdmin() {
  const uid = newAdminId.value.trim()
  if (!uid) {
    ElMessage.warning('请输入 userId')
    return
  }
  addingAdmin.value = true
  try {
    await client.post('/admin/users', { userId: uid })
    newAdminId.value = ''
    ElMessage.success('添加成功')
    await fetchAdmins()
  } catch {
    ElMessage.error('添加失败')
  } finally {
    addingAdmin.value = false
  }
}

async function removeAdmin(userId: string) {
  try {
    await ElMessageBox.confirm(`确认删除管理员 "${userId}"？`, '提示', {
      confirmButtonText: '删除',
      cancelButtonText: '取消',
      type: 'warning',
    })
  } catch {
    return
  }
  try {
    await client.delete(`/admin/users/${encodeURIComponent(userId)}`)
    ElMessage.success('删除成功')
    await fetchAdmins()
  } catch {
    ElMessage.error('删除失败')
  }
}
</script>

<style scoped>
.app-top-menu :deep(.el-menu-item) {
  font-family: 'Microsoft YaHei', '微软雅黑', sans-serif;
  font-weight: 700;
  font-size: 15px;
}
</style>