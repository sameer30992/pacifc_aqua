/**
 * Prod load test for important page APIs (read-heavy + light write probes).
 * Usage: node scripts/load-test-prod.mjs
 * Env: LOAD_BASE LOAD_PHONE LOAD_PASS LOAD_C LOAD_MS
 */
import http from 'http'
import https from 'https'
import { writeFileSync } from 'fs'
import { resolve } from 'path'
import { performance } from 'perf_hooks'

const BASE = process.env.LOAD_BASE || 'http://130.210.16.168'
const PHONE = process.env.LOAD_PHONE || '9999999999'
const PASS = process.env.LOAD_PASS || 'admin123'
const CONCURRENCY = Number(process.env.LOAD_C || 6)
const DURATION_MS = Number(process.env.LOAD_MS || 10000)
const WARMUP = Number(process.env.LOAD_WARMUP || 2)

const baseUrl = new URL(BASE)
const transport = baseUrl.protocol === 'https:' ? https : http

function pct(sorted, p) {
  if (!sorted.length) return null
  const idx = Math.min(sorted.length - 1, Math.ceil((p / 100) * sorted.length) - 1)
  return sorted[idx]
}

function summarize(latenciesMs, ok, fail, bytes, startedAt, endedAt) {
  const sorted = [...latenciesMs].sort((a, b) => a - b)
  const elapsedSec = Math.max(0.001, (endedAt - startedAt) / 1000)
  const n = latenciesMs.length
  const sum = sorted.reduce((a, b) => a + b, 0)
  return {
    requests: n,
    ok,
    fail,
    rps: +(n / elapsedSec).toFixed(2),
    okRps: +(ok / elapsedSec).toFixed(2),
    avgMs: n ? +(sum / n).toFixed(1) : null,
    p50Ms: pct(sorted, 50),
    p95Ms: pct(sorted, 95),
    p99Ms: pct(sorted, 99),
    maxMs: sorted.length ? sorted[sorted.length - 1] : null,
    avgKb: n ? +((bytes / n) / 1024).toFixed(1) : null,
    elapsedSec: +elapsedSec.toFixed(2),
  }
}

function req(method, path, { token, body } = {}) {
  const payload = body !== undefined ? JSON.stringify(body) : null
  const headers = {
    Accept: 'application/json',
    Connection: 'keep-alive',
    'X-Requested-With': 'XMLHttpRequest',
  }
  if (token) headers.Authorization = `Bearer ${token}`
  if (payload) {
    headers['Content-Type'] = 'application/json'
    headers['Content-Length'] = Buffer.byteLength(payload)
  }

  return new Promise((resolvePromise) => {
    const t0 = performance.now()
    const opts = {
      protocol: baseUrl.protocol,
      hostname: baseUrl.hostname,
      port: baseUrl.port || (baseUrl.protocol === 'https:' ? 443 : 80),
      path,
      method,
      headers,
      timeout: 60000,
    }
    const request = transport.request(opts, (res) => {
      const chunks = []
      res.on('data', (c) => chunks.push(c))
      res.on('end', () => {
        const buf = Buffer.concat(chunks)
        resolvePromise({
          status: res.statusCode || 0,
          ms: Math.round(performance.now() - t0),
          bytes: buf.length,
          text: buf.toString('utf8'),
          err: null,
        })
      })
    })
    request.on('timeout', () => {
      request.destroy(new Error('timeout'))
    })
    request.on('error', (e) => {
      resolvePromise({
        status: 0,
        ms: Math.round(performance.now() - t0),
        bytes: 0,
        text: '',
        err: e.message || String(e),
      })
    })
    if (payload) request.write(payload)
    request.end()
  })
}

async function login() {
  const r = await req('POST', '/auth/login', {
    body: {
      phoneOrEmail: PHONE,
      password: PASS,
      appMode: 'ADMIN',
      returnTokens: true,
    },
  })
  if (r.status !== 200) {
    throw new Error(`Login failed HTTP ${r.status}: ${r.text.slice(0, 300)}`)
  }
  const data = JSON.parse(r.text)
  if (!data.accessToken) throw new Error('Login OK but no accessToken (returnTokens?)')
  return data
}

async function loadGet(name, path, token, { concurrency = CONCURRENCY, durationMs = DURATION_MS } = {}) {
  for (let i = 0; i < WARMUP; i++) await req('GET', path, { token })

  const latencies = []
  let ok = 0
  let fail = 0
  let bytes = 0
  let stop = false
  const startedAt = performance.now()
  const timer = setTimeout(() => {
    stop = true
  }, durationMs)

  async function worker() {
    while (!stop) {
      const r = await req('GET', path, { token })
      latencies.push(r.ms)
      bytes += r.bytes
      if (r.status >= 200 && r.status < 400) ok++
      else fail++
    }
  }

  await Promise.all(Array.from({ length: concurrency }, () => worker()))
  clearTimeout(timer)
  const endedAt = performance.now()
  return {
    name,
    method: 'GET',
    path,
    concurrency,
    ...summarize(latencies, ok, fail, bytes, startedAt, endedAt),
  }
}

async function timedOnce(name, method, path, token, body, samples = 15) {
  const latencies = []
  let ok = 0
  let fail = 0
  let bytes = 0
  const startedAt = performance.now()
  for (let i = 0; i < samples; i++) {
    const r = await req(method, path, { token, body })
    latencies.push(r.ms)
    bytes += r.bytes
    if (r.status >= 200 && r.status < 400) ok++
    else fail++
  }
  const endedAt = performance.now()
  return {
    name,
    method,
    path,
    concurrency: 1,
    note: `sequential x${samples}`,
    ...summarize(latencies, ok, fail, bytes, startedAt, endedAt),
  }
}

function printTable(rows) {
  const cols = [
    ['name', 26],
    ['method', 6],
    ['path', 44],
    ['rps', 8],
    ['p50', 7],
    ['p95', 7],
    ['p99', 7],
    ['avg', 7],
    ['max', 7],
    ['ok', 5],
    ['fail', 5],
    ['kb', 7],
  ]
  const line = cols.map(([c, w]) => c.padEnd(w)).join(' ')
  console.log(line)
  console.log('-'.repeat(line.length))
  for (const r of rows) {
    const vals = [
      String(r.name).slice(0, 26).padEnd(26),
      String(r.method).padEnd(6),
      String(r.path).slice(0, 44).padEnd(44),
      String(r.rps).padEnd(8),
      String(r.p50Ms ?? '-').padEnd(7),
      String(r.p95Ms ?? '-').padEnd(7),
      String(r.p99Ms ?? '-').padEnd(7),
      String(r.avgMs ?? '-').padEnd(7),
      String(r.maxMs ?? '-').padEnd(7),
      String(r.ok).padEnd(5),
      String(r.fail).padEnd(5),
      String(r.avgKb ?? '-').padEnd(7),
    ]
    console.log(vals.join(' '))
  }
}

function parse(r) {
  try {
    return JSON.parse(r.text)
  } catch {
    return null
  }
}

async function main() {
  console.log(`Base=${BASE} concurrency=${CONCURRENCY} duration=${DURATION_MS}ms`)
  const session = await login()
  const token = session.accessToken
  console.log(
    `Logged in as ${session.user?.name || session.user?.phone || 'user'} role=${session.user?.role}`,
  )

  const customersPage = await req('GET', '/customers?page=0&size=20', { token })
  const employeesPage = await req('GET', '/employees?page=0&size=10', { token })
  const visitsPage = await req('GET', '/visits?page=0&size=20', { token })
  const rollings = await req('GET', '/rollings', { token })
  const orders = await req('GET', '/orders', { token })
  const products = await req('GET', '/products?activeOnly=true', { token })

  const cust = parse(customersPage)
  const emp = parse(employeesPage)
  const vis = parse(visitsPage)
  const rolls = parse(rollings)
  const ords = parse(orders)
  const prods = parse(products)

  const customerId = cust?.content?.[0]?.id || cust?.[0]?.id
  const employeeId = emp?.content?.[0]?.id || emp?.[0]?.id
  const visitId = vis?.content?.[0]?.id || vis?.[0]?.id
  const rollingId = rolls?.[0]?.id
  const orderId = ords?.[0]?.id
  const productId = Array.isArray(prods) ? prods[0]?.id : prods?.content?.[0]?.id

  console.log(
    `IDs: customer=${customerId} employee=${employeeId} visit=${visitId} rolling=${rollingId} order=${orderId} product=${productId}`,
  )
  console.log(
    `Probe statuses: customers=${customersPage.status} employees=${employeesPage.status} visits=${visitsPage.status} rollings=${rollings.status} orders=${orders.status}`,
  )

  const getTargets = [
    ['dashboard.summary', '/dashboard/summary'],
    ['customers.list.page', '/customers?page=0&size=20'],
    ['customers.list.full', '/customers'],
    ['customers.syncMeta', '/customers/sync-meta'],
    ['employees.list.page', '/employees?page=0&size=10'],
    ['employees.list.full', '/employees'],
    ['employees.helpers', '/employees/helpers'],
    ['orders.list', '/orders'],
    ['orders.list.dueToday', '/orders?dueToday=true'],
    ['visits.list.page', '/visits?page=0&size=20'],
    ['rollings.list', '/rollings'],
    ['products.list.active', '/products?activeOnly=true'],
    ['products.list.all', '/products'],
    ['plantTrips.list', '/plant-trips'],
  ]

  if (customerId) {
    getTargets.push(['customers.get', `/customers/${customerId}`])
    getTargets.push(['billing.ledger', `/billing/customers/${customerId}/ledger?page=0&size=20`])
    getTargets.push(['billing.invoices', `/billing/customers/${customerId}/invoices`])
    getTargets.push(['rolling.dailyLines', `/rollings/customers/${customerId}/daily-lines`])
  }
  if (visitId) {
    getTargets.push(['visits.get', `/visits/${visitId}`])
    getTargets.push(['visits.audits', `/visits/${visitId}/audits`])
  }
  if (rollingId) getTargets.push(['rollings.get', `/rollings/${rollingId}`])
  getTargets.push(['products.psSummary', '/products/ps-summary'])

  const results = []
  for (const [name, path] of getTargets) {
    process.stdout.write(`Testing ${name} ... `)
    const row = await loadGet(name, path, token)
    results.push(row)
    console.log(`rps=${row.rps} p95=${row.p95Ms}ms fail=${row.fail} kb=${row.avgKb}`)
    await new Promise((r) => setTimeout(r, 1200))
  }

  if (customerId) {
    const cur = parse(await req('GET', `/customers/${customerId}`, { token }))
    if (cur) {
      const body = {
        name: cur.name,
        phone: cur.phone,
        cityArea: cur.cityArea,
        type: cur.type,
        cardNo: cur.cardNo,
        notes: cur.notes,
        routeHelperId: cur.routeHelperId,
        avatarPath: cur.avatarPath,
      }
      process.stdout.write('Testing customers.update (x15) ... ')
      const row = await timedOnce('customers.update', 'PUT', `/customers/${customerId}`, token, body)
      results.push(row)
      console.log(`p95=${row.p95Ms}ms fail=${row.fail}`)
    }
  }

  if (employeeId) {
    const cur = parse(await req('GET', `/employees?page=0&size=10`, { token }))
    const rowEmp = (cur?.content || []).find((e) => e.id === employeeId) || (cur || [])[0]
    // employees have no GET-by-id; skip update to avoid accidental field wipe
    if (rowEmp) {
      process.stdout.write('Testing employees.list.page (write-skip note) ... skipped\n')
    }
  }

  printTable(results)

  const out = {
    base: BASE,
    at: new Date().toISOString(),
    concurrency: CONCURRENCY,
    durationMs: DURATION_MS,
    shapeNote: 'VM.Standard.E2.1.Micro 1GB / ~50Mbps public',
    user: { role: session.user?.role, name: session.user?.name },
    results,
  }
  const outPath = resolve('docs/load-test-prod-results.json')
  writeFileSync(outPath, JSON.stringify(out, null, 2))
  console.log(`\nWrote ${outPath}`)

  const ranked = [...results].filter((r) => r.p95Ms != null).sort((a, b) => b.p95Ms - a.p95Ms)
  console.log('\nSlowest by p95:')
  for (const r of ranked.slice(0, 12)) {
    console.log(
      `  ${String(r.p95Ms).padStart(6)}ms  ${String(r.rps).padStart(6)} rps  ${r.method} ${r.path}  (${r.name})`,
    )
  }

  const byRps = [...results].filter((r) => r.method === 'GET').sort((a, b) => a.rps - b.rps)
  console.log('\nLowest throughput (GET):')
  for (const r of byRps.slice(0, 12)) {
    console.log(
      `  ${String(r.rps).padStart(6)} rps  p95=${String(r.p95Ms).padStart(5)}ms  ${r.path}  (${r.name})`,
    )
  }
}

main().catch((e) => {
  console.error(e)
  process.exit(1)
})
