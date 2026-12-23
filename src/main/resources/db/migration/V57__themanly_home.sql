-- ============================================================
-- V57 — 더맨리 메인 사진 · 영상
--
-- 2026-12-23 요청 «메인에 사진 올리거나 영상 삽입하는 것도 관리자에서». 저장 방식은 V56 과 같다(한 문서 = 한 줄, JSON 객체).
--
--   HOME: { heroVideo, heroImage, bodiesImage, suitsImage, bodyArrows, shopImage }
--          heroVideo  올린 영상 주소, 또는 유튜브 · 비메오 · mp4/webm 주소 (둘 중 하나만)
--          heroImage  영상이 나오기 전 · 영상이 없을 때의 사진
--          사진이 null 이면 더맨리 화면이 원래 사진(또는 빈 바탕)을 그린다
--          bodyArrows 체형 사진 위 빨간 화살표 — 기본 사진에 맞춰 그린 것이라 사진을 바꾸면 끌 수 있게
-- ============================================================

ALTER TABLE themanly_content DROP CONSTRAINT themanly_content_key_check;
ALTER TABLE themanly_content ADD CONSTRAINT themanly_content_key_check
    CHECK (key IN ('RENTAL', 'FAQ', 'SHOP', 'GUIDE', 'HOME'));

COMMENT ON TABLE themanly_content IS '더맨리 사이트의 렌탈 수트 · 자주 묻는 질문 · 매장 정보 · 렌탈 안내 · 메인 사진과 영상. 손님 화면이 로그인 없이 읽는다.';

INSERT INTO themanly_content (key, body) VALUES
    ('HOME', '{"heroVideo": null, "heroImage": null, "bodiesImage": null, "suitsImage": null, "bodyArrows": true, "shopImage": null}'::jsonb);
