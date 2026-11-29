import { test, expect, type Page } from '@playwright/test'
import { NOW, A, mockCheongyak, fulfillJson, DEFAULT_APPLICANT, type JudgeRequestBody } from './fixtures/cheongyak'

// 청약 화면 상호작용. API 는 전부 가짜 응답이라 백엔드 없이 돈다
test.use({ timezoneId: 'Asia/Seoul' })
test.beforeEach(async ({ page }) => {
  await page.clock.setFixedTime(new Date(NOW))
})

const cards = (page: Page) => page.locator('button[aria-expanded]')
const card = (page: Page, name: string) => page.locator('button[aria-expanded]', { hasText: name })
const countLine = (page: Page) => page.getByText(/건 \(조건 맞는 공고 \d+건 중\)/)
const chip = (page: Page, group: string, label: string) =>
  page.getByRole('group', { name: group }).getByRole('button', { name: label, exact: true })
const isJudge = (r: { url(): string; method(): string }) => r.url().includes('/api/cheongyak/judge') && r.method() === 'POST'

/** 수화가 끝나고 첫 판정까지 받은 상태로 연다 */
async function openPage(page: Page) {
  await page.goto('/cheongyak', { waitUntil: 'domcontentloaded' })
  await expect(countLine(page)).toBeVisible()
  await expect(countLine(page)).not.toContainText('판정 중')
}

test('S1 슬롯 이름이 새로고침 뒤에도 남는다', async ({ page }) => {
  await mockCheongyak(page)
  await openPage(page)
  await page.locator('#slot-name').fill('우리 집')
  const slot1 = page.getByRole('button', { name: /^SLOT 1/ })
  await expect(slot1).toContainText('우리 집')
  await expect(slot1).toContainText('서울 · 통장 62개월 · 수도권')
  await expect(page.getByText('슬롯 1 에 자동 저장 중')).toBeVisible()

  await page.reload({ waitUntil: 'domcontentloaded' })
  await expect(countLine(page)).not.toContainText('판정 중')
  expect(await page.evaluate(() => Date.now())).toBe(Date.parse(NOW))
  await expect(page.locator('#slot-name')).toHaveValue('우리 집')
  await expect(slot1).toHaveAttribute('aria-pressed', 'true')
  const slots = await page.evaluate(() => JSON.parse(localStorage.getItem('cheongyak-slots')!))
  expect(slots[0].name).toBe('우리 집')
  expect(slots.slice(1)).toEqual([null, null, null, null])
})

test('S2a 조건 하나를 바꾸면 300ms 뒤 /judge 가 그 값으로 한 번 나간다', async ({ page }) => {
  const mock = await mockCheongyak(page)
  await openPage(page)
  expect(mock.judgeBodies).toHaveLength(1)
  expect(mock.judgeBodies[0].applicant).toEqual(DEFAULT_APPLICANT)

  const sent = page.waitForRequest(isJudge)
  const t0 = Date.now() // 시험 프로세스 시계. 브라우저 가짜 시계와 무관하다
  await page.locator('#c-acct').fill('120')
  const req = await sent
  expect(Date.now() - t0).toBeGreaterThanOrEqual(280) // 아래로만 본다. 위쪽 한도는 CI 속도에 흔들린다
  expect((req.postDataJSON() as JudgeRequestBody).applicant.accountMonths).toBe(120)

  await page.waitForTimeout(600) // 더 나가는 요청이 없는지 본다
  expect(mock.judgeBodies).toHaveLength(2)
})

test('S2b 빠르게 여러 번 바꾸면 마지막 값으로 한 번만 나간다', async ({ page }) => {
  const mock = await mockCheongyak(page)
  await openPage(page)
  const acct = page.locator('#c-acct')
  await acct.press('ControlOrMeta+a')
  await acct.pressSequentially('120', { delay: 50 }) // 1 → 12 → 120, 간격 50ms 는 300ms 안
  await expect.poll(() => mock.judgeBodies.length).toBe(2)
  await page.waitForTimeout(600)
  expect(mock.judgeBodies.slice(1).map((b) => b.applicant.accountMonths)).toEqual([120])
})

test('S3 필터 칩을 누르면 aria-pressed 가 바뀌고 카드 수가 준다', async ({ page }) => {
  const mock = await mockCheongyak(page)
  await openPage(page)
  await expect(cards(page)).toHaveCount(2)
  const before = [mock.noticeUrls.length, mock.judgeBodies.length]

  await chip(page, '종류', 'APT 민영').click()
  await expect(chip(page, '종류', 'APT 민영')).toHaveAttribute('aria-pressed', 'true')
  await expect(chip(page, '종류', '전체')).toHaveAttribute('aria-pressed', 'false')
  await expect(cards(page)).toHaveCount(1)
  await expect(card(page, 'e2e 서울 민영')).toBeVisible()
  await expect(card(page, 'e2e 경기 국민')).toHaveCount(0)
  await expect(countLine(page)).toContainText('1건 (조건 맞는 공고 1건 중)')

  await page.waitForTimeout(600) // 화면 거르기 칩은 요청을 안 낸다
  expect([mock.noticeUrls.length, mock.judgeBodies.length]).toEqual(before)
})

test('S4 카드를 펼치면 aria-expanded=true 가 되고 주택형을 고를 수 있다', async ({ page }) => {
  await mockCheongyak(page)
  await openPage(page)
  const a = card(page, A.houseNm)
  await a.click()
  await expect(a).toHaveAttribute('aria-expanded', 'true')
  await expect(card(page, 'e2e 경기 국민')).toHaveAttribute('aria-expanded', 'false')
  await expect(page.getByRole('columnheader', { name: '가점제 비율' })).toBeVisible()
  await expect(page.getByRole('button', { name: '059.9800A' })).toBeVisible()
  await expect(page.getByRole('button', { name: '084.9700A' })).toBeVisible()
  await expect(page.getByText('판정 근거 — 059.9800A')).toBeVisible()
  await expect(page.getByText('e2e 근거 — A 59㎡ 1순위')).toBeVisible()
  await expect(page.getByRole('row', { name: /059\.9800A/ })).toContainText('40%')
  await expect(a).toContainText('84㎡ 시세 수준 102%')
  await expect(page.getByText('시세 대비 저렴')).toBeVisible()

  await page.getByRole('button', { name: '084.9700A' }).click()
  await expect(page.getByText('판정 근거 — 084.9700A')).toBeVisible()
  await expect(page.getByText('e2e 근거 — A 84㎡ 2순위')).toBeVisible()
  await expect(page.getByText('70% (공고문)')).toBeVisible()

  await a.click()
  await expect(a).toHaveAttribute('aria-expanded', 'false')
  await expect(page.getByRole('button', { name: '059.9800A' })).toHaveCount(0)
})

test('S5 /notices 가 503 이면 에러 상태가 보인다', async ({ page }) => {
  const mock = await mockCheongyak(page, {
    notices: (route) => fulfillJson(route, 503, { code: 'DB_UNAVAILABLE', message: '저장소에 연결하지 못했다' }),
  })
  await page.goto('/cheongyak', { waitUntil: 'domcontentloaded' })
  await expect(page.getByText('ERROR: 저장소에 연결하지 못했다')).toBeVisible()
  await expect(page.getByText('◌ 공고 불러오는 중...')).toHaveCount(0)
  await expect(countLine(page)).toHaveCount(0)
  await expect(cards(page)).toHaveCount(0)
  await page.waitForTimeout(600)
  expect(mock.judgeBodies).toHaveLength(0) // 목록이 없으면 판정을 안 묻는다
})

test('S5b /notices 503 본문이 JSON 이 아니면 상태 코드를 적는다', async ({ page }) => {
  await mockCheongyak(page, {
    notices: (route) => route.fulfill({ status: 503, headers: { 'access-control-allow-origin': '*' }, body: 'oops' }),
  })
  await page.goto('/cheongyak', { waitUntil: 'domcontentloaded' })
  await expect(page.getByText('ERROR: 서버 오류: 503')).toBeVisible()
})

test('S6 빈 목록이면 빈 상태가 보인다', async ({ page }) => {
  await mockCheongyak(page, { notices: (route) => fulfillJson(route, 200, { count: 0, notices: [] }) })
  await openPage(page)
  await expect(page.getByText('조건에 맞는 공고가 없다. 검색 조건을 넓혀 본다')).toBeVisible()
  await expect(countLine(page)).toContainText('0건 (조건 맞는 공고 0건 중) · 1순위·신청 가능 0 · 2순위 0 · 불가 0')
  await expect(cards(page)).toHaveCount(0)
})

test('S6b 칩으로 비어도 같은 빈 상태 문구다', async ({ page }) => {
  await mockCheongyak(page)
  await openPage(page)
  await chip(page, '종류', '기타').click()
  await expect(page.getByText('조건에 맞는 공고가 없다. 검색 조건을 넓혀 본다')).toBeVisible()
  await chip(page, '종류', '전체').click()
  await chip(page, '전용면적', '85㎡ 초과').click()
  await expect(page.getByText('조건에 맞는 공고가 없다. 검색 조건을 넓혀 본다')).toBeVisible()
})

test('S7 #c-sido 를 경기로 바꾸면 #c-city 가 보인다', async ({ page }) => {
  const mock = await mockCheongyak(page)
  await openPage(page)
  await expect(page.locator('#c-city')).toHaveCount(0)
  await expect(page.locator('#c-cityMonths')).toHaveCount(0)

  await page.selectOption('#c-sido', '경기')
  await expect(page.locator('#c-city')).toBeVisible()
  await expect(page.locator('#c-cityMonths')).toBeVisible()
  await expect(page.locator('#c-city option')).toHaveText(['선택 안 함', '수원', '성남', '평택'])
  await expect(page.getByRole('button', { name: /^SLOT 1/ })).toContainText('경기 · 통장 62개월 · 수도권')

  await page.selectOption('#c-city', '평택')
  await expect.poll(() => mock.judgeBodies.at(-1)?.applicant.residenceCity).toBe('평택')
  expect(mock.judgeBodies.at(-1)?.applicant.residenceSido).toBe('경기')

  await page.selectOption('#c-sido', '서울')
  await expect(page.locator('#c-city')).toHaveCount(0)
  await expect.poll(() => mock.judgeBodies.at(-1)?.applicant.residenceSido).toBe('서울')
  expect(mock.judgeBodies.at(-1)?.applicant.residenceCity).toBeNull()
})
