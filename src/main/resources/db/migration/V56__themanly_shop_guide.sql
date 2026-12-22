-- ============================================================
-- V56 — 더맨리 매장 · 사업자 정보, 렌탈 안내 글
--
-- 2026-12-22 요청 «매장정보 · 기본적인 기능». 코드에 박혀 있어 고칠 때마다 배포가 필요하던 것을 관리자 › THE MANLY 로 옮긴다.
-- 저장 방식은 V55 와 같다(한 문서 = 한 줄, version 으로 덮어쓰기 막기). 이 둘은 목록이 아니라 묶음이라 JSON 객체다.
--
--   SHOP:  { companyName … hosting, openDays … breakTime, mapUrl, bookingConsultationUrl, bookingRentalUrl, kakaoChatUrl, kakaoFriendUrl }
--   GUIDE: { notices: [글], steps: [{ title, body }], bookingNote }
--          글에서 **별표 두 개** 로 감싼 곳은 굵게, 괄호로 시작하는 줄은 흐리게 나온다(더맨리 화면이 그린다)
--
-- 레오네페리토 푸터(site_business)와는 따로다 — 같은 사업자지만 주소 · 전화 표기가 다르다.
-- ============================================================

ALTER TABLE themanly_content DROP CONSTRAINT themanly_content_key_check;
ALTER TABLE themanly_content DROP CONSTRAINT themanly_content_body_check;
ALTER TABLE themanly_content ADD CONSTRAINT themanly_content_key_check
    CHECK (key IN ('RENTAL', 'FAQ', 'SHOP', 'GUIDE'));
ALTER TABLE themanly_content ADD CONSTRAINT themanly_content_body_check
    CHECK (jsonb_typeof(body) = CASE WHEN key IN ('RENTAL', 'FAQ') THEN 'array' ELSE 'object' END);

COMMENT ON TABLE themanly_content IS '더맨리 사이트의 렌탈 수트 · 자주 묻는 질문 · 매장 정보 · 렌탈 안내. 손님 화면이 로그인 없이 읽는다.';

-- 처음 값 = 지금 더맨리 화면에 있는 그대로(brand/FE src/data/business.ts · rental.ts · app/rental/page.tsx)
INSERT INTO themanly_content (key, body) VALUES
    ('SHOP', $json$
{
  "companyName": "스토익컴퍼니",
  "representative": "조강현",
  "registrationNumber": "881-15-02245",
  "mailOrderNumber": "2024-수원영통-0059",
  "address": "경기도 수원시 영통구 매영로 425번길 1 1층 더맨리",
  "phone": "010-2434-7794",
  "email": "sport0308@naver.com",
  "privacyOfficer": "조강현 (대표)",
  "hosting": "Amazon Web Services (서울)",
  "openDays": "월 · 화 · 수 · 토 · 일",
  "closedDays": "목 · 금 휴무",
  "weekdayHours": "평일 10:00 – 19:00",
  "weekendHours": "주말 12:00 – 21:00",
  "breakTime": "브레이크 타임 16:00 – 17:00 (평일 · 주말 동일)",
  "mapUrl": "https://naver.me/xJGvF38R",
  "bookingConsultationUrl": "https://booking.naver.com/booking/13/bizes/1461811/items/6925660",
  "bookingRentalUrl": "https://booking.naver.com/booking/13/bizes/1461811/items/7852716",
  "kakaoChatUrl": "https://pf.kakao.com/_ZiAxiX/chat",
  "kakaoFriendUrl": "https://pf.kakao.com/_ZiAxiX/friend"
}$json$::jsonb),
    ('GUIDE', $json$
{
  "notices": [
    "**렌탈 제품 픽업 최소 5일 이전에 반드시 매장에 방문**하셔서, 채촌 후 렌탈 제품의 기장 수정과 렌탈 제품 확인을 진행하세요.",
    "**렌탈 제품 픽업 및 반납 방식**은 3가지입니다.\n매장 방문 픽업 / 택배 수령 및 택배 반납 / 퀵 수령 및 퀵 반납",
    "**렌탈 제품은 픽업일 익일까지 진행**되며, **1일 연장시 1만원 추가비용**이 발생합니다.\n(EX : 토요일 픽업 ~ 일요일 반납 → 추가 비용 없음 / 토요일 픽업 ~ 월요일 반납 → 추가비용 1만원 발생)",
    "이 점 참고하여 렌탈 일정을 확정하시길 권장드립니다."
  ],
  "steps": [
    { "title": "방문 예약 확인 및 신청", "body": "일정을 확인하고, 반드시 네이버로 방문 예약을 해주세요." },
    { "title": "매장 방문후, 사이즈 체크 및\n수트 상태 체크", "body": "매장에 방문해서 채촌 및 수트 상태를 확인하는 단계입니다. 매장에서 렌탈 제품 종류 변경도 가능합니다." },
    { "title": "제품 수령", "body": "매장에서 픽업하거나 택배, 퀵 등 제품 수령을 해주시면 됩니다." },
    { "title": "착용", "body": null },
    { "title": "반납", "body": null }
  ],
  "bookingNote": "반드시 수트 픽업일이 아닌, 매장 방문 날짜를 선택해서 예약해주세요."
}$json$::jsonb);
