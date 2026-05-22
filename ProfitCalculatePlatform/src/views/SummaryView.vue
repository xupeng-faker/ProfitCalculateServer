<template>
  <div class="summary-page">
    <div class="summary-page__toolbar">
      <span class="summary-page__toolbar-label">选择任务</span>
      <el-select
          v-model="taskId"
          placeholder="全部任务"
          filterable
          clearable
          class="summary-page__task-select"
          @change="onTaskChange"
      >
        <el-option v-for="t in tasks" :key="t.taskId" :label="`${t.taskName} (${t.taskStatus})`" :value="t.taskId" />
      </el-select>
      <el-button-group>
        <el-button type="primary" :disabled="!taskId" @click="exportXlsx">导出</el-button>
        <el-button @click="exportAllXlsx">导出全部</el-button>
      </el-button-group>
      <el-button v-if="session.admin" @click="openThresholdDialog">阈值配置</el-button>
    </div>

  <!-- 阈值配置弹窗（仅管理员可见） -->
  <el-dialog v-model="thresholdDialogVisible" title="制毛阈值配置" width="420px" :close-on-click-modal="false">
    <el-form label-width="160px" style="padding: 8px 0">
      <el-form-item label="硬件PSP制毛阈值">
        <el-input-number
            v-model="editPspThreshold"
            :precision="4"
            :step="0.01"
            :min="-1"
            :max="1"
            style="width: 180px"
        />
        <span style="margin-left: 8px; color: #909399; font-size: 12px">（小数，如 0.05 代表 5%）</span>
      </el-form-item>
      <el-form-item label="硬件标准口径制毛阈值">
        <el-input-number
            v-model="editStandardThreshold"
            :precision="4"
            :step="0.01"
            :min="-1"
            :max="1"
            style="width: 180px"
        />
        <span style="margin-left: 8px; color: #909399; font-size: 12px">（小数，如 0.05 代表 5%）</span>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="thresholdDialogVisible = false">取消</el-button>
      <el-button type="primary" :loading="savingThreshold" @click="saveThresholds">保存</el-button>
    </template>
  </el-dialog>

    <div class="summary-page__table-wrap">
      <el-tabs v-model="activeTab" @tab-change="onTabChange" class="summary-page__tabs">
        <el-tab-pane label="全部" name="all" />
        <el-tab-pane label="中国区" name="china" />
        <el-tab-pane label="海外区" name="overseas" />
      </el-tabs>

      <div class="summary-page__table-x">
        <el-table
            :data="items"
            border
            stripe
            class="summary-table"
            v-loading="loading"
            :style="summaryTableLayoutStyle"
            :header-cell-style="headerCellStyle"
            empty-text="暂无评测数据"
        >
          <template v-for="c in summaryColumns" :key="c.prop">
            <!-- 核算结果列：slot 渲染 通过/不通过 标签 -->
            <el-table-column
                v-if="c.isResult"
                :prop="c.prop"
                :label="c.label"
                :width="c.width"
                :min-width="c.minWidth"
                :fixed="c.fixed"
                align="center"
            >
              <template #default="{ row }">
                <template v-if="getResultLabel(row, c) === '-'">-</template>
                <el-tag
                    v-else
                    :type="getResultLabel(row, c) === '通过' ? 'success' : 'danger'"
                    size="small"
                    disable-transitions
                >{{ getResultLabel(row, c) }}</el-tag>
              </template>
            </el-table-column>
            <!-- 百分比列：用 formatter -->
            <el-table-column
                v-else-if="c.isPercent"
                :prop="c.prop"
                :label="c.label"
                :width="c.width"
                :min-width="c.minWidth"
                :fixed="c.fixed"
                :show-overflow-tooltip="c.showOverflow ?? false"
                :formatter="percentFormatter"
            />
            <el-table-column
                v-else-if="c.isAmount"
                :prop="c.prop"
                :label="c.label"
                :width="c.width"
                :min-width="c.minWidth"
                :fixed="c.fixed"
                :show-overflow-tooltip="c.showOverflow ?? false"
                :formatter="amountFormatter"
            />
            <!-- 普通列 -->
            <el-table-column
                v-else
                :prop="c.prop"
                :label="c.label"
                :width="c.width"
                :min-width="c.minWidth"
                :fixed="c.fixed"
                :show-overflow-tooltip="c.showOverflow ?? false"
            />
          </template>
        </el-table>
      </div>
      <div class="summary-page__pager">
        <el-pagination
            layout="prev, pager, next, total"
            :total="total"
            :page-size="pageSize"
            v-model:current-page="page"
            @current-change="load"
        />
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import type { CSSProperties } from 'vue'
import client from '../api/client'
import { session, loadSession } from '../auth/session'

interface TaskRow {
  taskId: string
  taskName: string
  taskStatus: string
}

interface SummaryRowItem {
  taskId?: string | null
  taskName?: string | null
  orderId?: string | null
  area?: string | null
  representativeOffice?: string | null
  country?: string | null
  accounts?: string | null
  project?: string | null
  poId?: string | null
  productDomain?: string | null
  grossProfit?: number | null
  incomeMonth?: string | null
  hwPspGrossProfit?: number | null
  hwStandardGrossProfit?: number | null
  beforeTotalPrice?: number | null
  afterTotalPrice?: number | null
  totalPriceIncrease?: number | null
  priceIncreaseRate?: number | null
  softwareHistoryPrice?: number | null
  softwarePrice?: number | null
  softwarePriceIncreaseRate?: number | null
}

interface SummaryRowDisplay extends SummaryRowItem {
  currencyUnit?: string
}

type SummaryColKey = keyof SummaryRowDisplay
type ThresholdType = 'psp' | 'standard'

interface SummaryColDef {
  prop: string
  label: string
  width?: number
  minWidth?: number
  fixed?: 'left'
  showOverflow?: boolean
  isPercent?: boolean
  isAmount?: boolean
  isResult?: boolean
  resultDataProp?: SummaryColKey
  resultThresholdType?: ThresholdType
}

// ★ 列顺序：货币单位插在产品领域后，销毛（改名软件销毛）移到最后，涨幅/制毛均标记 isPercent
const baseSummaryColumns: SummaryColDef[] = [
  { prop: 'orderId',                  label: '合同号',          width: 140, fixed: 'left' },
  { prop: 'area',                     label: '区域',            width: 100 },
  { prop: 'representativeOffice',     label: '代表处',          width: 110 },
  { prop: 'country',                  label: '国家',            width: 100 },
  { prop: 'accounts',                 label: '客户群',          width: 100 },
  { prop: 'project',                  label: '项目',            minWidth: 120, showOverflow: true },
  { prop: 'poId',                     label: 'PO号',            width: 120 },
  { prop: 'productDomain',            label: '产品领域',        width: 120 },
  { prop: 'currencyUnit',             label: '货币单位',        width: 100 },
  { prop: 'incomeMonth',              label: '收入确定时间',    width: 140 },
  { prop: 'hwPspGrossProfit',         label: '硬件PSP制毛',       width: 120, isPercent: true },
  { prop: '_hwPspResult',             label: 'PSP核算结果',       width: 120, isResult: true, resultDataProp: 'hwPspGrossProfit',      resultThresholdType: 'psp' },
  { prop: 'hwStandardGrossProfit',    label: '硬件标准口径制毛',  width: 150, isPercent: true },
  { prop: '_hwStandardResult',        label: '标准口径核算结果',  width: 140, isResult: true, resultDataProp: 'hwStandardGrossProfit', resultThresholdType: 'standard' },
  { prop: 'beforeTotalPrice',      label: '提价前总价格', width: 120, isAmount: true },
  { prop: 'afterTotalPrice',       label: '提价后总价格', width: 120, isAmount: true },
  { prop: 'totalPriceIncrease',    label: '价格上涨',     width: 100, isAmount: true },
  { prop: 'priceIncreaseRate',        label: '价格涨幅',        width: 110, isPercent: true },
  { prop: 'softwareHistoryPrice',  label: '软件历史价格', width: 120, isAmount: true },
  { prop: 'softwarePrice',         label: '本次软件价格', width: 120, isAmount: true },
  { prop: 'softwarePriceIncreaseRate',label: '软件价格变化',    width: 120, isPercent: true },
  { prop: 'grossProfit',              label: '软件销毛',        width: 110, isPercent: true },  // ★ 改名+移到最后
]

const summaryColumns = computed((): SummaryColDef[] => {
  if (!taskId.value) {
    return [
      { prop: 'taskName', label: '任务名称', minWidth: 160, fixed: 'left', showOverflow: true },
      { prop: 'taskId',   label: '任务ID',   width: 220,   fixed: 'left', showOverflow: true },
      ...baseSummaryColumns.map((c) => (c.prop === 'orderId' ? { ...c, fixed: undefined } : c)),
    ]
  }
  return baseSummaryColumns
})

const summaryTablePixelWidth = computed(() =>
    summaryColumns.value.reduce((acc: number, c: SummaryColDef) => acc + (c.width ?? c.minWidth ?? 0), 0),
)

const summaryTableLayoutStyle = computed(() => ({
  width: '100%',
  minWidth: `${summaryTablePixelWidth.value}px`,
}))

const headerCellStyle = (): CSSProperties => ({
  background: '#b3d7f2',
  color: '#0f2744',
  fontWeight: '600',
})

// ★ 百分比 formatter：小数 × 100 保留两位，加 %；null/空显示 -
function percentFormatter(_row: SummaryRowDisplay, _col: unknown, cellValue: unknown): string {
  if (cellValue === null || cellValue === undefined || cellValue === '') return '-'
  const num = Number(cellValue)
  if (isNaN(num)) return String(cellValue)
  return (num * 100).toFixed(2) + '%'
}

function amountFormatter(_row: SummaryRowDisplay, _col: unknown, cellValue: unknown): string {
  if (cellValue === null || cellValue === undefined || cellValue === '') return '-'
  const num = Number(cellValue)
  if (isNaN(num)) return String(cellValue)
  return num.toLocaleString('en-US', )
}

// ---- 阈值 ----
const pspThreshold      = ref(0)
const standardThreshold = ref(0)

// 弹窗编辑中间值（避免未保存的输入影响列渲染）
const thresholdDialogVisible = ref(false)
const editPspThreshold      = ref(0)
const editStandardThreshold = ref(0)
const savingThreshold       = ref(false)

async function loadThresholds() {
  try {
    const { data } = await client.get<{ hwPspThreshold: number; hwStandardThreshold: number }>('/config/thresholds')
    pspThreshold.value      = data.hwPspThreshold      ?? 0
    standardThreshold.value = data.hwStandardThreshold ?? 0
  } catch {
    // 加载失败时保持默认值 0，不影响主体功能
  }
}

function openThresholdDialog() {
  editPspThreshold.value      = pspThreshold.value
  editStandardThreshold.value = standardThreshold.value
  thresholdDialogVisible.value = true
}

async function saveThresholds() {
  savingThreshold.value = true
  try {
    await client.put('/config/thresholds', {
      hwPspThreshold:      editPspThreshold.value,
      hwStandardThreshold: editStandardThreshold.value,
    })
    pspThreshold.value      = editPspThreshold.value
    standardThreshold.value = editStandardThreshold.value
    thresholdDialogVisible.value = false
    ElMessage.success('阈值保存成功')
  } catch {
    ElMessage.error('阈值保存失败')
  } finally {
    savingThreshold.value = false
  }
}

function getResultLabel(row: SummaryRowDisplay, col: SummaryColDef): string {
  const value = col.resultDataProp != null ? row[col.resultDataProp] : undefined
  if (value === null || value === undefined) return '-'
  const threshold = col.resultThresholdType === 'psp' ? pspThreshold.value : standardThreshold.value
  return Number(value) >= threshold ? '通过' : '不通过'
}

// ---- 任务 / 分页 ----
const tasks     = ref<TaskRow[]>([])
const taskId    = ref('')
const items     = ref<SummaryRowDisplay[]>([])
const total     = ref(0)
const page      = ref(1)
const pageSize  = 20
const loading   = ref(false)
const activeTab = ref<'all' | 'china' | 'overseas'>('all')

function isChinaRegion(row: SummaryRowItem): boolean {
  if (row.area === '中国区') return true
  const country = row.country ?? ''
  return ['香港', '澳门', '台湾', '中国香港', '中国澳门', '中国台湾'].some(kw => country.includes(kw))
}

function injectCurrencyUnit(rows: SummaryRowItem[]): SummaryRowDisplay[] {
  return rows.map((row) => ({
    ...row,
    currencyUnit: isChinaRegion(row) ? '人民币' : '美元',
  }))
}

function tabToAreaFilter(): string | null {
  if (activeTab.value === 'china') return 'china'
  if (activeTab.value === 'overseas') return 'overseas'
  return null
}

async function loadTasks() {
  const { data } = await client.get<TaskRow[]>('/tasks')
  tasks.value = data ?? []
}

function onTaskChange() {
  page.value = 1
  load()
}

function onTabChange() {
  page.value = 1
  load()
}

async function load() {
  loading.value = true
  try {
    const areaFilter = tabToAreaFilter()
    const params: Record<string, unknown> = {
      page: page.value - 1,
      size: pageSize,
      ...(areaFilter ? { areaFilter } : {}),
    }
    if (!taskId.value) {
      const { data } = await client.get<{ total: number; items: SummaryRowItem[] }>('/summary', { params })
      total.value = data.total
      items.value = injectCurrencyUnit(data.items ?? [])
    } else {
      const { data } = await client.get<{ total: number; items: SummaryRowItem[] }>(
          `/tasks/${taskId.value}/summary`, { params },
      )
      total.value = data.total
      items.value = injectCurrencyUnit(data.items ?? [])
    }
  } catch {
    ElMessage.error('加载评测结果失败')
  } finally {
    loading.value = false
  }
}

async function exportXlsx() {
  if (!taskId.value) return
  const res = await client.get(`/tasks/${taskId.value}/summary/export`, { responseType: 'blob' })
  const url = window.URL.createObjectURL(new Blob([res.data]))
  const a = document.createElement('a')
  a.href = url
  a.download = `summary-${taskId.value}.xlsx`
  a.click()
  window.URL.revokeObjectURL(url)
  ElMessage.success('已开始下载')
}

async function exportAllXlsx() {
  const res = await client.get('/summary/export', { responseType: 'blob' })
  const url = window.URL.createObjectURL(new Blob([res.data]))
  const a = document.createElement('a')
  a.href = url
  a.download = 'summary-all.xlsx'
  a.click()
  window.URL.revokeObjectURL(url)
  ElMessage.success('已开始下载')
}

onMounted(async () => {
  await loadSession()
  await Promise.all([loadTasks(), loadThresholds()])
  await load()
})
</script>

<style scoped>
.summary-page {
  margin: calc(-1 * var(--el-main-padding, 20px));
  padding: var(--el-main-padding, 20px);
  min-height: calc(100vh - 60px);
  box-sizing: border-box;
  background: #f0f2f5;
}
.summary-page__toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  margin-bottom: 16px;
}
.summary-page__toolbar-label {
  font-size: 14px;
  color: #303133;
}
.summary-page__task-select {
  width: min(360px, 100%);
  flex: 1 1 200px;
}
.summary-page__table-wrap {
  width: 100%;
  box-sizing: border-box;
  padding: 0 12px 8px;
  background: #ffffff;
  border-radius: 10px;
  border: 1px solid #e4e7ed;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.06);
}
.summary-page__tabs {
  margin-bottom: 12px;
}
.summary-page__tabs :deep(.el-tabs__header) {
  margin-bottom: 0;
}
.summary-page__table-x {
  width: 100%;
  max-width: 100%;
  overflow-x: auto;
}
.summary-table {
  --el-table-border-color: #dcdfe6;
  --el-table-header-bg-color: #b3d7f2;
}
.summary-table :deep(.el-table__body-wrapper .el-table__body tr) {
  background-color: #ffffff;
}
.summary-table :deep(.el-table__body-wrapper .el-table__row--striped td) {
  background-color: #fafcff !important;
}
.summary-page__pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
  padding-top: 4px;
}
</style>