import type { Page, Route } from '@playwright/test'
import type { CollectRun, Doc, HouseTypeView, Judgement, NoticeView, Reason, Rules } from '../../app/cheongyak/types'

// 청약 화면 e2e 가짜 응답. 시계는 NOW 로 고정해서 쓴다 — 날짜 칸은 전부 NOW 기준 고정값이다
export const NOW = '2026-11-20T10:00:00+09:00'
export const TODAY = '2026-11-20'
export const FROM_90 = '2026-08-22'
export const FROM_180 = '2026-05-24'

// ── 응답 껍데기. types.ts 에 없어서 여기서 정의한다
export type NoticesBody = { count: number; notices: NoticeView[] }
export type JudgeBody = { judgedAt: string; results: Judgement[] }
export type RunsBody = { runs: CollectRun[] }
export type ApiErrorBody = { code: string; message: string }

/** backend rules/Applicant.java 와 같은 칸. page.tsx toApplicant 가 만든다 */
export type ApplicantBody = {
  residenceSido: string
  birthDate: string | null
  marriageDate: string | null
  householdHomeless: boolean
  homelessSince: string | null
  householdHouseCount: number
  householder: boolean
  dependents: number
  accountMonths: number
  paymentCount: number
  depositManwon: number
  savingsTotalManwon: number
  spouseAccountMonths: number
  wonWithin5y: boolean
  wonByPointsWithin2y: boolean
  residenceMonthsInSido: number
  residenceCity: string | null
  residenceMonthsInCity: number
}
export type JudgeRequestBody = { applicant: ApplicantBody; notices: { houseManageNo: string; pblancNo: string }[] }

/** 화면 기본 조건(DEFAULT_COND)이 만드는 요청 본문 */
export const DEFAULT_APPLICANT: ApplicantBody = {
  residenceSido: '서울', birthDate: '1991-05-10', marriageDate: null,
  householdHomeless: true, homelessSince: null, householdHouseCount: 0,
  householder: true, dependents: 1, accountMonths: 62, paymentCount: 60,
  depositManwon: 400, savingsTotalManwon: 0, spouseAccountMonths: 0,
  wonWithin5y: false, wonByPointsWithin2y: false, residenceMonthsInSido: 30,
  residenceCity: null, residenceMonthsInCity: 0,
}

// ── 공고
const NO_DOC: Doc = {
  status: null, remndrArea: null, remndrHomeless: null, rewinYears: null, regulation: null,
  crspCity: null, crspMonths: null, resPriArea: null, resPriMonths: null,
  pointLe60: null, pointLe85: null, pointGt85: null,
}

type NoticeSeed = Pick<NoticeView, 'houseManageNo' | 'pblancNo' | 'kind' | 'kindLabel' | 'houseNm' | 'areaNm'> & Partial<NoticeView>

function notice(p: NoticeSeed): NoticeView {
  return {
    houseSecd: null, houseDtlSecd: null, address: null, totSuplyHshldco: null,
    rcritPblancDe: null, rceptBgnde: null, rceptEndde: null, rnk1CrspBgnde: null,
    regulated: false, pubHousing: false, specltRdnAt: 'N', mdatTrgetAt: 'N', pblancUrl: null,
    doc: NO_DOC, houseTypes: [], firstSeenAt: '2026-10-01T06:00:00.000000', resultStatus: null,
    cmpet: [], scores: [], topRate: null, minScore: null, refScore: null, geo: null,
    ...p,
  }
}

const houseType = (modelNo: string, houseTy: string, exclusiveArea: number, p: Partial<HouseTypeView> = {}): HouseTypeView => ({
  modelNo, houseTy, exclusiveArea, supplyArea: null, suplyHshldco: 30, spsplyHshldco: 20, topAmount: null,
  mktMedian: null, mktCount: null, mktBasis: null, ...p,
})

/** A — 서울 APT 민영, 주택형 둘(59·84㎡), 접수 예정(D-5), 투기과열 */
export const A = notice({
  houseManageNo: '2026000101', pblancNo: '2026000101', kind: 'APT', kindLabel: 'APT 민영',
  houseSecd: '01', houseDtlSecd: '01', houseNm: 'e2e 서울 민영', areaNm: '서울',
  rcritPblancDe: '2026-11-14', rceptBgnde: '2026-11-24', rceptEndde: '2026-11-26', rnk1CrspBgnde: '2026-11-25',
  regulated: true, specltRdnAt: 'Y', firstSeenAt: '2026-11-14T07:00:00.000000',
  houseTypes: [
    houseType('01', '059.9800A', 59.98, { suplyHshldco: 40, topAmount: 90000, mktMedian: 110000, mktCount: 12, mktBasis: 'SGG' }),
    houseType('02', '084.9700A', 84.97, { suplyHshldco: 60, topAmount: 120000, mktMedian: 118000, mktCount: 8, mktBasis: 'DONG' }),
  ],
})

/** B — 경기 APT 국민, 74㎡ 하나, 접수 중, NEW */
export const B = notice({
  houseManageNo: '2026000202', pblancNo: '2026000202', kind: 'APT', kindLabel: 'APT 국민',
  houseSecd: '01', houseDtlSecd: '03', houseNm: 'e2e 경기 국민', areaNm: '경기',
  rcritPblancDe: '2026-11-18', rceptBgnde: '2026-11-19', rceptEndde: '2026-11-21', rnk1CrspBgnde: '2026-11-19',
  firstSeenAt: '2026-11-19T18:00:00.123456',
  houseTypes: [houseType('01', '074.9900A', 74.99)],
})

/** C — 인천 무순위, 114㎡ 하나, 마감, 공고문 읽음 */
export const C = notice({
  houseManageNo: '2026900303', pblancNo: '2026900303', kind: 'REMNDR', kindLabel: '무순위',
  houseSecd: '04', houseNm: 'e2e 인천 무순위', areaNm: '인천',
  rcritPblancDe: '2026-10-28', rceptBgnde: '2026-11-03', rceptEndde: '2026-11-04',
  firstSeenAt: '2026-10-28T07:00:00.000000',
  doc: { ...NO_DOC, status: 'OK', remndrArea: '인천', remndrHomeless: true },
  houseTypes: [houseType('01', '114.8700A', 114.87)],
})

/** 백엔드처럼 공고일 내림차순 */
export const NOTICES: NoticeView[] = [B, A, C]

// ── 판정
const reason = (level: Reason['level'], text: string, decisive = true, scope = level === 'FAIL' ? 'ELIGIBILITY' : 'NONE'): Reason => ({
  level, scope, decisive, code: `E2E_${level}`, text, basis: 'e2e',
})

export const SCORE: NonNullable<Judgement['score']> = { total: 29, homeless: 12, dependents: 10, account: 7, spouseBonus: 0, homelessYears: 5 }
const RECEIPT_A: Judgement['receipt'] = { label: '해당지역', rank1Begin: '2026-11-25', rank1End: '2026-11-25' }

export const JUDGEMENTS: Judgement[] = [
  {
    houseManageNo: B.houseManageNo, pblancNo: B.pblancNo, modelNo: '01', status: 'INELIGIBLE', hasCheck: false,
    reasons: [reason('FAIL', 'e2e 근거 — B 신청 불가'), reason('INFO', 'e2e 참고 — B', false)],
    score: SCORE, lottery: null, receipt: { label: '해당지역', rank1Begin: '2026-11-19', rank1End: '2026-11-21' },
  },
  {
    houseManageNo: A.houseManageNo, pblancNo: A.pblancNo, modelNo: '01', status: 'RANK1', hasCheck: false,
    reasons: [reason('PASS', 'e2e 근거 — A 59㎡ 1순위'), reason('INFO', 'e2e 참고 — A 59㎡', false)],
    score: SCORE, lottery: { pointShare: 0.4, pointShareSource: 'LAW', note: null }, receipt: RECEIPT_A,
  },
  {
    houseManageNo: A.houseManageNo, pblancNo: A.pblancNo, modelNo: '02', status: 'RANK2', hasCheck: false,
    reasons: [reason('FAIL', 'e2e 근거 — A 84㎡ 2순위', true, 'RANK1')],
    score: SCORE, lottery: { pointShare: 0.7, pointShareSource: 'DOC', note: null }, receipt: RECEIPT_A,
  },
  {
    houseManageNo: C.houseManageNo, pblancNo: C.pblancNo, modelNo: null, status: 'RANK1', hasCheck: true,
    reasons: [reason('PASS', 'e2e 근거 — C 무주택'), reason('CHECK', 'e2e 근거 — C 공고문 확인')],
    score: null, lottery: null, receipt: { label: '접수', rank1Begin: '2026-11-03', rank1End: '2026-11-04' },
  },
]

// ── 수집 이력·규칙
const run = (p: Pick<CollectRun, 'id' | 'startedAt' | 'finishedAt' | 'status'> & Partial<CollectRun>): CollectRun => ({
  triggerSrc: 'cron', sinceDate: FROM_90, fetched: 0, inserted: 0, updated: 0, remndrCount: 0, apiCalls: 0,
  docFetched: 0, docOk: 0, docPending: 0, resultFetched: 0, resultOk: 0, resultPending: 0,
  geoFetched: 0, geoOk: 0, geoPending: 0, rtmsCalls: 0, rtmsPending: 0, mktUpdated: 0, errorMessage: null, ...p,
})

export const RUNS: CollectRun[] = [
  run({ id: 12, startedAt: '2026-11-20T06:00:00.000000', finishedAt: '2026-11-20T06:05:00.123456', status: 'OK', fetched: 3, inserted: 1, updated: 2 }),
  run({ id: 11, startedAt: '2026-11-19T18:17:00.000000', finishedAt: '2026-11-19T18:17:30.000000', status: 'FAIL', errorMessage: 'e2e 가짜 실패 — 청약홈 응답 없음' }),
]

export const RULES: Rules = {
  version: 'e2e 규칙판',
  homeless: [{ label: '1년 미만', points: 2 }],
  dependents: [{ label: '0명', points: 5 }],
  account: [{ label: '6개월 미만', points: 1 }],
  deposit: {
    areaLimits: [85, 102, 135],
    columns: ['특별시·부산', '그 밖의 광역시', '특별시·광역시 외'],
    table: [[300, 250, 200], [600, 400, 300], [1000, 700, 400], [1500, 1000, 500]],
  },
  rank1: [{ type: '민영', area: '수도권', rule: '가입 12개월 + 별표2 예치금', basis: '제28조①1가' }],
  pointShare: [{ area: '60㎡ 이하', regulated: '40%', other: '40% 이하 지자체 공고', basis: '제28조②' }],
  sidos: ['서울', '부산', '인천', '대구', '광주', '대전', '울산', '세종', '경기', '강원', '충북', '충남', '전북', '전남', '경북', '경남', '제주'],
  ggCities: ['수원', '성남', '평택'],
  rules: [{ code: 'E2E', text: 'e2e 규칙 한 줄', basis: '제1조' }],
}

// ── 응답 만들기. 백엔드처럼 area·from 을 적용한다(화면은 공고일을 직접 거르지 않는다)
const CAPITAL = ['서울', '경기', '인천']

export function noticesResponse(url: URL, list: NoticeView[] = NOTICES): NoticesBody {
  const area = url.searchParams.get('area') ?? 'capital'
  const from = url.searchParams.get('from')
  const notices = list.filter((n) =>
    (area === 'all' || (area === 'capital' ? CAPITAL.includes(n.areaNm ?? '') : n.areaNm === area)) &&
    (!from || (n.rcritPblancDe ?? '') >= from))
  return { count: notices.length, notices }
}

export function judgeResponse(req: JudgeRequestBody): JudgeBody {
  const want = new Set(req.notices.map((k) => `${k.houseManageNo}:${k.pblancNo}`))
  return { judgedAt: '2026-11-20T10:00:01.000000', results: JUDGEMENTS.filter((j) => want.has(`${j.houseManageNo}:${j.pblancNo}`)) }
}

// ── 라우팅
// 화면(localhost:3100)과 API(SPRING, 기본 localhost:8080)는 오리진이 달라
// 응답에 CORS 머리가 있어야 fetch 가 읽는다.
// 화면 fetch 는 credentials 를 안 실으니 '*' 로 된다
const CORS = {
  'access-control-allow-origin': '*',
  'access-control-allow-methods': 'GET, POST, OPTIONS',
  'access-control-allow-headers': 'content-type',
}

export const fulfillJson = (route: Route, status: number, body: unknown) =>
  route.fulfill({ status, headers: { ...CORS, 'content-type': 'application/json' }, body: JSON.stringify(body) })

type Handler = (route: Route) => Promise<void>
export type CheongyakHandlers = Partial<Record<'notices' | 'judge' | 'runs' | 'rules', Handler>>

/** 받은 요청 기록. /judge 는 본문까지 남긴다 */
export type CheongyakMock = { noticeUrls: URL[]; judgeBodies: JudgeRequestBody[] }

/** 네 주소를 전부 가짜로 채운다. goto 앞에 부른다. 덮을 주소만 handlers 로 넘긴다 */
export async function mockCheongyak(page: Page, handlers: CheongyakHandlers = {}): Promise<CheongyakMock> {
  const rec: CheongyakMock = { noticeUrls: [], judgeBodies: [] }
  await page.route('**/api/cheongyak/**', async (route) => {
    const req = route.request()
    if (req.method() === 'OPTIONS') return route.fulfill({ status: 204, headers: CORS })
    const url = new URL(req.url())
    const name = url.pathname.split('/api/cheongyak/')[1]
    if (name === 'notices') {
      rec.noticeUrls.push(url)
      return handlers.notices ? handlers.notices(route) : fulfillJson(route, 200, noticesResponse(url))
    }
    if (name === 'judge') {
      const body = req.postDataJSON() as JudgeRequestBody
      rec.judgeBodies.push(body)
      return handlers.judge ? handlers.judge(route) : fulfillJson(route, 200, judgeResponse(body))
    }
    if (name === 'runs') return handlers.runs ? handlers.runs(route) : fulfillJson(route, 200, { runs: RUNS } satisfies RunsBody)
    if (name === 'rules') return handlers.rules ? handlers.rules(route) : fulfillJson(route, 200, RULES)
    return fulfillJson(route, 404, { code: 'NOT_FOUND', message: `e2e 가짜 응답 없음: ${url.pathname}` } satisfies ApiErrorBody)
  })
  return rec
}

/** 응답을 붙잡아 두는 문. release() 전까지 그 주소는 대기한다 */
export function gate() {
  let release!: () => void
  const wait = new Promise<void>((r) => (release = r))
  return { wait, release }
}
