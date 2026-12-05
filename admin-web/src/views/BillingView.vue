<script setup>
import { computed, nextTick, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import html2pdf from 'html2pdf.js'
import http from '@/api/http'
import AppConfirmDialog from '@/components/AppConfirmDialog.vue'
import CustomerSuggestField from '@/components/CustomerSuggestField.vue'
import PersonAvatar from '@/components/PersonAvatar.vue'
import TablePager from '@/components/TablePager.vue'
import VisitEntryModal from '@/components/VisitEntryModal.vue'
import { useCustomersStore } from '@/stores/customers'
import { useHelpersStore } from '@/stores/helpers'
import { apiErrorMessage } from '@/utils/apiError'
import { moneyRangeError } from '@/utils/money'
import { productAllowsEmpty } from '@/utils/productEmpty'

const customersStore = useCustomersStore()
const helpersStore = useHelpersStore()

const GST_RATE = 0.05 // packaged drinking water HSN 2201 · 5%
const HSN_CODE = '2201'

const route = useRoute()
const q = ref('')
const selected = ref(null)
const ledger = ref(null)
const bill = ref(null)
const products = ref([])
const error = ref('')

/** Live customer from store so avatar/name updates after edit elsewhere. */
const displayCustomer = computed(() => {
  if (!selected.value?.id) return selected.value
  const live = customersStore.byId(selected.value.id)
  if (!live) return selected.value
  return { ...selected.value, ...live }
})

const helpers = computed(() => helpersStore.list)
const showAdd = ref(false)
const editingVisitId = ref(null)
/** When editing, prior due shown in modal excludes this visit's balance. */
const editPriorDue = ref(null)
const showBillPreview = ref(false)
const billWithSeal = ref(false)
const billPreviewBusy = ref(false)
const showPrevBills = ref(false)
const prevBills = ref([])
const prevBillsBusy = ref(false)
const monthMenuOpen = ref(false)
const yearMenuOpen = ref(false)
const monthBtnEl = ref(null)
const yearBtnEl = ref(null)
const periodMenuPos = ref({ top: 0, left: 0, minWidth: 184 })
const openMenuVisitId = ref(null)
const menuPos = ref({ top: 0, left: 0 })
const showAudit = ref(false)
const auditVisitId = ref(null)
const auditVisitNo = ref('')
const auditRows = ref([])
const auditBusy = ref(false)
const page = ref(0)
const pageSize = ref(25)
const pageSizeOptions = [10, 25, 50, 100]

const now = new Date()
const yearOptions = [now.getFullYear() + 1, now.getFullYear(), now.getFullYear() - 1, now.getFullYear() - 2]
  .filter((y, i, arr) => arr.indexOf(y) === i)
  .sort((a, b) => b - a)

const selectedMonths = ref([now.getMonth() + 1])
const selectedYears = ref([now.getFullYear()])

const confirmState = reactive({
  open: false,
  title: 'Confirm',
  message: '',
  confirmLabel: 'OK',
  cancelLabel: 'Close',
  danger: false,
  optionLabel: '',
  optionChecked: false,
})
let confirmResolve = null

const visitForm = reactive({
  helperId: null,
  lines: [],
  amountPaid: 0,
  paymentMode: 'CASH',
  remarks: '',
  visitAt: '',
})

const monthNames = [
  '', 'January', 'February', 'March', 'April', 'May', 'June',
  'July', 'August', 'September', 'October', 'November', 'December',
]

const monthShort = [
  '', 'Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun',
  'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec',
]

/** Short header for ledger columns (e.g. "20 Ltr Jar" → "Jar", "500 ml" → "500"). */
function shortProductHeader(name) {
  const n = String(name || '').trim()
  if (!n) return '—'
  const lower = n.toLowerCase()
  if (lower.includes('chilled')) return 'Chilled'
  if (lower.includes('pouch')) return 'Pouch'
  if (lower.includes('dispenser')) return 'Dispenser'
  if (/\b20\b/.test(lower) && lower.includes('jar')) return 'Jar'
  if (lower.includes('1 ltr') || lower.includes('1ltr')) return '1 Ltr'
  if (lower.includes('2 ltr') || lower.includes('2ltr')) return '2 Ltr'
  if (lower.includes('500')) return '500'
  if (lower.includes('250')) return '250'
  return n.length > 10 ? n.slice(0, 9) + '…' : n
}

/** Dynamic product columns from catalog + any names that appear on ledger lines. */
const productCols = computed(() => {
  const cols = []
  const seen = new Set()
  for (const p of products.value || []) {
    const name = String(p.name || '').trim()
    if (!name) continue
    const key = name.toLowerCase()
    if (seen.has(key)) continue
    seen.add(key)
    cols.push({
      key: `p${p.id}`,
      name,
      header: shortProductHeader(name),
    })
  }
  for (const line of ledger.value?.lines || []) {
    for (const name of Object.keys(line.givenByProduct || {})) {
      const key = String(name).toLowerCase()
      if (!name || seen.has(key)) continue
      seen.add(key)
      cols.push({
        key: `x-${key}`,
        name,
        header: shortProductHeader(name),
      })
    }
  }
  return cols
})

const ledgerColCount = computed(() => 6 + productCols.value.length)

const allMonthsSelected = computed(() => selectedMonths.value.length === 12)
const allYearsSelected = computed(() =>
  yearOptions.length > 0 && selectedYears.value.length === yearOptions.length,
)

const monthsLabel = computed(() => {
  const ms = [...selectedMonths.value].sort((a, b) => a - b)
  if (!ms.length) return 'No months'
  if (ms.length === 12) return 'All months'
  if (ms.length <= 3) return ms.map((m) => monthShort[m]).join(', ')
  return `${ms.length} months`
})

const yearsLabel = computed(() => {
  const ys = [...selectedYears.value].sort((a, b) => a - b)
  if (!ys.length) return 'No years'
  if (ys.length === yearOptions.length) return 'All years'
  if (ys.length <= 2) return ys.join(', ')
  return `${ys.length} years`
})

const periodLabel = computed(() => {
  const ms = [...selectedMonths.value].sort((a, b) => a - b)
  const ys = [...selectedYears.value].sort((a, b) => a - b)
  if (!ms.length || !ys.length) return 'Customer BILL · select period'
  if (ms.length === 1 && ys.length === 1) {
    return `Customer BILL · ${monthNames[ms[0]]} ${ys[0]}`
  }
  if (allMonthsSelected.value && allYearsSelected.value) {
    return 'Customer BILL · all periods'
  }
  return `Customer BILL · ${monthsLabel.value} · ${yearsLabel.value}`
})

const previousBalance = computed(() => Number(ledger.value?.previousBalance || 0))

/**
 * Lines with khata-style running dues:
 * - prevDue = outstanding BEFORE this visit
 * - balanceAfter = outstanding AFTER (prevDue + amount − paid)
 * Visit.balance alone can be negative on payment-against-prior rows; closing due is what ops need.
 */
const ledgerRows = computed(() => {
  const lines = ledger.value?.lines || []
  let running = previousBalance.value
  return lines.map((line) => {
    const prevDue = running
    const amount = Number(line.amount || 0)
    const paid = Number(line.paid || 0)
    const lineDelta = Number(line.balance != null ? line.balance : amount - paid)
    running = prevDue + lineDelta
    return {
      ...line,
      prevDue,
      lineDelta,
      balanceAfter: running,
    }
  })
})

/** Closing outstanding after the last line in the selected period. */
const closingDue = computed(() => {
  const rows = ledgerRows.value
  if (rows.length) return rows[rows.length - 1].balanceAfter
  return previousBalance.value
})

const totalLedgerPages = computed(() =>
  Math.max(1, Math.ceil(ledgerRows.value.length / pageSize.value) || 1),
)

const pagedLedgerRows = computed(() => {
  const start = page.value * pageSize.value
  return ledgerRows.value.slice(start, start + pageSize.value)
})

const ledgerPagerLabel = computed(() => {
  const n = ledgerRows.value.length
  if (!n) return 'No lines in selected period'
  const start = page.value * pageSize.value + 1
  const end = Math.min((page.value + 1) * pageSize.value, n)
  return `Showing ${start}–${end} of ${n}`
})

function prevLedgerPage() {
  if (page.value <= 0) return
  page.value -= 1
}

function nextLedgerPage() {
  if (page.value + 1 >= totalLedgerPages.value) return
  page.value += 1
}

function onLedgerPageSize(n) {
  pageSize.value = Number(n) || pageSize.value
  page.value = 0
}

const visitCustomer = computed(() => {
  const c = displayCustomer.value
  if (!c) return null
  const due =
    editPriorDue.value != null ? editPriorDue.value : c.outstanding
  return {
    name: c.name,
    avatarPath: c.avatarPath,
    phone: c.phone,
    cardNo: c.cardNo,
    due,
    area: c.cityArea,
  }
})

const openMenuLine = computed(() => {
  if (openMenuVisitId.value == null || !ledger.value?.lines) return null
  return ledger.value.lines.find((l) => l.visitId === openMenuVisitId.value) || null
})

const visitModalTitle = computed(() =>
  editingVisitId.value ? 'Edit entry' : 'Add entry',
)

const visitModalSubmitLabel = computed(() =>
  editingVisitId.value ? 'Save changes' : 'Save entry',
)

function inr(n) {
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 0,
  }).format(n || 0)
}

function qtyFor(line, col) {
  const map = line.givenByProduct || {}
  if (!col?.name) return 0
  if (map[col.name] != null) return map[col.name]
  const want = col.name.toLowerCase()
  for (const [name, qty] of Object.entries(map)) {
    if (String(name).toLowerCase() === want) return qty
  }
  return 0
}

function paidClass(n) {
  return Number(n) > 0 ? 'bill-amt-paid' : ''
}

function balanceClass(n) {
  const v = Number(n) || 0
  if (v > 0) return 'bill-amt-balance'
  if (v < 0) return 'bill-amt-credit'
  return 'bill-amt-clear'
}

function toggleMonth(m) {
  const set = new Set(selectedMonths.value)
  if (set.has(m)) {
    if (set.size === 1) return
    set.delete(m)
  } else {
    set.add(m)
  }
  selectedMonths.value = [...set].sort((a, b) => a - b)
}

function toggleYear(y) {
  const set = new Set(selectedYears.value)
  if (set.has(y)) {
    if (set.size === 1) return
    set.delete(y)
  } else {
    set.add(y)
  }
  selectedYears.value = [...set].sort((a, b) => a - b)
}

function toggleAllMonths() {
  selectedMonths.value = allMonthsSelected.value
    ? [now.getMonth() + 1]
    : [1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12]
}

function toggleAllYears() {
  selectedYears.value = allYearsSelected.value
    ? [now.getFullYear()]
    : [...yearOptions]
}

function closePeriodMenus() {
  monthMenuOpen.value = false
  yearMenuOpen.value = false
}

function placePeriodMenu(btn) {
  if (!btn) return
  const r = btn.getBoundingClientRect()
  const minWidth = Math.max(184, r.width)
  let left = r.left
  if (left + minWidth > window.innerWidth - 8) {
    left = Math.max(8, r.right - minWidth)
  }
  let top = r.bottom + 6
  const estH = 260
  if (top + estH > window.innerHeight - 8) {
    top = Math.max(8, r.top - estH - 6)
  }
  periodMenuPos.value = { top, left, minWidth }
}

async function toggleMonthMenu() {
  const next = !monthMenuOpen.value
  yearMenuOpen.value = false
  monthMenuOpen.value = next
  if (next) {
    await nextTick()
    placePeriodMenu(monthBtnEl.value)
  }
}

async function toggleYearMenu() {
  const next = !yearMenuOpen.value
  monthMenuOpen.value = false
  yearMenuOpen.value = next
  if (next) {
    await nextTick()
    placePeriodMenu(yearBtnEl.value)
  }
}

function onDocPointerDown(ev) {
  const t = ev.target
  if (!(t instanceof Element)) return
  if (t.closest('.bill-period-multi')) return
  if (t.closest('.bill-period-multi-menu-float')) return
  closePeriodMenus()
  if (t.closest('.order-menu, .order-menu-panel')) return
  closeRowMenus()
}

function placeRowMenu(event) {
  const btn = event?.currentTarget
  if (!(btn instanceof Element)) return
  const r = btn.getBoundingClientRect()
  const panelW = 168
  const panelH = 132
  let left = r.right - panelW
  if (left < 8) left = 8
  if (left + panelW > window.innerWidth - 8) left = window.innerWidth - panelW - 8
  let top = r.bottom + 6
  if (top + panelH > window.innerHeight - 8) {
    top = Math.max(8, r.top - panelH - 6)
  }
  menuPos.value = { top, left }
}

function toggleRowMenu(visitId, event) {
  event?.stopPropagation()
  if (openMenuVisitId.value === visitId) {
    openMenuVisitId.value = null
    return
  }
  placeRowMenu(event)
  openMenuVisitId.value = visitId
}

function closeRowMenus() {
  openMenuVisitId.value = null
}

function onPeriodMenuReposition() {
  if (monthMenuOpen.value) placePeriodMenu(monthBtnEl.value)
  else if (yearMenuOpen.value) placePeriodMenu(yearBtnEl.value)
}

async function selectCustomer(c) {
  q.value = ''
  selected.value = c
  // Default to current month/year; Select all if they want the full history
  if (!selectedMonths.value.length) selectedMonths.value = [now.getMonth() + 1]
  if (!selectedYears.value.length) selectedYears.value = [now.getFullYear()]
  await loadLedger()
}

async function loadLedger({ keepBill = false } = {}) {
  if (!selected.value) return
  if (!selectedMonths.value.length || !selectedYears.value.length) {
    ledger.value = null
    return
  }
  const { data } = await http.get(`/billing/customers/${selected.value.id}/ledger`, {
    params: {
      years: selectedYears.value,
      months: selectedMonths.value,
    },
    paramsSerializer: {
      indexes: null, // years=2026&years=2025&months=7
    },
  })
  ledger.value = data
  // Keep open invoice preview (print/download); otherwise clear stale draft
  if (!keepBill && !showBillPreview.value) bill.value = null
  page.value = 0
}

function askConfirm(opts) {
  confirmState.title = opts.title || 'Confirm'
  confirmState.message = opts.message || ''
  confirmState.confirmLabel = opts.confirmLabel || 'OK'
  confirmState.cancelLabel = opts.cancelLabel || 'Close'
  confirmState.danger = !!opts.danger
  confirmState.optionLabel = opts.optionLabel || ''
  confirmState.optionChecked = !!opts.optionDefault
  confirmState.open = true
  return new Promise((resolve) => {
    confirmResolve = resolve
  })
}

function lineHasGiven(line) {
  const map = line?.givenByProduct || {}
  return Object.values(map).some((q) => Number(q) > 0)
}

function closeConfirm(result) {
  confirmState.open = false
  const resolve = confirmResolve
  confirmResolve = null
  if (resolve) resolve(!!result)
}

async function refreshSelectedCustomer() {
  if (!selected.value?.id) return
  const { data } = await http.get(`/customers/${selected.value.id}`)
  selected.value = data
  customersStore.upsert(data)
  customersStore.refreshIfStale({ force: true }).catch(() => {})
}

async function removeLedgerEntry(line) {
  if (!line?.visitId) return
  closeRowMenus()
  if (line.billed) {
    error.value = `Already billed on ${line.billedInvoiceNo || 'an invoice'} · cannot delete`
    return
  }
  const when = line.visitAt
    ? new Date(line.visitAt).toLocaleString('en-IN')
    : 'this entry'
  const hasProducts = lineHasGiven(line)
  const ok = await askConfirm({
    title: 'Remove this bill entry?',
    message:
      `${when}\nAmount ${inr(line.amount)} · Paid ${inr(line.paid)}\n\n` +
      'It will be soft-removed (kept in records, hidden from the ledger).' +
      (hasProducts
        ? '\n\nIf the goods were never delivered (or returned), tick restore stock below.'
        : ''),
    confirmLabel: 'Remove',
    cancelLabel: 'Cancel',
    danger: true,
    optionLabel: hasProducts
      ? 'Also restore factory stock (add Given qty back to inventory)'
      : '',
    optionDefault: false,
  })
  if (!ok) return
  const restoreStock = hasProducts && !!confirmState.optionChecked
  error.value = ''
  try {
    await http.post(`/visits/${line.visitId}/void`, {
      reason: restoreStock
        ? 'Removed from billing · stock restored'
        : 'Removed from billing',
      restoreStock,
    })
    await loadLedger()
    await refreshSelectedCustomer()
  } catch (e) {
    error.value = apiErrorMessage(e, 'Could not remove bill entry')
  }
}

function resetVisitForm() {
  visitForm.lines = []
  visitForm.amountPaid = 0
  visitForm.paymentMode = 'CASH'
  visitForm.remarks = ''
  visitForm.visitAt = new Date().toISOString()
  visitForm.helperId = helpers.value[0]?.id || null
}

async function openEditLedgerEntry(line) {
  if (!line?.visitId) return
  closeRowMenus()
  if (line.billed) {
    error.value = `Already billed on ${line.billedInvoiceNo || 'an invoice'} · cannot edit`
    return
  }
  error.value = ''
  await ensureProductsLoaded()
  try {
    const { data } = await http.get(`/visits/${line.visitId}`)
    editingVisitId.value = data.id
    visitForm.helperId = data.helperId || helpers.value[0]?.id || null
    visitForm.amountPaid = Number(data.amountPaid) || 0
    visitForm.paymentMode = data.paymentMode || 'CASH'
    visitForm.remarks = data.remarks || ''
    visitForm.visitAt = data.visitAt || new Date().toISOString()
    let uid = 0
    visitForm.lines = (data.lines || []).map((l) => ({
      uid: ++uid,
      productId: l.productId,
      qtyDiya: Number(l.qtyDiya) || 0,
      qtyMila: Number(l.qtyMila) || 0,
    }))
    editPriorDue.value =
      Number(displayCustomer.value?.outstanding || 0) - Number(data.balance || 0)
    showAdd.value = true
  } catch (e) {
    error.value = apiErrorMessage(e, 'Could not load bill entry')
  }
}

async function openAuditHistory(line) {
  if (!line?.visitId) return
  closeRowMenus()
  auditVisitId.value = line.visitId
  auditVisitNo.value = line.visitNo || `#${line.visitId}`
  auditRows.value = []
  auditBusy.value = true
  showAudit.value = true
  error.value = ''
  try {
    const { data } = await http.get(`/visits/${line.visitId}/audits`)
    auditRows.value = Array.isArray(data) ? data : []
  } catch (e) {
    error.value = apiErrorMessage(e, 'Could not load change history')
    showAudit.value = false
  } finally {
    auditBusy.value = false
  }
}

function closeAuditHistory() {
  showAudit.value = false
  auditVisitId.value = null
  auditVisitNo.value = ''
  auditRows.value = []
}

function formatAuditWhen(iso) {
  if (!iso) return '—'
  return new Date(iso).toLocaleString('en-IN')
}

function auditActionLabel(action) {
  if (action === 'CREATE') return 'Created'
  if (action === 'UPDATE') return 'Updated'
  if (action === 'VOID') return 'Removed'
  return action || 'Change'
}

async function ensureProductsLoaded() {
  if (Array.isArray(products.value) && products.value.length) return
  try {
    const { data } = await http.get('/products', { params: { activeOnly: true } })
    products.value = Array.isArray(data) ? data : []
  } catch {
    products.value = []
  }
}

async function openAdd() {
  if (!selected.value) {
    error.value = 'Select a customer first'
    return
  }
  editingVisitId.value = null
  editPriorDue.value = null
  resetVisitForm()
  error.value = ''
  await ensureProductsLoaded()
  showAdd.value = true
}

function closeAdd() {
  showAdd.value = false
  editingVisitId.value = null
  editPriorDue.value = null
}

/** Tax-invoice product lines from server (unbilled P&S in selected months only). */
const billSheetLines = computed(() => {
  const rows = bill.value?.productLines
  if (Array.isArray(rows) && rows.length) {
    return rows.map((row, i) => {
      const amount = Number(row.amount) || 0
      const taxable = amount / (1 + GST_RATE)
      return {
        nos: row.nos || i + 1,
        hsn: row.hsn || HSN_CODE,
        description: row.description,
        qty: Number(row.qty) || 0,
        rate: Number(row.rate) || 0,
        amount,
        taxable,
        cgst: taxable * (GST_RATE / 2),
        sgst: taxable * (GST_RATE / 2),
      }
    })
  }
  return []
})

const billPaidTotal = computed(() =>
  Number(bill.value?.ledger?.totalPaid || 0),
)

const billPrevBalance = computed(() =>
  Number(bill.value?.ledger?.previousBalance || 0),
)

const billTaxableTotal = computed(() =>
  billSheetLines.value.reduce((s, r) => s + r.taxable, 0),
)

const billCgstTotal = computed(() =>
  billSheetLines.value.reduce((s, r) => s + r.cgst, 0),
)

const billSgstTotal = computed(() =>
  billSheetLines.value.reduce((s, r) => s + r.sgst, 0),
)

const billGrossTotal = computed(() =>
  billSheetLines.value.reduce((s, r) => s + r.amount, 0),
)

const billBalanceDue = computed(() =>
  Math.max(
    0,
    billPrevBalance.value + billGrossTotal.value - billPaidTotal.value,
  ),
)

const billDateLabel = computed(() =>
  new Date().toLocaleDateString('en-IN', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
  }),
)

const billPeriodPrintLabel = computed(() => {
  if (bill.value?.periodLabel) return bill.value.periodLabel
  const ys = [...(bill.value?.ledger?.years || selectedYears.value)].sort((a, b) => a - b)
  const ms = [...(bill.value?.ledger?.months || selectedMonths.value)].sort((a, b) => a - b)
  if (!ys.length || !ms.length) return '—'
  if (ms.length === 1 && ys.length === 1) return `${monthNames[ms[0]]} ${ys[0]}`
  return `${monthsLabel.value} · ${yearsLabel.value}`
})

const billPreviewTitle = computed(() => 'Generated bill')

const billSealHint = computed(() => {
  const period = billPeriodPrintLabel.value
  return `${period} · unbilled P&S only · Print = no seal · Download = with seal`
})

function money(n) {
  return new Intl.NumberFormat('en-IN', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  }).format(Number(n) || 0)
}

async function ensureBillPreview() {
  if (!selected.value) return null
  if (!selectedMonths.value.length || !selectedYears.value.length) return null
  billPreviewBusy.value = true
  try {
    const { data } = await http.post('/billing/preview', {
      customerId: selected.value.id,
      years: selectedYears.value,
      months: selectedMonths.value,
    })
    bill.value = data
    return data
  } finally {
    billPreviewBusy.value = false
  }
}

/** Persist invoice + mark included P&S billed; returns saved bill. */
async function persistBill() {
  if (!selected.value) return null
  billPreviewBusy.value = true
  try {
    const { data } = await http.post('/billing/persist', {
      customerId: selected.value.id,
      years: selectedYears.value,
      months: selectedMonths.value,
      persist: true,
    })
    bill.value = data
    // Refresh billed badges without wiping the open preview sheet
    await loadLedger({ keepBill: true })
    return data
  } finally {
    billPreviewBusy.value = false
  }
}

async function openPreviousBills() {
  if (!selected.value) return
  error.value = ''
  closePeriodMenus()
  prevBillsBusy.value = true
  showPrevBills.value = true
  try {
    const { data } = await http.get(`/billing/customers/${selected.value.id}/invoices`)
    prevBills.value = Array.isArray(data) ? data : []
  } catch (e) {
    prevBills.value = []
    error.value = apiErrorMessage(e, 'Could not load previous bills')
    showPrevBills.value = false
  } finally {
    prevBillsBusy.value = false
  }
}

function closePreviousBills() {
  showPrevBills.value = false
}

function formatInvoiceWhen(iso) {
  if (!iso) return '—'
  return new Date(iso).toLocaleString('en-IN', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  })
}

async function openSavedInvoice(row) {
  if (!row?.id) return
  error.value = ''
  billPreviewBusy.value = true
  try {
    const { data } = await http.get(`/billing/invoices/${row.id}`)
    bill.value = data
    billWithSeal.value = false
    showPrevBills.value = false
    showBillPreview.value = true
  } catch (e) {
    error.value = apiErrorMessage(e, 'Could not open invoice')
  } finally {
    billPreviewBusy.value = false
  }
}

async function openGenerateBill() {
  if (!selected.value) return
  if (!selectedMonths.value.length || !selectedYears.value.length) {
    await askConfirm({
      title: 'Select a period',
      message: 'Pick at least one month and year to generate the bill.',
      confirmLabel: 'OK',
      cancelLabel: 'Close',
    })
    return
  }
  error.value = ''
  billWithSeal.value = false
  closePeriodMenus()
  try {
    const data = await ensureBillPreview()
    if (!data?.ledger?.lines?.length) {
      const openPrev = await askConfirm({
        title: 'Nothing new to bill',
        message:
          'All P&S entries in the selected months are already billed, or there are no entries.\n\nBrowse previously generated bills for this customer?',
        confirmLabel: 'Previous bills',
        cancelLabel: 'Close',
      })
      if (openPrev) await openPreviousBills()
      return
    }
    showBillPreview.value = true
  } catch (e) {
    error.value = apiErrorMessage(e, 'Could not generate bill')
  }
}

function closeBillPreview() {
  showBillPreview.value = false
  billWithSeal.value = false
}

async function ensurePersistedBill() {
  if (!bill.value?.persisted) {
    await persistBill()
  }
}

/** Print without company seal. Keep sheet in DOM until print dialog finishes. */
async function printGeneratedBill() {
  error.value = ''
  try {
    await ensurePersistedBill()
    billWithSeal.value = false
    showBillPreview.value = true
    await nextTick()
    await nextTick()
    if (!document.getElementById('billSheet')) {
      error.value = 'Bill sheet not ready to print'
      return
    }
    document.body.classList.add('printing-bill')
    const cleanup = () => {
      window.removeEventListener('afterprint', cleanup)
      document.body.classList.remove('printing-bill')
      closeBillPreview()
    }
    window.addEventListener('afterprint', cleanup)
    // Fallback if afterprint does not fire (some browsers / cancel paths)
    setTimeout(() => {
      if (document.body.classList.contains('printing-bill')) cleanup()
    }, 60_000)
    requestAnimationFrame(() => {
      window.print()
    })
  } catch (e) {
    document.body.classList.remove('printing-bill')
    error.value = apiErrorMessage(e, 'Could not print bill')
  }
}

/** Download PDF with authorized seal. */
async function downloadGeneratedBill() {
  error.value = ''
  try {
    await ensurePersistedBill()
    billWithSeal.value = true
    await nextTick()
    await downloadBillPdf()
    closeBillPreview()
  } catch (e) {
    error.value = apiErrorMessage(e, 'Could not download bill')
  }
}

/** Readable unique PDF name: {card|CUST-id}_{invoiceNo}.pdf */
function billPdfFilename() {
  const ledger = bill.value?.ledger
  const card = String(ledger?.cardNo || selected.value?.cardNo || '').trim()
  const custKey = card
    ? card.replace(/[^\w.-]+/g, '-')
    : `CUST-${ledger?.customerId || selected.value?.id || 'X'}`
  const inv = String(bill.value?.billNo || 'bill').replace(/[^\w.-]+/g, '-')
  return `${custKey}_${inv}.pdf`
}

async function downloadBillPdf() {
  const el = document.getElementById('billSheet')
  if (!el || !bill.value) return
  billWithSeal.value = true
  await nextTick()
  // Wait for logo / QR images so PDF is not blank
  const imgs = [...el.querySelectorAll('img')]
  await Promise.all(
    imgs.map(
      (img) =>
        img.complete
          ? Promise.resolve()
          : new Promise((resolve) => {
              img.onload = resolve
              img.onerror = resolve
            }),
    ),
  )
  await html2pdf()
    .set({
      margin: [8, 8, 8, 8],
      filename: billPdfFilename(),
      image: { type: 'jpeg', quality: 0.98 },
      html2canvas: {
        scale: 2,
        useCORS: true,
        backgroundColor: '#ffffff',
        logging: false,
      },
      jsPDF: { unit: 'mm', format: 'a4', orientation: 'portrait' },
      pagebreak: { mode: ['avoid-all'] },
    })
    .from(el)
    .save()
}

async function addVisit() {
  error.value = ''
  try {
    const lines = visitForm.lines
      .filter((l) => l.productId && (l.qtyDiya > 0 || l.qtyMila > 0))
      .map((l) => {
        const product = products.value.find((p) => p.id === l.productId)
        return {
          productId: l.productId,
          qtyDiya: l.qtyDiya,
          qtyMila: productAllowsEmpty(product) ? l.qtyMila : 0,
        }
      })
      .filter((l) => l.qtyDiya > 0 || l.qtyMila > 0)
    if (!lines.length && !(visitForm.amountPaid > 0)) {
      error.value = 'Add at least one product or a payment amount'
      return
    }
    const paidErr = moneyRangeError(visitForm.amountPaid)
    if (paidErr) {
      error.value = paidErr
      return
    }
    const payload = {
      helperId: visitForm.helperId,
      visitAt: visitForm.visitAt || new Date().toISOString(),
      lines,
      amountPaid: Number(visitForm.amountPaid) || 0,
      paymentMode: visitForm.paymentMode,
      remarks: visitForm.remarks || (lines.length ? undefined : 'Payment against previous dues'),
    }
    if (editingVisitId.value) {
      await http.put(`/visits/${editingVisitId.value}`, payload)
    } else {
      await http.post('/visits', {
        customerId: selected.value.id,
        ...payload,
      })
      // Ensure current month/year are selected so the new line is visible
      const m = now.getMonth() + 1
      const y = now.getFullYear()
      if (!selectedMonths.value.includes(m)) {
        selectedMonths.value = [...selectedMonths.value, m].sort((a, b) => a - b)
      }
      if (!selectedYears.value.includes(y)) {
        selectedYears.value = [...selectedYears.value, y].sort((a, b) => a - b)
      }
    }
    closeAdd()
    await loadLedger()
    await refreshSelectedCustomer()
  } catch (e) {
    error.value = apiErrorMessage(
      e,
      editingVisitId.value ? 'Could not update bill entry' : 'Failed to add bill line',
    )
  }
}

watch(
  () => [selectedMonths.value.slice(), selectedYears.value.slice()],
  () => {
    loadLedger()
  },
)

function onRowMenuReposition() {
  closeRowMenus()
}

onMounted(async () => {
  document.addEventListener('pointerdown', onDocPointerDown)
  window.addEventListener('resize', onPeriodMenuReposition)
  window.addEventListener('scroll', onPeriodMenuReposition, true)
  window.addEventListener('resize', onRowMenuReposition)
  window.addEventListener('scroll', onRowMenuReposition, true)
  const [p] = await Promise.all([
    http.get('/products', { params: { activeOnly: true } }),
    helpersStore.ensureLoaded({ force: true }),
    customersStore.ensureLoaded(),
  ])
  products.value = Array.isArray(p.data) ? p.data : []
  if (route.query.customerId) {
    const { data } = await http.get(`/customers/${route.query.customerId}`)
    customersStore.upsert(data)
    await selectCustomer(data)
  }
})

onUnmounted(() => {
  document.removeEventListener('pointerdown', onDocPointerDown)
  window.removeEventListener('resize', onPeriodMenuReposition)
  window.removeEventListener('scroll', onPeriodMenuReposition, true)
  window.removeEventListener('resize', onRowMenuReposition)
  window.removeEventListener('scroll', onRowMenuReposition, true)
})
</script>

<template>
  <div class="screen active sale-edit-dense bill-page" :class="{ 'has-table-pager': !!selected }">
    <div class="sale-edit-top">
      <h2>Billing</h2>
    </div>

    <div class="sale-meta-row">
      <div class="sale-field grow">
        <CustomerSuggestField
          v-model="q"
          label="Search customer"
          placeholder="Type name, phone or address…"
          aria-label="Search customer"
          @select="selectCustomer"
        />
      </div>
    </div>

    <p v-if="!selected" class="bill-empty-hint">Search and select a customer to view billing.</p>

    <div v-if="selected" id="billSelectedPanel">
      <div class="cust-profile">
        <PersonAvatar
          type="customer"
          class="cust-avatar"
          :name="displayCustomer.name"
          :photo="displayCustomer.avatarPath"
          :phone="displayCustomer.phone"
          :address="displayCustomer.cityArea"
          :card-no="displayCustomer.cardNo"
          :balance="displayCustomer.outstanding"
          size="lg"
        />
        <div class="cust-profile-main">
          <div class="cust-profile-top">
            <strong>{{ displayCustomer.name }}</strong>
            <span class="cust-chip">Card · {{ displayCustomer.cardNo || '—' }}</span>
          </div>
          <div class="cust-profile-lines">
            <a
              v-if="displayCustomer.phone"
              class="cust-line cust-phone"
              :href="`tel:${displayCustomer.phone}`"
            >
              <span class="cust-ico" aria-hidden="true">☎</span>
              <span>{{ displayCustomer.phone }}</span>
            </a>
            <span v-else class="cust-line muted">
              <span class="cust-ico" aria-hidden="true">☎</span>
              <span>No contact</span>
            </span>
            <span class="cust-line" :class="{ muted: !displayCustomer.cityArea }">
              <span class="cust-ico" aria-hidden="true">⌂</span>
              <span>{{ displayCustomer.cityArea || 'No address' }}</span>
            </span>
          </div>
        </div>
        <div
          class="cust-profile-due"
          :class="{ 'is-credit': Number(displayCustomer.outstanding) < 0 }"
        >
          <span>{{ Number(displayCustomer.outstanding) < 0 ? 'Advance' : 'Due' }}</span>
          <strong>{{ inr(displayCustomer.outstanding) }}</strong>
        </div>
      </div>

      <p v-if="error && !showAdd" class="form-banner-error" role="alert">{{ error }}</p>

      <div class="bill-ledger-panel">
        <div class="sale-qty-head bill-ledger-toolbar">
          <span>{{ periodLabel }}</span>
          <div class="bill-ledger-actions">
            <div class="bill-period-multi" :class="{ 'is-open': monthMenuOpen }">
              <span class="bill-period-multi-label">Month</span>
              <button
                ref="monthBtnEl"
                type="button"
                class="bill-period-multi-btn"
                :aria-expanded="monthMenuOpen"
                aria-haspopup="listbox"
                @click="toggleMonthMenu"
              >
                {{ monthsLabel }}
              </button>
            </div>

            <div class="bill-period-multi" :class="{ 'is-open': yearMenuOpen }">
              <span class="bill-period-multi-label">Year</span>
              <button
                ref="yearBtnEl"
                type="button"
                class="bill-period-multi-btn"
                :aria-expanded="yearMenuOpen"
                aria-haspopup="listbox"
                @click="toggleYearMenu"
              >
                {{ yearsLabel }}
              </button>
            </div>

            <button type="button" class="btn btn-ghost btn-sm" @click="openAdd">＋ Add entry</button>
            <button
              type="button"
              class="btn btn-ghost btn-sm"
              :disabled="prevBillsBusy || billPreviewBusy"
              @click="openPreviousBills"
            >
              Previous bills
            </button>
            <button
              type="button"
              class="btn btn-primary btn-sm"
              :disabled="billPreviewBusy"
              @click="openGenerateBill"
            >
              {{ billPreviewBusy ? 'Generating…' : 'Generate bill' }}
            </button>
          </div>
        </div>

        <div class="table-wrap bill-ledger-wrap">
          <table class="data-table bill-ledger-table">
            <thead>
              <tr>
                <th scope="col">Date / time</th>
                <th
                  v-for="col in productCols"
                  :key="col.key"
                  scope="col"
                  :title="col.name"
                >
                  {{ col.header }}
                </th>
                <th scope="col">Amount</th>
                <th scope="col">Paid</th>
                <th scope="col">Prev. due</th>
                <th scope="col">Balance</th>
                <th scope="col" class="bill-ledger-actions-col" aria-label="Actions" />
              </tr>
            </thead>
            <tbody>
              <tr
                v-for="line in pagedLedgerRows"
                :key="line.visitId"
                :class="{ 'is-billed': line.billed }"
              >
                <td>
                  <div class="bill-ledger-when">
                    <span>{{ new Date(line.visitAt).toLocaleString('en-IN') }}</span>
                    <span
                      v-if="line.billed"
                      class="bill-billed-pill"
                      :title="`Billed on ${line.billedInvoiceNo || 'invoice'}`"
                    >
                      Billed{{ line.billedInvoiceNo ? ` · ${line.billedInvoiceNo}` : '' }}
                    </span>
                  </div>
                </td>
                <td v-for="col in productCols" :key="col.key">{{ qtyFor(line, col) || '—' }}</td>
                <td>{{ inr(line.amount) }}</td>
                <td :class="paidClass(line.paid)">{{ inr(line.paid) }}</td>
                <td :class="balanceClass(line.prevDue)">
                  {{ Number(line.prevDue) ? inr(line.prevDue) : '—' }}
                </td>
                <td :class="balanceClass(line.balanceAfter)">{{ inr(line.balanceAfter) }}</td>
                <td class="bill-ledger-actions-col order-menu-cell">
                  <div class="order-menu" @click.stop>
                    <button
                      type="button"
                      class="order-menu-btn"
                      title="Entry actions"
                      :aria-label="`Actions for ${new Date(line.visitAt).toLocaleString('en-IN')}`"
                      :aria-expanded="openMenuVisitId === line.visitId ? 'true' : 'false'"
                      @click="toggleRowMenu(line.visitId, $event)"
                    >
                      <span class="order-menu-dots" aria-hidden="true" />
                    </button>
                  </div>
                </td>
              </tr>
              <tr v-if="!pagedLedgerRows.length">
                <td :colspan="ledgerColCount">No lines in selected period</td>
              </tr>
            </tbody>
            <tfoot v-if="ledger">
              <tr>
                <td :colspan="1 + productCols.length"><strong>Totals</strong></td>
                <td title="Sum of bills in period">{{ inr(ledger.totalAmount) }}</td>
                <td
                  :class="paidClass(ledger.totalPaid)"
                  title="Sum collected in period"
                >
                  {{ inr(ledger.totalPaid) }}
                </td>
                <td class="bill-total-prev" title="Opening due is not summed">—</td>
                <td
                  :class="balanceClass(closingDue)"
                  :title="`Closing due · opening ${inr(previousBalance)} + period net`"
                >
                  {{ inr(closingDue) }}
                </td>
                <td class="bill-ledger-actions-col" aria-hidden="true" />
              </tr>
            </tfoot>
          </table>
        </div>

        <TablePager
          :label="ledgerPagerLabel"
          :page="page"
          :total-pages="totalLedgerPages"
          :page-size="pageSize"
          :page-size-options="pageSizeOptions"
          @prev="prevLedgerPage"
          @next="nextLedgerPage"
          @change-size="onLedgerPageSize"
        />
      </div>

    </div>

    <!-- Print / Download bill preview · mockup -->
    <Teleport to="body">
      <div v-if="showBillPreview && bill" class="bill-modal">
        <div class="bill-modal-backdrop" @click="closeBillPreview" />
        <div class="bill-modal-panel" role="dialog" aria-modal="true" :aria-labelledby="'billModalTitle'">
          <div class="bill-modal-toolbar">
            <strong id="billModalTitle">{{ billPreviewTitle }}</strong>
            <span class="muted">{{ billSealHint }}</span>
            <div class="row-actions form-actions" style="margin-top:0.5rem;border-top:0;padding-top:0">
              <button type="button" class="btn btn-ghost btn-sm" @click="closeBillPreview">Close</button>
              <button
                type="button"
                class="btn btn-ghost btn-sm"
                :disabled="billPreviewBusy"
                @click="printGeneratedBill"
              >
                Print
              </button>
              <button
                type="button"
                class="btn btn-primary btn-sm"
                :disabled="billPreviewBusy"
                @click="downloadGeneratedBill"
              >
                Download PDF
              </button>
            </div>
          </div>
          <div class="bill-sheet-scroll">
            <article class="bill-sheet" :class="{ 'with-seal': billWithSeal }" id="billSheet">
              <div class="bill-doc-badge">TAX INVOICE</div>
              <header class="bill-sheet-head">
                <img
                  class="bill-logo"
                  src="/assets/brand/pacific-aqua-logo.png"
                  alt="Pacific Aqua logo"
                  width="72"
                  height="72"
                />
                <div class="bill-supplier">
                  <h1>Pacific Aqua</h1>
                  <p>(R.O.+U.V.+Ozonised) Packaged Drinking Water</p>
                  <p>C-4, Shankarnagar, near TV tower, Raipur (C.G.) 492001</p>
                  <p>
                    <strong>GSTIN:</strong> 22BVPPA3543R1Z9
                    · State: Chhattisgarh (22)
                  </p>
                  <p>Ph: 7974484450, 8319679407 · www.pacificaqua.in</p>
                </div>
                <div class="bill-qr-block">
                  <img
                    src="/assets/bill/phonepe-qr.jpeg"
                    alt="PhonePe UPI QR"
                    width="88"
                    height="88"
                  />
                  <small>Scan to pay · PhonePe</small>
                </div>
              </header>

              <div class="bill-sheet-meta">
                <div class="bill-party-box">
                  <h3>Bill To</h3>
                  <strong>{{ bill.ledger.customerName }}</strong>
                  <p>{{ bill.ledger.address || selected?.cityArea || '—' }}</p>
                  <p>Contact: {{ bill.ledger.phone || '—' }}</p>
                  <p>Card No.: {{ bill.ledger.cardNo || selected?.cardNo || '—' }}</p>
                  <p>Place of Supply: Chhattisgarh (22)</p>
                </div>
                <div class="bill-party-box">
                  <h3>Invoice Details</h3>
                  <div class="bill-kv">
                    <span>Invoice No.</span>
                    <strong>{{ bill.persisted ? bill.billNo : 'Draft · assigned on download/print' }}</strong>
                  </div>
                  <div class="bill-kv"><span>Date</span><strong>{{ billDateLabel }}</strong></div>
                  <div class="bill-kv"><span>Period</span><strong>{{ billPeriodPrintLabel }}</strong></div>
                  <div class="bill-kv"><span>Reverse Charge</span><strong>No</strong></div>
                  <div class="bill-kv"><span>HSN</span><strong>{{ HSN_CODE }} (Packaged drinking water)</strong></div>
                </div>
              </div>

              <table class="bill-lines">
                <thead>
                  <tr>
                    <th>#</th>
                    <th>HSN</th>
                    <th>Description</th>
                    <th>Qty</th>
                    <th>Rate (₹)</th>
                    <th>Amount (₹)</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="row in billSheetLines" :key="`${row.nos}-${row.description}`">
                    <td>{{ row.nos }}</td>
                    <td>{{ row.hsn }}</td>
                    <td>{{ row.description }}</td>
                    <td>{{ row.qty }}</td>
                    <td>{{ money(row.rate) }}</td>
                    <td>{{ money(row.amount) }}</td>
                  </tr>
                  <tr v-if="!billSheetLines.length">
                    <td colspan="6">No supply lines this period</td>
                  </tr>
                </tbody>
              </table>

              <div class="bill-summary-grid">
                <div class="bill-words">
                  <span>Amount in words</span>
                  <strong>{{ bill.amountInWords }}</strong>
                  <p class="bill-tax-note">Rates are GST-inclusive (5% · CGST 2.5% + SGST 2.5%).</p>
                </div>
                <table class="bill-totals">
                  <tbody>
                    <tr v-if="billPrevBalance">
                      <td>Previous balance</td>
                      <td>₹{{ money(billPrevBalance) }}</td>
                    </tr>
                    <tr>
                      <td>Taxable value</td>
                      <td>₹{{ money(billTaxableTotal) }}</td>
                    </tr>
                    <tr>
                      <td>CGST @ 2.5%</td>
                      <td>₹{{ money(billCgstTotal) }}</td>
                    </tr>
                    <tr>
                      <td>SGST @ 2.5%</td>
                      <td>₹{{ money(billSgstTotal) }}</td>
                    </tr>
                    <tr>
                      <td>Invoice total</td>
                      <td>₹{{ money(billGrossTotal) }}</td>
                    </tr>
                    <tr>
                      <td>Amount received</td>
                      <td>₹{{ money(billPaidTotal) }}</td>
                    </tr>
                    <tr class="bill-due-row">
                      <td>Balance due</td>
                      <td>₹{{ money(billBalanceDue) }}</td>
                    </tr>
                  </tbody>
                </table>
              </div>

              <footer class="bill-sheet-foot">
                <div class="bill-foot-note">
                  <p>This is a computer-generated tax invoice.</p>
                  <p>Thank you for choosing Pacific Aqua.</p>
                </div>
                <div class="bill-sign">
                  <img
                    class="bill-seal-img"
                    src="/assets/brand/pacific-aqua-logo.png"
                    alt="Pacific Aqua seal"
                    width="88"
                    height="88"
                  />
                  <span>Authorized Signatory</span>
                  <small>For Pacific Aqua</small>
                </div>
              </footer>
            </article>
          </div>
        </div>
      </div>
    </Teleport>

    <!-- Period menus teleported so sticky table overflow cannot clip them -->
    <Teleport to="body">
      <div
        v-if="monthMenuOpen"
        class="bill-period-multi-menu bill-period-multi-menu-float"
        role="listbox"
        aria-label="Select months"
        :style="{
          top: `${periodMenuPos.top}px`,
          left: `${periodMenuPos.left}px`,
          minWidth: `${periodMenuPos.minWidth}px`,
        }"
      >
        <label class="bill-period-check bill-period-check-all">
          <input
            type="checkbox"
            :checked="allMonthsSelected"
            @change="toggleAllMonths"
          />
          <span>Select all</span>
        </label>
        <label
          v-for="m in 12"
          :key="m"
          class="bill-period-check"
        >
          <input
            type="checkbox"
            :checked="selectedMonths.includes(m)"
            @change="toggleMonth(m)"
          />
          <span>{{ monthNames[m] }}</span>
        </label>
      </div>
      <div
        v-if="yearMenuOpen"
        class="bill-period-multi-menu bill-period-multi-menu-float"
        role="listbox"
        aria-label="Select years"
        :style="{
          top: `${periodMenuPos.top}px`,
          left: `${periodMenuPos.left}px`,
          minWidth: `${periodMenuPos.minWidth}px`,
        }"
      >
        <label class="bill-period-check bill-period-check-all">
          <input
            type="checkbox"
            :checked="allYearsSelected"
            @change="toggleAllYears"
          />
          <span>Select all</span>
        </label>
        <label
          v-for="y in yearOptions"
          :key="y"
          class="bill-period-check"
        >
          <input
            type="checkbox"
            :checked="selectedYears.includes(y)"
            @change="toggleYear(y)"
          />
          <span>{{ y }}</span>
        </label>
      </div>
    </Teleport>

    <VisitEntryModal
      :open="showAdd"
      :title="visitModalTitle"
      title-id="addBillTitle"
      :submit-label="visitModalSubmitLabel"
      compact-products
      :products="products"
      :customer="visitCustomer"
      :error="error"
      v-model:lines="visitForm.lines"
      v-model:amount-paid="visitForm.amountPaid"
      v-model:payment-mode="visitForm.paymentMode"
      v-model:remarks="visitForm.remarks"
      v-model:visit-at="visitForm.visitAt"
      @close="closeAdd"
      @submit="addVisit"
    />

    <Teleport to="body">
      <div
        v-if="openMenuLine"
        class="order-menu-panel order-menu-panel-float"
        role="menu"
        :style="{ top: `${menuPos.top}px`, left: `${menuPos.left}px` }"
        @click.stop
      >
        <button
          v-if="!openMenuLine.billed"
          type="button"
          role="menuitem"
          @click="openEditLedgerEntry(openMenuLine)"
        >
          <span class="omi omi-edit" aria-hidden="true" />
          Edit
        </button>
        <button type="button" role="menuitem" @click="openAuditHistory(openMenuLine)">
          <span class="omi omi-history" aria-hidden="true" />
          History
        </button>
        <button
          v-if="!openMenuLine.billed"
          type="button"
          role="menuitem"
          class="is-danger"
          @click="removeLedgerEntry(openMenuLine)"
        >
          <span class="omi omi-trash" aria-hidden="true" />
          Delete
        </button>
      </div>
    </Teleport>

    <Teleport to="body">
      <div v-if="showAudit" class="bill-modal visit-audit-modal">
        <div class="bill-modal-backdrop" @click="closeAuditHistory" />
        <div
          class="bill-modal-panel visit-audit-panel"
          role="dialog"
          aria-modal="true"
          aria-labelledby="visitAuditTitle"
        >
          <div class="bill-modal-toolbar">
            <strong id="visitAuditTitle">Change history</strong>
            <span class="muted">{{ auditVisitNo }}</span>
            <div class="row-actions form-actions" style="margin-top:0.5rem;border-top:0;padding-top:0">
              <button type="button" class="btn btn-ghost btn-sm" @click="closeAuditHistory">
                Close
              </button>
            </div>
          </div>
          <div class="visit-audit-body">
            <p v-if="auditBusy" class="muted">Loading…</p>
            <p v-else-if="!auditRows.length" class="muted">No changes recorded yet.</p>
            <ul v-else class="visit-audit-list">
              <li v-for="row in auditRows" :key="row.id" class="visit-audit-item">
                <div class="visit-audit-item-head">
                  <strong>{{ auditActionLabel(row.action) }}</strong>
                  <span class="muted">{{ formatAuditWhen(row.createdAt) }}</span>
                </div>
                <p class="visit-audit-summary">
                  {{ row.summary || '—' }}
                  <span v-if="row.actorName" class="muted"> · {{ row.actorName }}</span>
                </p>
              </li>
            </ul>
          </div>
        </div>
      </div>
    </Teleport>

    <Teleport to="body">
      <div v-if="showPrevBills" class="bill-modal prev-bills-modal">
        <div class="bill-modal-backdrop" @click="closePreviousBills" />
        <div
          class="bill-modal-panel prev-bills-panel"
          role="dialog"
          aria-modal="true"
          aria-labelledby="prevBillsTitle"
        >
          <div class="bill-modal-toolbar">
            <strong id="prevBillsTitle">Previous bills</strong>
            <span class="muted">{{ displayCustomer?.name || 'Customer' }}</span>
            <div class="row-actions form-actions" style="margin-top:0.5rem;border-top:0;padding-top:0">
              <button type="button" class="btn btn-ghost btn-sm" @click="closePreviousBills">
                Close
              </button>
            </div>
          </div>
          <div class="prev-bills-body">
            <p v-if="prevBillsBusy" class="muted">Loading…</p>
            <p v-else-if="!prevBills.length" class="muted">No generated bills for this customer yet.</p>
            <ul v-else class="prev-bills-list">
              <li v-for="row in prevBills" :key="row.id">
                <button
                  type="button"
                  class="prev-bills-item"
                  :disabled="billPreviewBusy"
                  @click="openSavedInvoice(row)"
                >
                  <span class="prev-bills-item-main">
                    <strong>{{ row.invoiceNo }}</strong>
                    <span class="muted">{{ row.periodLabel || '—' }}</span>
                  </span>
                  <span class="prev-bills-item-meta">
                    <span>{{ formatInvoiceWhen(row.invoiceAt) }}</span>
                    <strong>₹{{ money(row.amountTotal) }}</strong>
                  </span>
                </button>
              </li>
            </ul>
          </div>
        </div>
      </div>
    </Teleport>

    <AppConfirmDialog
      :open="confirmState.open"
      :title="confirmState.title"
      :message="confirmState.message"
      :confirm-label="confirmState.confirmLabel"
      :cancel-label="confirmState.cancelLabel"
      :danger="confirmState.danger"
      :option-label="confirmState.optionLabel"
      v-model:option-checked="confirmState.optionChecked"
      @confirm="closeConfirm(true)"
      @cancel="closeConfirm(false)"
    />
  </div>
</template>

<style scoped>
.cust-avatar {
  flex-shrink: 0;
}
</style>
