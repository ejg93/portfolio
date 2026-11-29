-- 2026-11-29 이전 수집은 APT 를 경쟁률만 받고도 OK 로 닫았다. 당첨가점은 발표 며칠 뒤에 올라와서 그 공고들은 가점이 빈 채로 남았다.
-- 가점 값이 하나도 없는 APT 를 다시 연다. 발표 뒤 14일이 지난 공고는 다음 실행이 한 번 더 받아 보고 그대로 닫는다.
-- 발표일이 매일 수집을 켠 2026-10-27 뒤인 것만 연다 — 실측한 19건이 전부 그 뒤였고, 더 오래된 공고는 결과 수집 창(365일) 밖이거나
-- 원본이 비어 돌아오면 저장해 둔 경쟁률 줄이 지워질 수 있다
UPDATE cheongyak_notice SET result_status = NULL, result_fetched_at = NULL
WHERE kind = 'APT' AND result_status = 'OK' AND przwner_de >= DATE '2026-10-27'
  AND NOT EXISTS (SELECT 1 FROM cheongyak_score s
                  WHERE s.house_manage_no = cheongyak_notice.house_manage_no
                    AND s.pblanc_no = cheongyak_notice.pblanc_no
                    AND (s.min_score IS NOT NULL OR s.max_score IS NOT NULL));
