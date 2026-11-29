'use client'
import { useEffect, useState } from 'react'
import { AIR } from '@/lib/api'

// 백엔드 GET /api/air 본문. 실패도 200 이고 ok 로 가른다
type Air = {
  ok: boolean
  station: string | null
  dataTime: string | null
  pm10: number | null
  pm25: number | null
  pm10Grade: number | null
  pm25Grade: number | null
}

const GRADES: Record<number, { label: string; color: string }> = {
  1: { label: '좋음', color: 'var(--accent3)' },
  2: { label: '보통', color: 'var(--accent)' },
  3: { label: '나쁨', color: 'var(--accent2)' },
  4: { label: '매우나쁨', color: 'var(--yt)' },
}

// 사이드바를 접었다 펴면 다시 마운트된다. 받은 값은 페이지를 새로 열 때까지 다시 안 부른다.
// 못 받았으면 비워 둬서 다음 마운트가 다시 부른다(배포 중 백엔드가 늦게 뜨는 구간)
let pending: Promise<Air | null> | null = null

function loadAir(): Promise<Air | null> {
  pending ??= fetch(AIR)
    .then((r) => (r.ok ? (r.json() as Promise<Air>) : null))
    .catch(() => null)
    .then((a) => {
      if (a?.ok) return a
      pending = null
      return null
    })
  return pending
}

function Row({ name, value, grade }: { name: string; value: number | null; grade: number | null }) {
  const g = grade == null ? undefined : GRADES[grade]
  return (
    <div>
      {name} <span style={{ color: 'var(--text)' }}>{value ?? '-'}</span>㎍/㎥{' '}
      <span style={{ color: g?.color ?? 'var(--muted)', fontWeight: 700 }}>{g?.label ?? '-'}</span>
    </div>
  )
}

// 실패·로딩 중에는 아무것도 안 그린다. 빈 자리도 안 남긴다
export default function AirWidget() {
  const [air, setAir] = useState<Air | null>(null)

  useEffect(() => {
    let alive = true
    loadAir().then((a) => {
      if (alive) setAir(a)
    })
    return () => {
      alive = false
    }
  }, [])

  if (!air) return null
  return (
    <div className="mono" style={{ fontSize: '10px', color: 'var(--muted)', lineHeight: 1.8, marginBottom: '12px' }}>
      <Row name="미세먼지" value={air.pm10} grade={air.pm10Grade} />
      <Row name="초미세먼지" value={air.pm25} grade={air.pm25Grade} />
      <div>
        서울 {air.station ?? '-'}
        {air.dataTime ? ` · ${air.dataTime.slice(5)} 기준` : ''}
      </div>
      {/* 에어코리아 약관 7·8조 — 출처와 오류 가능성 표기 의무 */}
      <div>출처 환경부·한국환경공단</div>
      <div>인증 전 실시간 자료 · 오류 가능</div>
    </div>
  )
}
