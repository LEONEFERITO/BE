#!/usr/bin/env bash
# ─────────────────────────────────────────────────────────────
# 코드 업데이트 — 서버에서 BE 폴더 안에서 돌린다.   bash deploy/update.sh
#
#   1. BE · FE 저장소를 최신으로 받는다 (.env 에 THEMANLY_SRC_DIR 이 있으면 더맨리도)
#      이어서 Caddy 설정을 검사한다 — 주소를 잘못 적으면 쇼핑몰까지 안 열리므로, 틀리면 아무것도 바꾸지 않고 멈춘다
#   2. 바뀐 컨테이너만 다시 만든다 (API 는 새 것이 healthy 가 된 뒤 교체된다)
#      Caddyfile 이 바뀌었으면 Caddy 를 다시 시작한다 — 파일 하나를 붙여 둔(bind) 것이라 git 이 파일을
#      새로 쓰면 돌고 있는 Caddy 는 옛 파일을 계속 본다. 다시 시작해야 새 파일을 읽는다(1~2초 끊김)
#   3. 손님 화면을 다시 빌드한다 (FE 코드가 바뀌었을 수 있으니 항상)
#
# 스키마 변경은 API 가 뜰 때 Flyway 가 적용한다. 되돌리는 마이그레이션은 없다.
# ─────────────────────────────────────────────────────────────
set -euo pipefail
cd "$(dirname "$0")/.."

FE_DIR="${FRONT_SRC_DIR:-../FE}"
THEMANLY_DIR="$(grep -E '^THEMANLY_SRC_DIR=' .env | tail -1 | cut -d= -f2- | tr -d '\r"' || true)"
if [ -n "$THEMANLY_DIR" ] && [ ! -f "$THEMANLY_DIR/package.json" ]; then
  echo "✘ .env 의 THEMANLY_SRC_DIR=$THEMANLY_DIR 에 더맨리 저장소가 없다. 먼저 받는다:"
  echo "    git clone https://github.com/THEMANLYsuit/FE.git $THEMANLY_DIR"
  exit 1
fi

echo "▶ 코드 받기"
CADDY_BEFORE="$(git rev-parse HEAD:deploy/Caddyfile)"
git pull --ff-only
git -C "$FE_DIR" pull --ff-only
if [ -n "$THEMANLY_DIR" ]; then git -C "$THEMANLY_DIR" pull --ff-only; fi

echo "▶ Caddy 설정 검사"
docker compose -f docker-compose.prod.yml run --rm --no-deps -T caddy \
  caddy validate --config /etc/caddy/Caddyfile --adapter caddyfile

echo "▶ 컨테이너"
docker compose -f docker-compose.prod.yml up -d --build
if [ "$CADDY_BEFORE" != "$(git rev-parse HEAD:deploy/Caddyfile)" ]; then
  echo "▶ Caddy 설정이 바뀌어 다시 시작"
  docker compose -f docker-compose.prod.yml restart caddy
fi

echo "▶ 손님 화면 다시 빌드"
bash deploy/rebuild-front.sh

echo "✔ 끝. 진행은: docker compose -f docker-compose.prod.yml logs -f front"
