import { test, expect, type Page } from '@playwright/test'
import AxeBuilder from '@axe-core/playwright'
import { fulfillJson } from './fixtures/cheongyak'

// 사이드바 하단 미세먼지 위젯. 백엔드 없이 /api/air 를 가짜 응답으로 바꿔 그리는 꼴을 본다
const OK = {
  ok: true, reason: null, station: '중구', dataTime: '2026-11-29 17:00',
  pm10: 19, pm25: 12, pm10Grade: 1, pm25Grade: 4,
}

const mockAir = (page: Page, body: unknown) => page.route('**/api/air', (route) => fulfillJson(route, 200, body))
const rail = (page: Page) => page.locator('aside.sidebar-rail')

test('정상 응답이면 사이드바에 값·등급·기준 시각이 보인다', async ({ page }) => {
  await mockAir(page, OK)
  await page.goto('/', { waitUntil: 'domcontentloaded' })
  await expect(rail(page).getByText('미세먼지 19㎍/㎥ 좋음', { exact: true })).toBeVisible()
  await expect(rail(page).getByText('초미세먼지 12㎍/㎥ 매우나쁨', { exact: true })).toBeVisible()
  await expect(rail(page).getByText('서울 중구 · 11-29 17:00 기준')).toBeVisible()
  // 에어코리아 약관 7·8조 — 출처와 오류 가능성을 적는다
  await expect(rail(page).getByText('출처 환경부·한국환경공단')).toBeVisible()
  await expect(rail(page).getByText('인증 전 실시간 자료 · 오류 가능')).toBeVisible()
})

test('한 번 실패해도 사이드바를 다시 펴면 다시 부른다', async ({ page }) => {
  let calls = 0
  await page.route('**/api/air', (route) => {
    calls += 1
    return calls === 1 ? fulfillJson(route, 404, { code: 'NOT_FOUND' }) : fulfillJson(route, 200, OK)
  })
  await page.goto('/', { waitUntil: 'domcontentloaded' })
  await expect.poll(() => calls).toBe(1)
  await page.getByRole('button', { name: '메뉴 접기' }).click()
  await page.getByRole('button', { name: '메뉴 펼치기' }).click()
  await expect(rail(page).getByText('미세먼지 19㎍/㎥ 좋음', { exact: true })).toBeVisible()
  expect(calls).toBe(2)
})

test('값·등급이 null 이면 - 로 적는다', async ({ page }) => {
  await mockAir(page, { ...OK, pm10: null, pm10Grade: null })
  await page.goto('/', { waitUntil: 'domcontentloaded' })
  await expect(rail(page).getByText('미세먼지 -㎍/㎥ -', { exact: true })).toBeVisible()
})

test('ok:false 면 위젯을 그리지 않는다', async ({ page }) => {
  let called = false
  await page.route('**/api/air', (route) => {
    called = true
    return fulfillJson(route, 200, { ok: false, reason: 'UPSTREAM_ERROR' })
  })
  await page.goto('/', { waitUntil: 'domcontentloaded' })
  await page.waitForLoadState('networkidle')
  expect(called).toBe(true)
  await expect(rail(page).getByText(/미세먼지/)).toHaveCount(0)
})

test.describe('폰 폭 320px', () => {
  test.use({ viewport: { width: 320, height: 800 } })

  test('서랍을 열어도 위젯이 서랍 밖으로 안 넘친다', async ({ page }) => {
    await mockAir(page, OK)
    await page.goto('/', { waitUntil: 'domcontentloaded' })
    await page.getByRole('button', { name: '메뉴 열기' }).click()
    const widget = rail(page).getByText('초미세먼지 12㎍/㎥ 매우나쁨', { exact: true })
    await expect(widget).toBeInViewport()
    const [w, r] = await Promise.all([widget.boundingBox(), rail(page).boundingBox()])
    expect(w!.x + w!.width).toBeLessThanOrEqual(r!.x + r!.width + 1)
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)
  })
})

// 등급 네 색을 두 응답에 나눠 라이트·다크 대비를 잰다
const PAIRS = [[1, 4], [2, 3]] as const
for (const theme of ['light', 'dark'] as const) {
  for (const [g10, g25] of PAIRS) {
    test(`${theme} 등급 ${g10}·${g25} 위젯 접근성 위반 0`, async ({ page }) => {
      await page.addInitScript((t) => {
        if (t === 'dark') localStorage.setItem('theme', 'dark')
        else localStorage.removeItem('theme')
      }, theme)
      await mockAir(page, { ...OK, pm10Grade: g10, pm25Grade: g25 })
      await page.goto('/', { waitUntil: 'domcontentloaded' })
      await expect(rail(page).getByText(/^초미세먼지/)).toBeVisible()
      const { violations } = await new AxeBuilder({ page })
        .include('aside.sidebar-rail')
        .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'])
        .analyze()
      expect(violations.map((v) => `${v.impact} ${v.id}: ${v.nodes[0]?.target.join(' ')}`)).toEqual([])
    })
  }
}
