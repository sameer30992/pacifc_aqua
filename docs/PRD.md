# Pacific Aqua Sales System — Product Requirements Document

| | |
| --- | --- |
| **Version** | 0.4 |
| **Date** | 6 Dec 2026 (Asia/Calcutta) |
| **Owner** | Sameer Roy / Pacific Aqua |
| **Status** | Draft — Rolling UX locked in HTML mockups (app/API sync follows) |
| **Apps** | (1) Mobile field app (2) Backend admin (laptop / shop PC) |

> **Sources:** Client call `R&B 2.m4a` (~56 min) → `docs/transcripts/rb2_call_summary.md`; Excel `39. Pacific Aqua.xlsx`; WhatsApp group delivery logs (diya / mila / liye); Rolling decisions Dec 2026.

---

## 1. Problem statement

Pacific Aqua runs field ops on a **WhatsApp group** and office books on **Excel**. That fails when:

- Field staff type free-text deliveries (`diya` / `mila` / payment) and pending dues get missed
- Next day’s crew gets told “already paid” because ₹ pending was never logged
- Owner spends **1–2 hours/day** re-entering WhatsApp into Excel
- Empty jars with customers and money udhari are not visible in one place
- Multi-crew routes mix customer lists; search/typing slows every stop
- Factory stock, attendance, expenses, and bills live in separate messy sheets

**Goal:** Replace WhatsApp+Excel with a **phone app for Field staff** and a **laptop admin** on one shared ledger. Excel becomes export-only.

**Ops model:** Deliveries run as **Rollings** — named area queues with a fixed customer sequence, a default **duo** (Driver + Helper labels on two Field staff), shared van load, and one-tap New Visit prefill. Mockups first; Vue/API sync later.

---

## 2. Product overview

| App | Audience | Device | Purpose |
| --- | --- | --- | --- |
| **Mobile field app** | Field staff (duo) | Android phone (web) | Rolling session: load van → queue visits → return; see dues & empty jars |
| **Backend admin** | Owner / office | Laptop / shop PC browser | Rollings, queues, duos, ledger, bills, inventory, day overrides |

**Deployment (agreed):** Local shop PC (~₹10–15k) acts as always-on server; mobiles sync to it; ~500 GB enough for years of text data; **daily backup**.

Both apps read/write the **same database**. Owner prefers **big-screen admin** for ledger/bills/inventory; Field staff use **mobile** only.

---

## 3. Personas

### P1 — Field staff (e.g. Tikesh, Himanshu, Deepak)

| | |
| --- | --- |
| **Role** | Field staff (day duo label: Driver or Helper) |
| **Device** | Android phone, 4G, sometimes offline |
| **Language** | Hindi / Hinglish primary |
| **Day** | Assigned to a Rolling → load van with partner → deliver queue stops (daily + day overrides) → return to plant |
| **Pain today** | Free-text WhatsApp; no view of prior pending; next boy gets lied to; slow typing |
| **Goals** | New Visit auto-fills next stop + daily products → Save in &lt;1 min; work offline; only see own duo’s rolling |
| **Primary app** | Mobile |

### P2 — Sameer · Owner / Admin

| | |
| --- | --- |
| **Role** | Admin / Owner |
| **Device** | Laptop in office / shop |
| **Language** | English + Hindi |
| **Day** | Defines rollings & queues; sets default duos; day product overrides; reviews P&S / vans / bills |
| **Pain today** | Re-typing WhatsApp into Excel; no live outstanding; bill prep manual |
| **Goals** | One clean ledger; parallel rollings (e.g. North/South); customer-wise monthly bill; factory inventory |
| **Primary app** | Backend (mobile optional for history) |

### P3 — Office accountant *(phase 2 optional)*

| | |
| --- | --- |
| **Role** | Accountant |
| **Device** | Desktop |
| **Goals** | Payments, month export without changing masters |
| **Primary app** | Backend (limited) |

### P4 — Customer / dealer *(no login in v1)*

Receives delivery + verbal/printed bill; needs correct qty, empties, and balance.

---

## 4. Users, roles & permissions

| Role | App | Create visit/sale | Edit | Manage masters | Rolling / duo | Bills / export | Inventory |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Field staff | Mobile | Own duo’s rolling visits | Own, same day* | Read customers/products | Load/deliver own rolling only | Own history | Van load (locked editor) + plant return |
| Admin / Owner | Backend (+ mobile optional) | Yes | Any | Yes | Create rollings, queues, default duos, day overrides | Yes | Yes — all rollings/vans |
| Accountant | Backend | No | Payments only | Read | Read | Yes | Read |

\*Same-day edit default — confirm if owner wants stricter lock.

**Duo labels (not login roles):** On a day’s rolling assignment, admin marks two Field staff as **Driver** and **Helper**. Same field app for both; isolation is by rolling/duo, not by label.

**Isolation:** Duo A cannot see Duo B’s van stock, queue, visits, or load UI. Admin sees all.

---

## 5. Use cases

### UC-01 — Login
Any user → phone/email + password → role-correct home.

### UC-02 — Field visit / New Sale (replaces WhatsApp) — **v1 core**
**Actor:** Field staff (on an open rolling session)  
**Flow:**

1. Open **New Visit** from Home (requires loaded rolling session)
2. App **auto-fills** next **pending** stop in the rolling queue + standing daily products (+ any day override)
3. Tap **Check Balance / Check Dues** if needed → money udhari + empty jars
4. Confirm or edit diya/mila lines; enter amount collected; optional remarks
5. **Save visit** (one tap when defaults are correct) → syncs (or queues offline)
6. Ad-hoc: change customer/products; next New Visit still resumes the **pending queue** (adhoc does not skip the next pending stop unless that stop was saved)

**Success:** Visit on duo history + admin ledger; outstanding & empties update; queue progress advances when a queue stop is saved.  
**Errors:** No customer; no lines; qty ≤ 0; amount paid &gt; billable total (if priced); visit blocked if van load locked by partner mid-edit (load screen only).

### UC-03 — Check Balance / Check Dues — **v1 core**
**Actor:** Field staff  
**Flow:** After customer is selected (auto or ad-hoc) → Check Balance → remaining money + empty jars + recent hisaab.  
**Success:** Crew knows what to collect before delivering.  
**Pain solved:** Missed WhatsApp ₹200 pending → next boy told “already paid”.

### UC-04 — Rolling queue (no search for daily stops) — **v1**
**Actor:** Field staff  
**Flow:** New Visit pre-fills next pending rolling customer; queue strip on Home shows remaining stops; search/change customer only for ad-hoc.  
**Success:** Daily stops without typing.

### UC-05 — Offline save + sync — **v1**
**Actor:** Field staff  
**Flow:** Save visit with no/poor network → stored on phone → auto-sync when online.  
**Success:** No data loss; admin sees visits after sync.

### UC-06 — Day override / order on a rolling customer — **v1**
**Actor:** Admin  
**Flow:** Set today’s product override on a customer who already sits on a rolling queue (e.g. daily child jar + extra normal jar). **No separate Field staff assign** — the rolling’s duo already owns the stop; override merges into the same New Visit prefill.  
**Success:** Duo sees combined qty on that stop.  
**Ops note:** **Standard Daily Rolling** = fixed queue, repeat every day, Driver required / Helper optional; new orders for customers already on that rolling **auto-merge** products/qty (no queue edit). **New Orders Rolling** = for a given day, customer list **auto-populated** from remaining today’s orders whose customers are **not** on any Standard Daily Rolling. Walk-ins remain ad-hoc mid-rolling.

### UC-07 — Customer-wise monthly bill / lekhajokha — **v1**
**Actor:** Admin  
**Flow:** Pick customer + month → see jars given, jars taken/empties, money pending, payments → **Generate Bill** (template overlay) → download / print (B/W OK).  
**Success:** Printable bill matches monthly summary.

### UC-08 — Sales ledger + outstanding drill-down — **v1**
**Actor:** Admin  
**Flow:** Month ledger → customer list with outstanding → click customer → full detail.  
**Success:** Replaces Excel P&S browsing.

### UC-09 — Factory / plant inventory — **v1**
**Actor:** Admin (+ helper lift log)  
**Flow:** Track product lifted from plant, delivered, payment collected (helper chittha); remaining factory stock (e.g. cartons/petis).  
**Success:** Owner knows stock left without Excel.

### UC-10 — Attendance, expenses, purchases — **v1 modules**
**Actor:** Admin  
**Flow:** Separate tabs (not one sheet): Attendance/Salary, Daily Expenses, Outside Purchases — Excel coverage, cleaner UX.

### UC-11 — Rolling session (plant → queue → plant) — **v1 core**
**Actor:** Field staff duo on one Rolling  
**Seamless flow (one rolling session for the duo):**

1. **Load at plant** — either duo member enters qty onto the van; **exclusive edit lock** — if one is editing, the other sees a warning and cannot edit until release → Start session (van stock = loaded)
2. **Deliver queue** — New Visit prefills next pending stop + daily/override products; Given / Empty back / money; Given reduces van full; empties + cash tallies on Home
3. **Return to plant** — app pre-fills expected **unsold full** (= loaded − given) and **empties collected**; confirm or adjust with reason → Submit → session closed; plant inventory updated

**Rules that make it seamless:**
- New Visit blocked until rolling session is loaded
- Home shows Load → Deliver → Return + queue progress (e.g. 3/12) + live van stock
- Return screen calculated from the same session
- Variance requires a note; admin sees variance on Rolling / Inventory
- Multiple rollings per day in parallel (e.g. North + South); each duo only sees their rolling

### UC-14 — Admin manages Rolling — **v1**
**Actor:** Admin  
**Flow:** Create/rename Rolling (area); set type **Standard Daily Rolling** or **New Orders Rolling**; for Standard Daily set **repeat every day** + Driver (required) + Helper (optional); maintain ordered customer queue (Standard) or accept auto leftover-order stops (New Orders); view today’s load / deliveries / P&S for all rollings.

### UC-12 — Language toggle (HI / EN)
Mobile primary labels switch; INR stays `en-IN`.

### UC-13 — Void / correct visit
Admin (helper same-day if allowed) → edit or void with reason; audit retained.

---

## 6. Functionalities (by area)

### 6.1 Authentication & access
- Login phone/email + password (v1)
- Role-based routing (mobile vs backend)
- Logout; session expiry; active/inactive users
- *(Later)* OTP login

### 6.2 Field visits / sales *(WhatsApp replacement)* — **v1**
- Customer-first New Sale / Visit
- Multi-product lines per visit
- Qty per product with bilingual labels: **Given** (दिया) = full jars left at customer; **Empty back** (मिला) = empty jars collected. Always show English + Hindi on the control so non-English helpers understand.
- Amount collected + payment mode (Cash / UPI / Bank / Credit)
- Payment status: Paid / Partial / Pending
- Remarks / extra detail
- Auto visit/invoice id (`PA-####`)
- Snapshot product name/rate on line
- List / filter own visits; detail + record further payment
- Share text optional (WhatsApp share still useful for customer SMS)

### 6.3 Check Balance / Dues on mobile — **v1**
- After customer select: outstanding **money** + **empty jars** (and other empties if tracked)
- Explicit **Check Balance / Check Dues** control
- Prior hisaab visible even when bill not yet generated

### 6.4 Rolling queues — **v1**
- Admin: Rolling master (**rolling name**)
  - **Standard Daily Rolling** — fixed ordered queue; **Repeat every day** switch; same Driver (+ optional Helper)
  - **New Orders Rolling** — for a date; stops **auto-populated** from leftover orders that day **not** on any Standard Daily Rolling
- Driver (Field staff) **required**; Helper **optional**
- Field: New Visit auto-fills next pending stop; ad-hoc change customer allowed
- Isolation: only own rolling’s queue/van/visits (solo driver or duo)

### 6.5 Offline sync — **v1**
- Queue creates/edits on device when offline
- Sync to local shop server when online
- Clear sync status on mobile (pending / synced / failed)

### 6.6 Day overrides & order rollings — **v1**
- Standing **daily products** on customer
- New order for tomorrow on a **Standard Daily** customer → products/qty **auto-update** that stop (admin does not change the rolling queue)
- Leftover one-offs (customers not on Standard Daily) → go into a **New Orders Rolling** for that day
- Mid-rolling walk-ins: ad-hoc customer change on New Visit

### 6.7 Customers
- CRUD; fields: name, phone, city/area, type, **rolling queue membership**, **standing daily lines**, notes
- Day override for a date
- Computed: money outstanding, empty-jar balance
- Customer statement / history (backend v1; mobile history nice-to-have)

### 6.8 Products
- Admin CRUD: name, category, unit, default rate, stock, active
- Products from Excel reality: Jar, Chilled, Pouch, bottles, Dispenser, etc.
- Mobile: select from catalog on visit

### 6.9 Payments & dues (admin)
- Dues queue: Partial + Pending
- Record payment against visit/sale
- Filter by helper, route, city, date
- Running outstanding per customer

### 6.10 Sales ledger & dashboard — **v1**
- Backend: month ledger; KPIs; charts
- Customer list with outstanding → drill-down
- Mobile Home: today’s own visits, collected, pending

### 6.11 Billing / lekhajokha — **v1**
- Customer + month summary: jars given, jars taken, money pending, payments
- **Bill Generate** from blank bill+seal/stamp template (client photo/scan)
- Overlay: name, phone, amounts, date, line details
- Download + print (B/W fine); optional download without print styling

### 6.12 Inventory / plant stock — **v1**
- Stock lifted from plant/godown
- Delivered vs collected (helper chittha rollup)
- Factory remaining stock
- Soft warnings optional

### 6.13 Attendance & salary *(Excel `ATT.`)* — **v1**
- Daily Present / Absent / Leave + wage/advance
- Month: days present, total paid, remaining payable
- Seed employees from sheet (Prakash, Deepak, Himanshu, Tikesh, Pankaj, Khillu, …)

### 6.14 Expenses & purchases — **v1**
- Daily expenses cash book (EMI, diesel, electric, office, …)
- Outside purchases (OTH PURCH + P&S purchase side)

### 6.15 Rolling session / van stock — **v1**
- Session lifecycle: `none` → `loaded` → `closed`
- Plant load entry shared by duo; **atomic edit lock** (one editor; partner warned + disabled)
- Live **van stock**: full left, empties in van, cash/UPI in hand (visible to both duo members only)
- Visits require open loaded session; Given cannot exceed van full left (warn or hard block)
- Plant return: expected unsold + empties prefilled; adjust + variance reason; close session
- Admin Rolling / Inventory: lift / given / return / variance per rolling session
- Parallel rollings same day (direction/area separation)

### 6.16 Local server & backup — **v1 infra**
- Shop PC as local server; mobiles point to it (LAN / VPN / tunnel TBD)
- Daily automated backup
- Text-heavy data; ~500 GB disk guidance from call

### 6.17 Users & audit
- Invite/deactivate; role **Field staff** / Admin / Accountant
- Default duo assignment on Rolling; Driver/Helper day labels
- Audit: createdBy / updatedBy / timestamps on visits & payments

### 6.18 Localization
- HI / EN on mobile primary screens
- Backend English-first (Hindi optional later)

---

## 7. Pages & screen specifications

### 7.1 Mobile field app

#### M0 — Login
Logo, phone/email, password, Login; language hint.

#### M1 — Home
Greeting; HI/EN; **Today’s rolling** card (name, duo partner, Load → Deliver → Return, queue progress e.g. 3/12); live van stock; **New Visit** (blocked if not loaded); remaining queue strip; recent visits; day-extras hint (merged into stops).

#### M1b — Load from plant
Product steppers for qty loaded (shared with duo); optional plant witness; **edit lock** banner if partner is editing; **Start rolling · van loaded**.

#### M1c — Return to plant
Trip summary (loaded / given / empties / cash); return unsold (expected prefilled); submit empties; variance note; **Submit to plant · close trip**.

#### M2 — New Sale / Visit — **redesigned for call**
| Item | Detail |
| --- | --- |
| **Purpose** | Replace WhatsApp diya/mila entry |
| **Elements** | Route customer list (default) + search; selected customer summary; **Check Balance / Check Dues** button/panel; product lines with **Given (दिया)** + **Empty back (मिला)** steppers; amount collected; payment mode; remarks; Save |
| **Actions** | Save (online or offline queue); Back |
| **Validation** | Customer required; ≥1 line; qtys ≥ 0 with at least one &gt; 0; amount ≥ 0 |

#### M3 — Check Balance / Dues panel
Money outstanding; empty jars outstanding; last few visits; “Record collection only” shortcut optional.

#### M4 — Sale success
Visit id, customer, totals, sync status; optional share; Back to Home.

#### M5 — My Visits / Sales
Today / Week / All; status chips; open detail → record payment / view dues.

#### M6 — Orders inbox
List of admin-assigned orders; tap → open New Sale with customer prefilled.

#### M7 — Customers
Search + route filter; outstanding + empties; add/edit (if allowed).

#### M8 — Products (read-only browse)
Rate/stock reference.

#### M9 — Bottom nav (v1)
Home · New Sale · My Visits · Orders · More (Customers / Products)

#### M10 — Sync status (More)
Pending queue count; last sync; retry failed.

---

### 7.2 Backend admin

#### B0 — Login → Dashboard

#### B1 — Dashboard
Month revenue, collected, pending, visit count; top product/route; charts; wages/expenses snapshots.

#### B2 — Sales ledger
Dense table: date, visit/invoice, customer, helper, products (diya/mila summary), total, paid, balance, mode, status, remarks.  
Filters: date, status, helper, route, search. Export CSV/XLSX.

#### B3 — Customer outstanding
List customers with outstanding amount + empty jars; click → statement (month lines + payments).

#### B4 — New Order
Customer, helper assignee, notes/products, Save → notify helper.

#### B5 — Billing
Customer + month picker → lekhajokha summary → Generate Bill → preview / download / print.  
Template management: upload blank bill+seal image.

#### B6 — Inventory / plant stock
Lift entries, deliveries vs collections, remaining stock by product.

#### B7 — Dues / collections
Partial/Pending work queue; record payment.

#### B8 — Customers / Products masters
CRUD; route assignment on customer; rates/stock on product.

#### B9 — Attendance
Daily P/A + pay (Excel ATT.).

#### B10 — Salary
Month wage cards from attendance pays.

#### B11 — Expenses
Cash issue/receive book.

#### B12 — Purchases
Outside purchase register.

#### B13 — Reports / export
Date range; Excel-parity presets; download.

#### B14 — Users & roles
Invite; role; route/helper mapping; active toggle.

#### B15 — Sidebar (v1 modules)
Dashboard · Sales ledger · Customers / Outstanding · Orders · Billing · Inventory · Dues · Products · Attendance · Salary · Expenses · Purchases · Reports · Users

---

## 8. Key end-to-end workflows

### Flow A — Field visit replaces WhatsApp
1. Helper opens New Sale → picks route customer  
2. Check Balance → sees ₹200 + 2 empty jars pending  
3. Logs 5 jar diya / 5 mila + collects ₹800  
4. Saves (offline OK) → syncs to shop server  
5. Owner sees visit on ledger; customer outstanding updates  

### Flow B — Admin order → helper notify
1. Owner creates New Order for “G R Electrical”, assigns Tikesh  
2. Tikesh gets mobile notification  
3. Opens → customer prefilled → completes visit  

### Flow C — Month bill
1. Owner opens Billing → customer + November  
2. Reviews jars given/taken, payments, pending  
3. Generate Bill from seal template → print B/W  

### Flow D — Day trip (seamless)
1. Tikesh at plant → Load 40 jar / 25 chilled → Start trip  
2. On route visits: Given reduces van; Empty back + cash accumulate on Home  
3. Back at plant → Return screen shows Expected unsold 18 jar + 22 empties  
4. Confirms submit → trip closed; plant stock + empties updated; admin sees chittha  

### Flow E — Blocked visit without load
1. Helper taps New Visit with no open trip  
2. App prompts Load from plant first  
3. After load, visits unlock  



---

## 9. Data model (high level)

### Visit / Sale
date, visitNo (`PA-####`), customerId (+ snapshot), fieldStaffId, rollingId, rollingSessionId, paymentMode, paymentStatus, amountPaid, remarks, syncStatus, status (Active/Void), audit fields

### Visit line
productId, productName snapshot, qtyDiya, qtyMila, rate, amount

### Customer
name, phone, city/area, type, notes → computed moneyDue, emptyJarsDue  
+ **CustomerDailyLine** (productId, qty) standing daily need  
+ **DailyOverride** (date, productId, qty) merges into that day’s stop

### Rolling
id, name (rolling name, editable), type (`STANDARD_DAILY` | `NEW_ORDERS`), repeatDaily (bool switch), forDate (New Orders), active

### RollingStop
rollingId, customerId, sortOrder (admin queue; New Orders auto from leftover orders)

### CrewAssignment
rollingId, date (optional for Standard Daily default), driverUserId (required), helperUserId (optional Field staff)

### RollingSession / van load
rollingId, date, status (`LOADED`|`CLOSED`), lines (product, qtyLifted, …), empties, **loadEditLock** (userId + heldAt)

### Product
name, category, unit, defaultRate, stock, active

### Order / day extras
Prefer DailyOverride on rolling customers; Order-queue rollings for admin-built PM stops; no separate worker assign when rolling duo exists

### Payment entry
visitId, amount, mode, paidAt, recordedBy

### Stock lift / inventory movement
date, productId, qty, from (Plant/Godown), rollingSessionId, fieldStaffId, notes

### Attendance / Expense / Purchase
As in Excel ATT., Daily Expenses, OTH PURCH

### User
name, phone, email, role (`FIELD_STAFF` | `ADMIN` | `ACCOUNTANT` | `SUPERADMIN`), active

---

## 10. Business rules

1. Visit/invoice numbers unique and monotonic.  
2. `paymentStatus` from amount paid vs total (Pending / Partial / Paid).  
3. Amount paid cannot exceed total.  
4. Empty-jar balance: prior empties + diya − mila (confirm exact jar cycle with owner). Empty (mila) is only for returnable jars (`unit=jar`); bottles, pouches, and accessories cannot record empty returns.  
5. Money outstanding: prior due + billable − collected.  
6. Voided visits excluded from revenue KPIs; kept for audit.  
7. Field staff see only own duo’s rolling visits/van/queue; Admin sees all.  
8. Rate changes do not alter past lines.  
9. Offline saves must sync exactly once (idempotent visit ids).  
10. Currency: INR (`en-IN`).  
11. Bill template overlays must not invent seal/stamp — use client-provided blank bill image.

---

## 11. Scope

### In scope — **v1 (call priority + Rolling mockups)**
- Mobile + Backend web apps on **local shop server**
- **Rolling:** area queues, default duos, parallel sessions, van load lock
- WhatsApp-replacement visit entry with **auto-fill next queue stop** + daily/override products
- Check Balance / empty jars + money dues
- Offline queue + sync
- Day overrides on rolling customers (no separate worker assign); PM order-queue rollings
- Sales ledger + customer outstanding drill-down
- Customer-wise monthly bill generate (template) + print/download
- Plant/factory inventory tied to rolling sessions
- Attendance, salary, expenses, purchases modules
- Roles: Field staff + Admin (+ Accountant)
- HI/EN on mobile
- Daily backup
- **HTML mockups first**; Vue/API implementation follows mockup approval

### Phase 2
- Mid-day plant top-up loads; GPS-assisted reorder (if ever needed)
- Native iOS/Android wrappers
- Full GST / e-invoice
- Customer self-service portal
- Accountant role build-out
- Personal loan / EMI “Challenge” tracker (owner finance)

### Out of scope
- Exact Excel clone UI (coverage yes, UX cleaner)
- AI parsing of WhatsApp chat as primary input (optional later; call preferred structured app)

---

## 12. Non-functional requirements

| Area | Target |
| --- | --- |
| Performance | Mobile save &lt; 2s on 4G when online; offline save instant |
| Sync | Reliable queue; conflict policy = last-write with audit (confirm) |
| Security | HTTPS if exposed; role checks on every API; LAN lock-down for shop PC |
| Availability | Shop PC always-on; daily backup |
| Localization | HI/EN mobile |
| Audit | Who created/edited each visit & payment |
| Browsers | Chrome/Safari mobile; Chrome/Edge desktop |
| Accessibility | Large tap targets (≥44px) |
| Disk | ~500 GB guidance sufficient for years of text data |

---

## 13. Milestones

| Milestone | Deliverable |
| --- | --- |
| **M0** | Discovery lock — Excel + `R&B 2.m4a` summary ✅ |
| **M1** | PRD v0.3 + static HTML mockups (Check Balance, Orders, Billing) ✅ |
| **M1b** | PRD v0.4 + Rolling mockups (queues, duos, Field staff, van lock, auto-fill visit) |
| **M2** | Vertical slice — auth, visit create (diya/mila), ledger on local server |
| **M3** | v1 — dues/empties, rolling queue, offline sync, day overrides, bill generate, inventory |
| **M4** | Harden — backups, Excel import history, accountant role |

---

## 14. Open questions

1. Exact empty-jar formula (diya/mila/chilled/pouch variants)?  
2. Bill template: one blank image for all, or per product type?  
3. Local server access from field: same Wi‑Fi only, or public tunnel/VPN?  
4. Push notifications: FCM/web push vs polling while shop PC is LAN-only?  
5. Can helpers edit yesterday’s visits?  
6. GST / HSN on v1 bills?  
7. Dealer vs retail pricing lists?  
8. Stock decrement on each diya in v1 — hard block or warning only?  

---

## 15. Acceptance criteria (v1)

- [ ] Field staff must Load rolling session before New Visit unlocks  
- [ ] Visits update live van stock (full left / empties / cash) shared by duo only  
- [ ] Van load edit lock: one editor; partner warned and blocked  
- [ ] Return screen prefills unsold + empties from the same session; close updates plant inventory  
- [ ] New Visit auto-fills next pending queue stop + daily/override products; Save in under 60 seconds  
- [ ] Ad-hoc customer change allowed; next New Visit resumes pending queue  
- [ ] Check Balance shows correct money + empty jars before save  
- [ ] Offline save syncs later and appears once on admin ledger  
- [ ] Day override on rolling customer needs no separate worker assign  
- [ ] Duo cannot see another duo’s rolling/van/visits; Admin can  
- [ ] Admin sees visit on ledger without Excel/WhatsApp  
- [ ] Customer monthly lekhajokha → Generate Bill → download/print  
- [ ] Inventory / Rolling shows plant lift vs remaining stock per session  
- [ ] Attendance / expenses / purchases usable as separate modules  
- [ ] HI/EN toggle works on mobile Home and New Visit  
- [ ] Daily backup job documented and runnable on shop PC  
- [ ] **Mockup review:** Rolling admin + field screens approved before Vue/API build  

---

## 16. Document history

| Ver | Date (IST) | Notes |
| --- | --- | --- |
| 0.1 | 22 Nov 2026 | Initial draft from kickoff intent |
| 0.2 | 22 Nov 2026 | Personas, use cases, page specs, Excel ATT/expenses/purchases |
| 0.3 | 27 Nov 2026 | Locked from `R&B 2.m4a` / `rb2_call_summary.md`: WhatsApp replace, Check Balance, route list, offline, order notify, local server, billing template, inventory, phased v1 vs rolling P2 |
| 0.4 | 6 Dec 2026 | Rolling UX: Field staff, area queues, default duos, van load lock, auto-fill New Visit, day overrides; HTML mockups first |
| 0.4.1 | 6 Dec 2026 | Labels: Standard Daily Rolling / New Orders Rolling; Helper optional; New Orders auto leftover stops; Standard repeats daily + auto product merge |

---

*Mockups: `index.html`, `mobile.html`, `backend.html`, `prd.html`. Call summary: `docs/transcripts/rb2_call_summary.md`.*
