// Browser system tests for Farm Tracker (Testing Plan sections 5.3 "End-to-end", "Usability",
// "Basic security" and TC-UI-001..003). Drives a locally installed Firefox through WebDriver BiDi.
//
// Prerequisites: API on :8080 against an empty test database, Vite on :5173.
// Run: npm run test:e2e   (FIREFOX_PATH, APP_URL, API_URL, E2E_OUT may be overridden)
import { mkdir, writeFile } from 'node:fs/promises'
import puppeteer from 'puppeteer-core'

const APP_URL = process.env.APP_URL ?? 'http://localhost:5173'
const API_URL = process.env.API_URL ?? 'http://localhost:8080/api'
const OUT = process.env.E2E_OUT ?? 'e2e-results'
const PASSWORD = 'Password123'
const RUN = Date.now().toString(36)
const userA = `tester-a-${RUN}`
const userB = `tester-b-${RUN}`

await mkdir(OUT, { recursive: true })
const browser = await puppeteer.launch({
  browser: 'firefox',
  executablePath: process.env.FIREFOX_PATH ?? '/usr/bin/firefox',
  headless: true,
})
const page = await browser.newPage()
await page.setViewport({ width: 1366, height: 768 })

const requests = []
page.on('request', (request) => requests.push({ method: request.method(), url: request.url() }))
let confirmAnswer = true
const dialogs = []
page.on('dialog', async (dialog) => {
  dialogs.push(dialog.message())
  if (confirmAnswer) await dialog.accept()
  else await dialog.dismiss()
})

const results = []
async function test(id, name, body) {
  const started = Date.now()
  try {
    const detail = await body()
    results.push({ id, name, status: 'PASS', detail: detail ?? '', ms: Date.now() - started })
  } catch (error) {
    results.push({ id, name, status: 'FAIL', detail: String(error?.message ?? error), ms: Date.now() - started })
    await shot(`${id}-failure`)
  }
  const last = results.at(-1)
  console.log(`${last.status}  ${id}  ${name}${last.detail ? `  -- ${last.detail}` : ''}`)
}

function expect(condition, message) {
  if (!condition) throw new Error(message)
}

const pause = (ms) => new Promise((resolve) => setTimeout(resolve, ms))
const shot = (name) => page.screenshot({ path: `${OUT}/${name}.png`, fullPage: false }).catch(() => {})
const bodyText = () => page.evaluate(() => document.body.innerText)

async function waitForText(text, timeout = 8000) {
  await page.waitForFunction((t) => document.body.innerText.includes(t), { timeout }, text)
}

async function waitForNoText(text, timeout = 8000) {
  await page.waitForFunction((t) => !document.body.innerText.includes(t), { timeout }, text)
}

/** Clicks the first visible button whose text or title contains `label`, optionally inside `scope`. */
async function click(label, scope = 'body', nth = 0) {
  const handle = await page.waitForFunction(
    (text, scopeSelector, index) => {
      const root = document.querySelector(scopeSelector)
      if (!root) return null
      const matches = [...root.querySelectorAll('button')].filter((button) => {
        const box = button.getBoundingClientRect()
        const visible = box.width > 0 && box.height > 0
        return visible && !button.disabled &&
          ((button.textContent ?? '').trim().includes(text) || button.title === text)
      })
      return matches[index] ?? null
    },
    { timeout: 8000 },
    label, scope, nth,
  )
  try {
    await handle.asElement().click()
  } catch (error) {
    throw new Error(`could not click "${label}": ${error.message}`)
  }
}

/** Sets a React-controlled input/select value the way a user edit would. */
async function setValue(selector, value) {
  await page.waitForSelector(selector, { timeout: 8000 })
  await page.evaluate((sel, next) => {
    const element = document.querySelector(sel)
    const proto = element.tagName === 'SELECT' ? HTMLSelectElement.prototype : HTMLInputElement.prototype
    Object.getOwnPropertyDescriptor(proto, 'value').set.call(element, next)
    element.dispatchEvent(new Event(element.tagName === 'SELECT' ? 'change' : 'input', { bubbles: true }))
  }, selector, value)
}

async function fillDialog(values) {
  for (const [name, value] of Object.entries(values)) await setValue(`.record-dialog [name="${name}"]`, value)
}

/** Saves the open dialog and waits until it closes (and data reloads) or shows an error. */
async function submitDialog() {
  await click('Save', '.record-dialog')
  await page.waitForFunction(() => {
    const dialog = document.querySelector('.record-dialog')
    const failed = dialog?.querySelector('[role="alert"]')
    return failed || (!dialog && !document.querySelector('.loading-line'))
  }, { timeout: 8000 })
  await pause(300)
}

async function clearSession() {
  await page.goto(APP_URL, { waitUntil: 'load' })
  await page.evaluate(() => localStorage.clear())
}

async function openView(label) {
  const mobile = await page.evaluate(() => window.innerWidth <= 820)
  if (mobile) {
    await click('Open navigation')
    await pause(450) // let the slide-in drawer finish its transition
  }
  await click(label, '.main-nav')
  await page.waitForFunction(() => !document.querySelector('.loading-line'), { timeout: 8000 })
  await pause(250)
}

async function signIn(identifier) {
  await clearSession()
  await page.goto(APP_URL, { waitUntil: 'load' })
  await waitForText('Welcome back.')
  await setValue('input[name="identifier"]', identifier)
  await setValue('input[name="password"]', PASSWORD)
  await click('Sign in to your farm')
  await waitForText('FARM MANAGEMENT')
}

async function signOutIfNeeded() {
  const signedIn = await page.evaluate(() => Boolean(localStorage.getItem('farm-token')))
  if (signedIn) {
    // on small screens the sign-out control lives in the slide-in navigation drawer
    if (await page.evaluate(() => window.innerWidth <= 820)) {
      await click('Open navigation')
      await pause(450)
    }
    await click('Sign out')
    await waitForText('Welcome back.')
  }
}

async function apiFetch(path, token) {
  const response = await fetch(`${API_URL}${path}`, { headers: token ? { Authorization: `Bearer ${token}` } : {} })
  return { status: response.status, body: await response.text() }
}

const metric = (label) => page.evaluate((name) => {
  const card = [...document.querySelectorAll('.metric-card')]
    .find((item) => item.querySelector('.metric-label')?.textContent?.trim() === name)
  return card?.querySelector('.metric-value')?.textContent?.trim()
}, label)

/** An error is usable only if it is on screen and not covered by another layer such as a modal backdrop. */
const visibleAlert = () => page.evaluate(() => {
  const alerts = [...document.querySelectorAll('[role="alert"]')]
  for (const alert of alerts) {
    const box = alert.getBoundingClientRect()
    if (box.width === 0 || box.height === 0) continue
    const x = box.left + Math.min(box.width / 2, 40)
    const y = box.top + box.height / 2
    const top = document.elementFromPoint(x, y)
    const onScreen = y >= 0 && y <= window.innerHeight
    return {
      text: alert.textContent.trim(),
      unobstructed: onScreen && Boolean(top && (alert === top || alert.contains(top))),
      insideDialog: Boolean(alert.closest('.record-dialog')),
    }
  }
  return null
})

// --------------------------------------------------------------------------- workflows

await test('ST-001', 'Register tester-a through the UI and return to sign-in (TC-AUTH-001)', async () => {
  await page.goto(APP_URL, { waitUntil: 'load' })
  await waitForText('Welcome back.')
  await shot('ST-001-login-desktop')
  await click('Create account')
  await setValue('input[name="username"]', userA)
  await setValue('input[name="email"]', `${userA}@example.com`)
  await setValue('input[name="password"]', PASSWORD)
  await click('Create your account')
  await waitForText('Account created')
  const identifier = await page.$eval('input[name="identifier"]', (input) => input.value)
  expect(identifier === userA, `identifier prefilled with ${identifier}`)
})

await test('ST-002', 'Short password shows a readable validation error (TC-AUTH-003, TC-UI-002)', async () => {
  await click('Create account')
  await setValue('input[name="username"]', 'invalid-user')
  await setValue('input[name="email"]', `invalid-${RUN}@example.com`)
  await setValue('input[name="password"]', 'short')
  await click('Create your account')
  await page.waitForSelector('.auth-error', { timeout: 8000 })
  const alert = await visibleAlert()
  await shot('ST-002-register-validation')
  expect(alert?.unobstructed, 'error is visible')
  expect(/password/i.test(alert.text), `message names the password field: "${alert.text}"`)
  expect(!/exception|trace|sql/i.test(alert.text), 'no technical details')
  await click('Sign in')
  return alert.text
})

await test('ST-003', 'Wrong password is rejected with a readable message (TC-AUTH-006)', async () => {
  await setValue('input[name="identifier"]', userA)
  await setValue('input[name="password"]', 'WrongPass999')
  await click('Sign in to your farm')
  await page.waitForSelector('.auth-error', { timeout: 8000 })
  const text = await page.$eval('.auth-error', (element) => element.textContent.trim())
  expect(/invalid/i.test(text), `message explains the failure: "${text}"`)
  expect(!(await page.evaluate(() => localStorage.getItem('farm-token'))), 'no token stored')
  return text
})

await test('ST-004', 'Sign in by keyboard only and see the empty dashboard (TC-AUTH-004, TC-DASH-001)', async () => {
  await page.goto(APP_URL, { waitUntil: 'load' })
  await waitForText('Welcome back.')
  await page.click('input[name="identifier"]', { count: 3 })
  await page.keyboard.type(userA)
  await page.keyboard.press('Tab')
  await page.keyboard.type(PASSWORD)
  await page.keyboard.press('Enter')
  await waitForText('No data yet')
  await shot('ST-004-empty-dashboard')
  expect((await metric('Registered fields')) === '0', 'field count is 0')
  expect((await bodyText()).includes('Add your first field'), 'first-run guidance shown')
})

await test('ST-005', 'Add, edit, and search fields (TC-FIELD-001, TC-FIELD-003)', async () => {
  await click('Add your first field')
  await fillDialog({ name: 'North Field', location: 'Hillside', sizeHectares: '2.50', soilType: 'Loam' })
  await submitDialog()
  await waitForText('Registered fields')
  await openView('Fields')
  await waitForText('North Field')
  await click('Add field')
  await fillDialog({ name: 'Greenhouse 1', location: 'Yard', sizeHectares: '0.01', soilType: 'Compost' })
  await submitDialog()
  await waitForText('Greenhouse 1')
  // edit the Greenhouse row (newest first)
  await click('Edit record', 'tbody', 0)
  await fillDialog({ location: 'Back yard', soilType: 'Peat' })
  await submitDialog()
  await waitForText('Back yard')
  await setValue('.search-box input', 'green')
  await pause(200)
  const rows = await page.$$eval('tbody tr', (trs) => trs.map((tr) => tr.innerText))
  expect(rows.length === 1 && rows[0].includes('Greenhouse 1'), `search shows only Greenhouse 1: ${rows.length} rows`)
  await setValue('.search-box input', '')
  await shot('ST-005-fields')
})

await test('ST-006', 'Add and edit a crop, then reject reversed dates in the dialog (TC-CROP-001..003, TC-UI-002)', async () => {
  await openView('Crops')
  await click('Add crop')
  const fieldOptions = await page.$$eval('.record-dialog select[name="fieldId"] option', (options) =>
    options.map((option) => [option.value, option.textContent]))
  const north = fieldOptions.find(([, label]) => label.includes('North Field'))[0]
  await fillDialog({ fieldId: north, name: 'Maize', type: 'Hybrid', plantingDate: '2026-03-01',
    expectedHarvestDate: '2026-07-01', status: 'PLANTED' })
  await submitDialog()
  await waitForText('Maize')
  await click('Add crop')
  await fillDialog({ fieldId: north, name: 'Beans', type: 'Climbing', plantingDate: '2026-05-10',
    expectedHarvestDate: '2026-05-09', status: 'PLANTED' })
  await submitDialog()
  await page.waitForSelector('[role="alert"]', { timeout: 8000 })
  const alert = await visibleAlert()
  await shot('ST-006-crop-date-error')
  expect(alert && /earlier than the planting date/.test(alert.text), `clear date message: "${alert?.text}"`)
  expect(alert.unobstructed, 'error is visible above the open dialog (not hidden behind the backdrop)')
  return alert.text
})

await test('ST-006b', 'Correct the crop dates and edit the crop status (TC-CROP-003)', async () => {
  if (!(await page.$('.record-dialog'))) await click('Add crop')
  const fieldOptions = await page.$$eval('.record-dialog select[name="fieldId"] option', (options) =>
    options.map((option) => [option.value, option.textContent]))
  const north = fieldOptions.find(([, label]) => label.includes('North Field'))[0]
  await fillDialog({ fieldId: north, name: 'Beans', type: 'Climbing', plantingDate: '2026-05-10',
    expectedHarvestDate: '2026-09-01', status: 'PLANTED' })
  await submitDialog()
  await waitForText('Beans')
  await click('Edit record', 'tbody', 0)
  await fillDialog({ status: 'GROWING' })
  await submitDialog()
  const row = await page.$$eval('tbody tr', (trs) => trs.find((tr) => tr.innerText.includes('Beans'))?.innerText)
  expect(/growing/i.test(row ?? ''), `Beans row shows GROWING: ${row}`)
})

await test('ST-007', 'Record a harvest and two expenses (TC-HRV-001, TC-EXP-001)', async () => {
  await openView('Harvests')
  await waitForText('Maize')
  const buttons = await page.$$eval('button', (list) => list.map((button) => button.innerText.trim()))
  expect(buttons.some((text) => text.includes('Record yield')), 'record yield offered')
  // Maize is the older crop: in the pending list order it is the last "Record yield" button
  const pending = await page.$$eval('button', (list) =>
    list.filter((button) => button.innerText.includes('Record yield')).map((button) => button.parentElement.innerText))
  const maizeIndex = pending.findIndex((text) => text.includes('Maize'))
  await click('Record yield', 'body', maizeIndex)
  await fillDialog({ harvestDate: '2026-07-02', yieldQuantity: '125.50', unit: 'KG' })
  await submitDialog()
  await waitForText('125.50')
  await openView('Expenses')
  const cropButtons = await page.$$eval('.expense-crop-button', (list) => list.map((button) => button.innerText))
  await click(cropButtons.find((text) => text.includes('Maize')).split('\n')[0].trim(), '.main-panel')
  await fillDialog({ category: 'SEEDS', amount: '10.00', expenseDate: '2026-03-01' })
  await submitDialog()
  await waitForText('10.00')
  await click(cropButtons.find((text) => text.includes('Beans')).split('\n')[0].trim(), '.main-panel')
  await fillDialog({ category: 'FERTILIZER', amount: '125.75', expenseDate: '2026-05-12' })
  await submitDialog()
  await waitForText('125.75')
  await shot('ST-007-expenses')
})

await test('ST-008', 'Dashboard figures match the entered data (TC-DASH-002, TC-EXP-003)', async () => {
  await openView('Overview')
  await waitForText('Registered fields')
  await pause(300)
  const values = {
    fields: await metric('Registered fields'),
    active: await metric('Active crops'),
    harvested: await metric('Harvested crops'),
    expenses: await metric('Total expenses'),
  }
  await shot('ST-008-dashboard')
  expect(values.fields === '2', `fields ${values.fields}`)
  expect(values.active === '1', `active ${values.active}`)
  expect(values.harvested === '1', `harvested ${values.harvested}`)
  expect(values.expenses === '135.75', `expenses ${values.expenses}`)
  const text = await bodyText()
  expect(text.includes('125.50'), 'Maize yield shown in crop summary')
  return JSON.stringify(values)
})

await test('ST-009', 'Livestock add, edit, search, and delete (TC-LIV-001, TC-LIV-003, TC-LIV-004)', async () => {
  await openView('Livestock')
  await click('Add record')
  const fieldOptions = await page.$$eval('.record-dialog select[name="fieldId"] option', (options) =>
    options.map((option) => [option.value, option.textContent]))
  const north = fieldOptions.find(([, label]) => label.includes('North Field'))[0]
  await fillDialog({ type: 'Goat', count: '25', healthStatus: 'Healthy', fieldId: north })
  await submitDialog()
  await waitForText('Goat')
  await click('Edit record', 'tbody', 0)
  await fillDialog({ type: 'Sheep', count: '1', healthStatus: 'Under treatment' })
  await submitDialog()
  await waitForText('Under treatment')
  await setValue('.search-box input', 'sheep')
  await pause(200)
  expect((await page.$$('tbody tr')).length === 1, 'search finds the sheep record')
  await setValue('.search-box input', '')
  confirmAnswer = true
  const before = requests.length
  await click('Delete record', 'tbody', 0)
  await waitForNoText('Under treatment')
  expect(requests.slice(before).some((r) => r.method === 'DELETE' && r.url.includes('/livestock/')),
    'DELETE request sent after confirming')
})

await test('ST-010', 'Cancelling a delete confirmation keeps the record and sends no DELETE (TC-UI-003)', async () => {
  await openView('Crops')
  confirmAnswer = false
  const before = requests.length
  const dialogsBefore = dialogs.length
  await click('Delete record', 'tbody', 0)
  await pause(800)
  confirmAnswer = true
  expect(dialogs.length === dialogsBefore + 1, 'a confirmation was shown')
  expect(!requests.slice(before).some((r) => r.method === 'DELETE'), 'no DELETE request was sent')
  expect((await bodyText()).includes('Beans'), 'crop still listed')
  return dialogs.at(-1)
})

await test('ST-011', 'Deleting a field that has crops is refused with a clear message (TC-FIELD-005)', async () => {
  await openView('Fields')
  const rows = await page.$$eval('tbody tr', (trs) => trs.map((tr) => tr.innerText))
  const northIndex = rows.findIndex((row) => row.includes('North Field'))
  await click('Delete record', 'tbody', northIndex)
  await page.waitForSelector('[role="alert"]', { timeout: 8000 })
  const alert = await visibleAlert()
  await shot('ST-011-field-delete-refused')
  expect(/remove its crops/i.test(alert?.text ?? ''), `message: "${alert?.text}"`)
  expect((await bodyText()).includes('North Field'), 'field still listed')
  expect(dialogs.at(-1).includes('remove them first'), 'confirmation warned about crops (REQ-2.4)')
  return alert.text
})

await test('ST-012', 'Delete a crop and confirm its harvest and expenses disappear (TC-CROP-004)', async () => {
  await openView('Crops')
  const rows = await page.$$eval('tbody tr', (trs) => trs.map((tr) => tr.innerText))
  await click('Delete record', 'tbody', rows.findIndex((row) => row.includes('Maize')))
  await waitForNoText('Maize')
  await openView('Overview')
  await pause(300)
  const expenses = await metric('Total expenses')
  expect(expenses === '125.75', `dashboard expenses now ${expenses}`)
  expect((await metric('Harvested crops')) === '0', 'harvested count back to 0')
})

await test('ST-013', 'Sign out removes the token and protected API calls return 401 (TC-AUTH-007)', async () => {
  const token = await page.evaluate(() => localStorage.getItem('farm-token'))
  await click('Sign out')
  await waitForText('Welcome back.')
  const after = await page.evaluate(() => [localStorage.getItem('farm-token'), localStorage.getItem('farm-account')])
  expect(after[0] === null && after[1] === null, 'token and account removed from storage')
  const response = await apiFetch('/fields', null)
  expect(response.status === 401, `request without token returned ${response.status}`)
  const [head, claims, signature] = token.split('.')
  const flipped = signature.slice(0, 10) + (signature[10] === 'A' ? 'B' : 'A') + signature.slice(11)
  expect((await apiFetch('/fields', `${head}.${claims}.${flipped}`)).status === 401, 'tampered signature rejected')
  const forged = Buffer.from(JSON.stringify({ sub: userB })).toString('base64url')
  expect((await apiFetch('/fields', `${head}.${forged}.${signature}`)).status === 401, 'forged claims rejected')
})

await test('ST-014', 'Expired or invalid stored token returns the user to sign-in (TC-AUTH-008)', async () => {
  await page.evaluate((name) => {
    localStorage.setItem('farm-token', 'expired.or.invalid')
    localStorage.setItem('farm-account', JSON.stringify({ token: 'expired.or.invalid', username: name, email: '' }))
  }, userA)
  await page.goto(APP_URL, { waitUntil: 'load' })
  await waitForText('Welcome back.', 8000)
  expect(!(await page.evaluate(() => localStorage.getItem('farm-token'))), 'invalid token cleared')
})

await test('ST-015', 'Second account sees none of tester-a\'s data (TC-ISO-001)', async () => {
  await clearSession()
  await page.goto(APP_URL, { waitUntil: 'load' })
  await click('Create account')
  await setValue('input[name="username"]', userB)
  await setValue('input[name="email"]', `${userB}@example.com`)
  await setValue('input[name="password"]', PASSWORD)
  await click('Create your account')
  await waitForText('Account created')
  await signIn(`${userB}@example.com`)
  await waitForText('No data yet')
  for (const view of ['Fields', 'Crops', 'Livestock']) {
    await openView(view)
    await setValue('.search-box input', 'North')
    await pause(200)
    const text = await bodyText()
    expect(!text.includes('North Field') && !text.includes('Beans'), `${view} leaks tester-a data`)
    await setValue('.search-box input', '')
  }
  await signOutIfNeeded()
})

// ------------------------------------------------------------------------ layout checks

async function layoutCheck(label, width, height) {
  await page.setViewport({ width, height })
  await signIn(userA)
  const findings = []
  const notes = []
  for (const view of ['Overview', 'Fields', 'Crops', 'Harvests', 'Expenses', 'Livestock']) {
    await openView(view)
    await pause(250)
    const state = await page.evaluate(() => {
      const overflow = document.documentElement.scrollWidth - window.innerWidth
      const primary = [...document.querySelectorAll('.heading-action .primary-button, .mobile-menu, .profile-logout')]
      const drawerClosed = window.innerWidth <= 820 && !document.querySelector('.sidebar-open')
      const offscreen = primary.filter((element) => {
        // controls inside the closed slide-in drawer are reached through the menu button instead
        if (drawerClosed && element.closest('.sidebar')) return false
        const box = element.getBoundingClientRect()
        const style = getComputedStyle(element)
        if (style.display === 'none' || box.width === 0) return false
        return box.right > window.innerWidth + 1 || box.left < -1
      }).map((element) => element.textContent.trim() || element.title)
      const heading = document.querySelector('.page-heading h1').getBoundingClientRect()
      const rowActions = [...document.querySelectorAll('tbody .row-icon')]
      const hiddenRowActions = rowActions.filter((element) =>
        element.getBoundingClientRect().right > window.innerWidth + 1).length
      return { overflow, offscreen, rowActions: rowActions.length, hiddenRowActions,
        headingVisible: heading.width > 0 && heading.right <= window.innerWidth + 1 }
    })
    await shot(`${label}-${view.toLowerCase()}`)
    if (state.overflow > 1) findings.push(`${view}: page scrolls horizontally by ${state.overflow}px`)
    if (state.offscreen.length) findings.push(`${view}: off-screen controls ${state.offscreen.join(', ')}`)
    if (!state.headingVisible) findings.push(`${view}: heading cut off`)
    if (state.hiddenRowActions) {
      notes.push(`${view}: ${state.hiddenRowActions}/${state.rowActions} row actions start off-screen (reachable by scrolling the table)`)
    }
  }
  // the add-field dialog must fit and keep its actions reachable
  await openView('Fields')
  await click('Add field')
  const dialog = await page.evaluate(() => {
    const box = document.querySelector('.record-dialog').getBoundingClientRect()
    const save = [...document.querySelectorAll('.record-dialog button')].find((b) => b.textContent.includes('Save'))
    save.scrollIntoView()
    const saveBox = save.getBoundingClientRect()
    return { fits: box.right <= window.innerWidth + 1 && box.left >= -1, saveVisible: saveBox.bottom <= window.innerHeight }
  })
  await shot(`${label}-dialog`)
  await click('Cancel', '.record-dialog')
  if (!dialog.fits || !dialog.saveVisible) findings.push('Add field dialog does not fit the screen')
  await signOutIfNeeded()
  expect(findings.length === 0, [...findings, ...notes].join('; '))
  return notes.join('; ')
}

await test('ST-016', 'Laptop layout 1366x768: no overflow and primary actions visible (TC-UI-001)', () =>
  layoutCheck('ST-016-laptop', 1366, 768))
await test('ST-017', 'Small screen 375x812: no overflow and primary actions reachable (TC-UI-001)', () =>
  layoutCheck('ST-017-mobile', 375, 812))
await test('ST-018', 'Mobile sign-in screen renders without horizontal scroll (TC-UI-001)', async () => {
  await page.setViewport({ width: 375, height: 812 })
  await clearSession()
  await page.goto(APP_URL, { waitUntil: 'load' })
  await waitForText('Welcome back.')
  await shot('ST-018-login-mobile')
  const overflow = await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth)
  expect(overflow <= 1, `scrolls horizontally by ${overflow}px`)
})

await browser.close()
await writeFile(`${OUT}/results.json`, JSON.stringify({ runAt: new Date().toISOString(), results }, null, 2))
const failed = results.filter((result) => result.status !== 'PASS').length
console.log(`\n${results.length - failed}/${results.length} system tests passed`)
process.exit(failed ? 1 : 0)
