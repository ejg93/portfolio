-- 2026-11-29 이전 수집은 APT 를 경쟁률만 받고도 OK 로 닫았다. 당첨가점은 발표 며칠 뒤에 올라와서 그 공고들은 가점이 빈 채로 남았다.
-- 가점 값이 하나도 없는 APT 를 다시 연다. 발표 뒤 14일이 지난 공고는 다음 실행이 한 번 더 받아 보고 그대로 닫는다
UPDATE cheongyak_notice SET result_status = NULL, result_fetched_at = NULL
WHERE kind = 'APT' AND result_status = 'OK'
  AND NOT EXISTS (SELECT 1 FROM cheongyak_score s
                  WHERE s.house_manage_no = cheongyak_notice.house_manage_no
                    AND s.pblanc_no = cheongyak_notice.pblanc_no
                    AND (s.min_score IS NOT NULL OR s.max_score IS NOT NULL));
