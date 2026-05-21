import { createRouter, createWebHistory } from 'vue-router'
import TaskManageView from '../views/TaskManageView.vue'
import SummaryView from '../views/SummaryView.vue'
import CostView from '../views/CostView.vue'
import PreviewView from '../views/PreviewView.vue'
import { loadSession } from '../auth/session'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/profit-web', redirect: '/profit-web/tasks' },
    { path: '/profit-web/tasks', name: 'tasks', component: TaskManageView },
    { path: '/profit-web/tasks/:taskId/preview', name: 'preview', component: PreviewView, props: true, },
    { path: '/profit-web/summary', name: 'summary', component: SummaryView, },
    { path: '/profit-web/costs', name: 'costs', component: CostView, meta: { requiresAdmin: true }, },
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