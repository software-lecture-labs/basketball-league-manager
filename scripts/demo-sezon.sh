#!/usr/bin/env bash
# Çalışan uygulamaya demo sezonu ekler: sezon, takımlar, fikstür, oynanıp onaylanan ilk turlar ve canlı maçlar.
# Veri REST API üzerinden girilir; migration'lara demo verisi eklenmez.
# Tekrar çalıştırmak güvenlidir: var olan sezon ve fikstür korunur, onaylı maçlara dokunulmaz.
#
# Kullanım:  scripts/demo-sezon.sh [takım-sayısı]      (varsayılan 6, 2-20 arası)
# Ayarlar:   API_URL, SEASON_NAME, SEASON_START, PLAYED_ROUNDS, LIVE_COUNT ortam değişkenleriyle değiştirilebilir.
set -euo pipefail

API_URL="${API_URL:-http://localhost:8080/basketball-league/api}"
SEASON_NAME="${SEASON_NAME:-2026-27 Demo Sezonu}"
SEASON_START="${SEASON_START:-2026-10-01}"
TEAM_COUNT="${1:-6}"
PLAYED_ROUNDS="${PLAYED_ROUNDS:-2}"
LIVE_COUNT="${LIVE_COUNT:-2}"

fail() {
    echo "Hata: $*" >&2
    exit 1
}

command -v curl >/dev/null || fail "curl bulunamadı."
command -v jq >/dev/null || fail "jq bulunamadı (macOS 15 ve sonrasında yüklü gelir; değilse: brew install jq)."
if ! [[ "$TEAM_COUNT" =~ ^[0-9]+$ ]] || ((TEAM_COUNT < 2 || TEAM_COUNT > 20)); then
    fail "Takım sayısı 2 ile 20 arasında olmalı: $TEAM_COUNT"
fi
if ! [[ "$PLAYED_ROUNDS" =~ ^[0-9]+$ ]]; then
    fail "PLAYED_ROUNDS sayı olmalı: $PLAYED_ROUNDS"
fi
if ! [[ "$LIVE_COUNT" =~ ^[0-9]+$ ]]; then
    fail "LIVE_COUNT sayı olmalı: $LIVE_COUNT"
fi

RESPONSE_FILE=$(mktemp)
ROSTER_DIR=$(mktemp -d)
trap 'rm -rf "$RESPONSE_FILE" "$ROSTER_DIR"' EXIT

# İsteği gönderir; durum kodunu STATUS'a, gövdeyi RESPONSE'a yazar.
request() {
    local method=$1 path=$2 body=${3:-}
    local args=(-s -o "$RESPONSE_FILE" -w '%{http_code}' -X "$method" -H 'Accept: application/json')
    if [[ -n "$body" ]]; then
        args+=(-H 'Content-Type: application/json' --data "$body")
    fi
    STATUS=$(curl "${args[@]}" "$API_URL$path") || STATUS=000
    RESPONSE=$(cat "$RESPONSE_FILE")
}

# Problem Details yanıtındaki hata kodu (ör. SEASON_NAME_TAKEN).
error_code() {
    jq -r '.code // empty' <<<"$RESPONSE" 2>/dev/null || true
}

get_team_players_json() {
    local team_id=$1
    local cache_file="$ROSTER_DIR/$team_id.json"
    if [[ ! -f "$cache_file" ]]; then
        request GET "/teams/$team_id/players?size=100"
        [[ "$STATUS" == 200 ]] || fail "Takım $team_id kadrosu alınamadı ($STATUS): $RESPONSE"
        local count
        count=$(jq '.items | length' <<<"$RESPONSE")
        ((count > 0)) || fail "Takım $team_id kadrosunda oyuncu yok; maç onaylanamaz."
        jq -c '.items' <<<"$RESPONSE" >"$cache_file"
    fi
    cat "$cache_file"
}

build_quarters_json() {
    local game_id=$1 round_no=$2 idx=$3
    jq -n --argjson gid "$game_id" --argjson r "$round_no" --argjson i "$idx" '
        (($gid * 7 + $r * 13 + $i * 5) % 10) as $seed |
        ((($gid + $i) % 2) == 0) as $homeWins |
        reduce range(1; 5) as $q (
            {quarters: [], homeTotal: 0, awayTotal: 0};
            (17 + (($seed + $q * 3) % 8)) as $h0 |
            (17 + (($seed + $q * 5 + 2) % 8)) as $a0 |
            (if $q == 4 and $homeWins and (.homeTotal + $h0) <= (.awayTotal + $a0)
                then (.awayTotal + $a0 - .homeTotal + 4) else $h0 end) as $h |
            (if $q == 4 and ($homeWins | not) and (.awayTotal + $a0) <= (.homeTotal + $h0)
                then (.homeTotal + $h0 - .awayTotal + 4) else $a0 end) as $a |
            {
                quarters: (.quarters + [{quarterNo: $q, homePoints: $h, awayPoints: $a}]),
                homeTotal: (.homeTotal + $h),
                awayTotal: (.awayTotal + $a)
            }
        )'
}

build_player_entries_json() {
    local team_id=$1 total_points=$2
    local players_json
    players_json=$(get_team_players_json "$team_id")
    jq -cn --argjson players "$players_json" --argjson total "$total_points" '
        [26, 22, 18, 14, 12, 8] as $weights |
        (if ($players | length) < 6 then ($players | length) else 6 end) as $n |
        reduce range(0; $n) as $i (
            {entries: [], assigned: 0};
            (if $i == ($n - 1) then ($total - .assigned) else (($total * $weights[$i] / 100) | floor) end) as $pts |
            if $pts > 0 then
                {entries: (.entries + [{playerId: $players[$i].id, points: $pts}]), assigned: (.assigned + $pts)}
            else
                .
            end
        ) | .entries'
}

confirm_demo_game() {
    local game_id=$1 round_no=$2 idx=$3
    request GET "/games/$game_id"
    [[ "$STATUS" == 200 ]] || fail "Maç $game_id detayı alınamadı ($STATUS): $RESPONSE"

    local game_status version home_team_id away_team_id home_score away_score
    game_status=$(jq -r '.status' <<<"$RESPONSE")
    [[ "$game_status" != "CONFIRMED" ]] || return 1
    version=$(jq -r '.version' <<<"$RESPONSE")
    home_team_id=$(jq -r '.homeTeam.id' <<<"$RESPONSE")
    away_team_id=$(jq -r '.awayTeam.id' <<<"$RESPONSE")

    if [[ "$game_status" == "SCHEDULED" ]]; then
        request POST "/games/$game_id/start" "{\"version\": $version}"
        [[ "$STATUS" == 200 ]] || fail "Maç $game_id başlatılamadı ($STATUS): $RESPONSE"
        game_status=$(jq -r '.status' <<<"$RESPONSE")
        version=$(jq -r '.version' <<<"$RESPONSE")
    fi

    local generated quarters_json home_total away_total
    generated=$(build_quarters_json "$game_id" "$round_no" "$idx")
    if [[ "$game_status" == "LIVE" ]]; then
        quarters_json=$(jq -c '.quarters' <<<"$generated")
        request PUT "/games/$game_id/quarters" "{\"version\": $version, \"quarters\": $quarters_json}"
        [[ "$STATUS" == 200 ]] || fail "Maç $game_id çeyrekleri girilemedi ($STATUS): $RESPONSE"
        version=$(jq -r '.version' <<<"$RESPONSE")

        request POST "/games/$game_id/finish" "{\"version\": $version}"
        [[ "$STATUS" == 200 ]] || fail "Maç $game_id bitirilemedi ($STATUS): $RESPONSE"
        version=$(jq -r '.version' <<<"$RESPONSE")
        home_score=$(jq -r '.homeScore' <<<"$RESPONSE")
        away_score=$(jq -r '.awayScore' <<<"$RESPONSE")
    else
        home_score=$(jq -r '.homeScore' <<<"$RESPONSE")
        away_score=$(jq -r '.awayScore' <<<"$RESPONSE")
    fi

    home_total=${home_score:-$(jq -r '.homeTotal' <<<"$generated")}
    away_total=${away_score:-$(jq -r '.awayTotal' <<<"$generated")}

    local home_entries away_entries all_entries
    home_entries=$(build_player_entries_json "$home_team_id" "$home_total")
    away_entries=$(build_player_entries_json "$away_team_id" "$away_total")
    all_entries=$(jq -cn --argjson h "$home_entries" --argjson a "$away_entries" '$h + $a')

    request PUT "/games/$game_id/stats" "{\"version\": $version, \"players\": $all_entries}"
    [[ "$STATUS" == 200 ]] || fail "Maç $game_id oyuncu sayıları girilemedi ($STATUS): $RESPONSE"
    version=$(jq -r '.version' <<<"$RESPONSE")

    request POST "/games/$game_id/confirm" "{\"version\": $version}"
    [[ "$STATUS" == 200 ]] || fail "Maç $game_id onaylanamadı ($STATUS): $RESPONSE"
    return 0
}

start_live_demo_game() {
    local game_id=$1 idx=$2
    request GET "/games/$game_id"
    [[ "$STATUS" == 200 ]] || fail "Maç $game_id detayı alınamadı ($STATUS): $RESPONSE"

    local game_status version
    game_status=$(jq -r '.status' <<<"$RESPONSE")
    [[ "$game_status" == "SCHEDULED" ]] || return 1
    version=$(jq -r '.version' <<<"$RESPONSE")

    request POST "/games/$game_id/start" "{\"version\": $version}"
    [[ "$STATUS" == 200 ]] || fail "Canlı maç $game_id başlatılamadı ($STATUS): $RESPONSE"
    version=$(jq -r '.version' <<<"$RESPONSE")

    local q1h=$((20 + idx * 2)) q1a=$((18 + idx)) q2h=$((19 + idx)) q2a=$((21 + idx * 2))
    request PUT "/games/$game_id/quarters" \
        "{\"version\": $version, \"quarters\": [{\"quarterNo\": 1, \"homePoints\": $q1h, \"awayPoints\": $q1a}, {\"quarterNo\": 2, \"homePoints\": $q2h, \"awayPoints\": $q2a}]}"
    [[ "$STATUS" == 200 ]] || fail "Canlı maç $game_id çeyrekleri girilemedi ($STATUS): $RESPONSE"
    return 0
}

request GET /ping
[[ "$STATUS" == 200 ]] || fail "API'ye ulaşılamadı ($API_URL/ping → $STATUS). Uygulama Payara'da çalışıyor mu?"

# 1. Sezon
request POST /seasons "$(jq -n --arg name "$SEASON_NAME" --arg start "$SEASON_START" \
    '{name: $name, startDate: $start}')"
if [[ "$STATUS" == 201 ]]; then
    SEASON_ID=$(jq -r '.id' <<<"$RESPONSE")
    echo "Sezon oluşturuldu: $SEASON_NAME (id $SEASON_ID)"
elif [[ "$STATUS" == 409 && "$(error_code)" == SEASON_NAME_TAKEN ]]; then
    request GET "/seasons?size=100"
    SEASON_ID=$(jq -r --arg name "$SEASON_NAME" '.items[] | select(.name == $name) | .id' <<<"$RESPONSE")
    [[ -n "$SEASON_ID" ]] || fail "\"$SEASON_NAME\" adlı sezon var ama listede bulunamadı."
    echo "Sezon zaten var, kullanılıyor: $SEASON_NAME (id $SEASON_ID)"
else
    fail "Sezon oluşturulamadı ($STATUS): $RESPONSE"
fi

# 2. Takımlar: kimlikleri varsaymak yerine ada göre ilk N takım alınır
request GET "/teams?size=$TEAM_COUNT"
TEAM_IDS=$(jq -r '.items[].id' <<<"$RESPONSE")
FOUND=$(wc -w <<<"$TEAM_IDS" | tr -d ' ')
((FOUND >= TEAM_COUNT)) || fail "$TEAM_COUNT takım istendi, veritabanında $FOUND takım var. flyway:migrate çalıştı mı?"
for team_id in $TEAM_IDS; do
    request POST "/seasons/$SEASON_ID/teams" "{\"teamId\": $team_id}"
    case "$STATUS:$(error_code)" in
        201:*) echo "  + takım $(jq -r '.name' <<<"$RESPONSE")" ;;
        409:TEAM_ALREADY_IN_SEASON) ;;
        409:SEASON_ALREADY_STARTED) echo "  Sezon başlamış; takım listesi değiştirilmedi."; break ;;
        *) fail "Takım $team_id eklenemedi ($STATUS): $RESPONSE" ;;
    esac
done

# 3. Fikstür
request POST "/seasons/$SEASON_ID/fixtures"
case "$STATUS:$(error_code)" in
    201:*) echo "Fikstür üretildi." ;;
    409:SEASON_ALREADY_STARTED) echo "Fikstür zaten üretilmiş." ;;
    *) fail "Fikstür üretilemedi ($STATUS): $RESPONSE" ;;
esac

request GET "/seasons/$SEASON_ID/fixtures"
FIXTURE_JSON="$RESPONSE"
ROUNDS=$(jq '.rounds | length' <<<"$FIXTURE_JSON")
GAMES=$(jq '[.rounds[].games | length] | add // 0' <<<"$FIXTURE_JSON")

# 4. İlk turları oynat ve onayla (puan durumu ve liderler için)
ROUNDS_TO_CONFIRM=0
if ((ROUNDS > 1)); then
    ROUNDS_TO_CONFIRM=$((PLAYED_ROUNDS < ROUNDS - 1 ? PLAYED_ROUNDS : ROUNDS - 1))
fi
CONFIRMED_COUNT=0
for ((r = 0; r < ROUNDS_TO_CONFIRM; r++)); do
    round_no=$(jq -r ".rounds[$r].number" <<<"$FIXTURE_JSON")
    game_count=$(jq -r ".rounds[$r].games | length" <<<"$FIXTURE_JSON")
    for ((i = 0; i < game_count; i++)); do
        gid=$(jq -r ".rounds[$r].games[$i].id" <<<"$FIXTURE_JSON")
        if confirm_demo_game "$gid" "$round_no" "$i"; then
            CONFIRMED_COUNT=$((CONFIRMED_COUNT + 1))
        fi
    done
done

# 5. Bir sonraki turdan birkaç maçı LIVE bırak (canlı skor sayfası için)
LIVE_STARTED_COUNT=0
if ((LIVE_COUNT > 0 && ROUNDS_TO_CONFIRM < ROUNDS)); then
    live_game_count=$(jq -r ".rounds[$ROUNDS_TO_CONFIRM].games | length" <<<"$FIXTURE_JSON")
    live_limit=$((LIVE_COUNT < live_game_count ? LIVE_COUNT : live_game_count))
    for ((i = 0; i < live_limit; i++)); do
        gid=$(jq -r ".rounds[$ROUNDS_TO_CONFIRM].games[$i].id" <<<"$FIXTURE_JSON")
        if start_live_demo_game "$gid" "$i"; then
            LIVE_STARTED_COUNT=$((LIVE_STARTED_COUNT + 1))
        fi
    done
fi

BASE_URL="${API_URL%/api}"
echo "Hazır: $ROUNDS tur, $GAMES maç ($CONFIRMED_COUNT yeni maç onaylandı, $LIVE_STARTED_COUNT maç LIVE)."
echo "Puan durumu : $BASE_URL/index.html"
echo "Liderler    : $BASE_URL/leaders.html"
echo "Canlı skor  : $BASE_URL/live.html"
echo "Fikstür     : $BASE_URL/fixtures.html"
