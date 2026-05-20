import { createRouter, createWebHistory } from 'vue-router'
import TaskManageView from '../views/TaskManageView.vue'
import SummaryView from '../views/SummaryView.vue'
import CostView from '../views/CostView.vue'
import PreviewView from '../views/PreviewView.vue'
import { loadSession } from '../auth/session'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', redirect: '/tasks' },
    { path: '/tasks', name: 'tasks', component: TaskManageView },
    {
      path: '/tasks/:taskId/preview',
      name: 'preview',
      component: PreviewView,
      props: true,
      meta: { requiresAdmin: true },
    },
    { path: '/summary', name: 'summary', component: SummaryView, meta: { requiresAdmin: true } },
    { path: '/costs', name: 'costs', component: CostView, meta: { requiresAdmin: true } },
  ],
})

router.beforeEach(async (to) => {
  if (to.meta.requiresAdmin) {
    const sess = await loadSession()
    if (!sess.admin) {
      return { name: 'tasks' }
    }
  }
})

export default router
