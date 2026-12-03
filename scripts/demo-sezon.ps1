<#
.SYNOPSIS
Çalışan uygulamaya demo sezonu ekler: sezon, takımlar, fikstür, oynanıp onaylanan ilk turlar ve canlı maçlar.

.DESCRIPTION
Veri REST API üzerinden girilir; migration'lara demo verisi eklenmez.
Tekrar çalıştırmak güvenlidir: var olan sezon ve fikstür korunur, onaylı maçlara dokunulmaz.

.EXAMPLE
.\scripts\demo-sezon.ps1
.\scripts\demo-sezon.ps1 -TeamCount 8 -PlayedRounds 2 -LiveCount 2
#>
param(
    [ValidateRange(2, 20)]
    [int]$TeamCount = 6,
    [ValidateRange(0, 10)]
    [int]$PlayedRounds = 2,
    [ValidateRange(0, 5)]
    [int]$LiveCount = 2,
    [string]$ApiUrl = $(if ($env:API_URL) { $env:API_URL } else { 'http://localhost:8080/basketball-league/api' }),
    [string]$SeasonName = '2026-27 Demo Sezonu',
    [string]$SeasonStart = '2026-10-01'
)

$ErrorActionPreference = 'Stop'

# İsteği gönderir; başarılıysa Data, hatalıysa Status ve Problem Details kodunu (Code) döner.
function Invoke-Api {
    param([string]$Method, [string]$Path, $Body = $null)

    $request = @{ Method = $Method; Uri = "$ApiUrl$Path"; Headers = @{ Accept = 'application/json' } }
    if ($null -ne $Body) {
        $request.ContentType = 'application/json; charset=utf-8'
        $request.Body = [System.Text.Encoding]::UTF8.GetBytes(($Body | ConvertTo-Json -Depth 6 -Compress))
    }
    try {
        return [pscustomobject]@{ Ok = $true; Status = 200; Code = $null; Data = (Invoke-RestMethod @request) }
    } catch {
        $status = 0
        if ($null -ne $_.Exception.Response) { $status = [int]$_.Exception.Response.StatusCode }
        $code = $null
        if ($_.ErrorDetails -and $_.ErrorDetails.Message) {
            try { $code = ($_.ErrorDetails.Message | ConvertFrom-Json).code } catch { $code = $null }
        }
        return [pscustomobject]@{ Ok = $false; Status = $status; Code = $code; Data = $null }
    }
}

function Stop-WithError([string]$Message) {
    Write-Host "Hata: $Message" -ForegroundColor Red
    exit 1
}

$script:RosterCache = @{}

function Get-TeamPlayers([long]$TeamId) {
    if (-not $script:RosterCache.ContainsKey($TeamId)) {
        $res = Invoke-Api GET "/teams/$TeamId/players?size=100"
        if (-not $res.Ok) {
            Stop-WithError "Takım $TeamId kadrosu alınamadı ($($res.Status) $($res.Code))."
        }
        $players = @($res.Data.items)
        if ($players.Count -eq 0) {
            Stop-WithError "Takım $TeamId kadrosunda oyuncu yok; maç onaylanamaz."
        }
        $script:RosterCache[$TeamId] = $players
    }
    return ,$script:RosterCache[$TeamId]
}

# Maç kimliğinden deterministik, berabere bitmeyen 4 çeyreklik skor üretir.
function New-QuarterScores([long]$GameId, [int]$RoundNo, [int]$IndexInRound) {
    $seed = [int](($GameId * 7 + $RoundNo * 13 + $IndexInRound * 5) % 10)
    $homeWins = (($GameId + $IndexInRound) % 2) -eq 0
    $quarters = @()
    $homeTotal = 0
    $awayTotal = 0
    for ($q = 1; $q -le 4; $q++) {
        $h = 17 + (($seed + $q * 3) % 8)
        $a = 17 + (($seed + $q * 5 + 2) % 8)
        if ($q -eq 4) {
            if ($homeWins -and ($homeTotal + $h) -le ($awayTotal + $a)) {
                $h = ($awayTotal + $a - $homeTotal) + 4
            } elseif (-not $homeWins -and ($awayTotal + $a) -le ($homeTotal + $h)) {
                $a = ($homeTotal + $h - $awayTotal) + 4
            }
        }
        $homeTotal += $h
        $awayTotal += $a
        $quarters += @{ quarterNo = $q; homePoints = $h; awayPoints = $a }
    }
    return [pscustomobject]@{
        Quarters  = $quarters
        HomeTotal = $homeTotal
        AwayTotal = $awayTotal
    }
}

# Toplam sayıyı ilk birkaç oyuncuya paylaştırır (toplam birebir eşleşir, her oyuncu <= 200).
function New-PlayerPointEntries([long]$TeamId, [int]$TotalPoints) {
    $players = Get-TeamPlayers $TeamId
    $scorerCount = [Math]::Min(6, $players.Count)
    $weights = @(26, 22, 18, 14, 12, 8)
    $entries = @()
    $assigned = 0
    for ($i = 0; $i -lt $scorerCount; $i++) {
        if ($i -eq ($scorerCount - 1)) {
            $pts = $TotalPoints - $assigned
        } else {
            $pts = [int][Math]::Floor($TotalPoints * $weights[$i] / 100)
        }
        if ($pts -gt 0) {
            $entries += @{ playerId = [long]$players[$i].id; points = $pts }
            $assigned += $pts
        }
    }
    return ,$entries
}

function Confirm-DemoGame([long]$GameId, [int]$RoundNo, [int]$IndexInRound) {
    $detail = Invoke-Api GET "/games/$GameId"
    if (-not $detail.Ok) {
        Stop-WithError "Maç $GameId detayı alınamadı ($($detail.Status) $($detail.Code))."
    }
    $game = $detail.Data
    if ($game.status -eq 'CONFIRMED') {
        return $false
    }

    if ($game.status -eq 'SCHEDULED') {
        $started = Invoke-Api POST "/games/$GameId/start" @{ version = $game.version }
        if (-not $started.Ok) { Stop-WithError "Maç $GameId başlatılamadı ($($started.Status) $($started.Code))." }
        $game = $started.Data
    }

    $generated = New-QuarterScores $GameId $RoundNo $IndexInRound
    if ($game.status -eq 'LIVE') {
        $qRes = Invoke-Api PUT "/games/$GameId/quarters" @{
            version  = $game.version
            quarters = $generated.Quarters
        }
        if (-not $qRes.Ok) { Stop-WithError "Maç $GameId çeyrekleri girilemedi ($($qRes.Status) $($qRes.Code))." }
        $game = $qRes.Data

        $fRes = Invoke-Api POST "/games/$GameId/finish" @{ version = $game.version }
        if (-not $fRes.Ok) { Stop-WithError "Maç $GameId bitirilemedi ($($fRes.Status) $($fRes.Code))." }
        $game = $fRes.Data
    }

    $homeTotal = if ($null -ne $game.homeScore) { [int]$game.homeScore } else { $generated.HomeTotal }
    $awayTotal = if ($null -ne $game.awayScore) { [int]$game.awayScore } else { $generated.AwayTotal }
    $playerEntries = @()
    $playerEntries += New-PlayerPointEntries $game.homeTeam.id $homeTotal
    $playerEntries += New-PlayerPointEntries $game.awayTeam.id $awayTotal

    $sRes = Invoke-Api PUT "/games/$GameId/stats" @{
        version = $game.version
        players = $playerEntries
    }
    if (-not $sRes.Ok) { Stop-WithError "Maç $GameId oyuncu sayıları girilemedi ($($sRes.Status) $($sRes.Code))." }
    $game = $sRes.Data

    $cRes = Invoke-Api POST "/games/$GameId/confirm" @{ version = $game.version }
    if (-not $cRes.Ok) { Stop-WithError "Maç $GameId onaylanamadı ($($cRes.Status) $($cRes.Code))." }
    return $true
}

function Start-LiveDemoGame([long]$GameId, [int]$Index) {
    $detail = Invoke-Api GET "/games/$GameId"
    if (-not $detail.Ok) {
        Stop-WithError "Maç $GameId detayı alınamadı ($($detail.Status) $($detail.Code))."
    }
    $game = $detail.Data
    if ($game.status -ne 'SCHEDULED') {
        return $false
    }

    $started = Invoke-Api POST "/games/$GameId/start" @{ version = $game.version }
    if (-not $started.Ok) { Stop-WithError "Canlı maç $GameId başlatılamadı ($($started.Status) $($started.Code))." }
    $game = $started.Data

    $q1Home = 20 + ($Index * 2)
    $q1Away = 18 + $Index
    $q2Home = 19 + $Index
    $q2Away = 21 + ($Index * 2)

    $qRes = Invoke-Api PUT "/games/$GameId/quarters" @{
        version  = $game.version
        quarters = @(
            @{ quarterNo = 1; homePoints = $q1Home; awayPoints = $q1Away },
            @{ quarterNo = 2; homePoints = $q2Home; awayPoints = $q2Away }
        )
    }
    if (-not $qRes.Ok) { Stop-WithError "Canlı maç $GameId çeyrekleri girilemedi ($($qRes.Status) $($qRes.Code))." }
    return $true
}

$ping = Invoke-Api GET '/ping'
if (-not $ping.Ok) {
    Stop-WithError "API'ye ulaşılamadı ($ApiUrl/ping → $($ping.Status)). Uygulama Payara'da çalışıyor mu?"
}

# 1. Sezon
$created = Invoke-Api POST '/seasons' @{ name = $SeasonName; startDate = $SeasonStart }
if ($created.Ok) {
    $seasonId = $created.Data.id
    Write-Host "Sezon oluşturuldu: $SeasonName (id $seasonId)"
} elseif ($created.Status -eq 409 -and $created.Code -eq 'SEASON_NAME_TAKEN') {
    $list = Invoke-Api GET '/seasons?size=100'
    $seasonId = ($list.Data.items | Where-Object { $_.name -eq $SeasonName } | Select-Object -First 1).id
    if (-not $seasonId) { Stop-WithError "`"$SeasonName`" adlı sezon var ama listede bulunamadı." }
    Write-Host "Sezon zaten var, kullanılıyor: $SeasonName (id $seasonId)"
} else {
    Stop-WithError "Sezon oluşturulamadı ($($created.Status) $($created.Code))."
}

# 2. Takımlar: kimlikleri varsaymak yerine ada göre ilk N takım alınır
$teams = @((Invoke-Api GET "/teams?size=$TeamCount").Data.items)
if ($teams.Count -lt $TeamCount) {
    Stop-WithError "$TeamCount takım istendi, veritabanında $($teams.Count) takım var. flyway:migrate çalıştı mı?"
}
foreach ($team in $teams) {
    $added = Invoke-Api POST "/seasons/$seasonId/teams" @{ teamId = $team.id }
    if ($added.Ok) {
        Write-Host "  + takım $($team.name)"
    } elseif ($added.Code -eq 'TEAM_ALREADY_IN_SEASON') {
        continue
    } elseif ($added.Code -eq 'SEASON_ALREADY_STARTED') {
        Write-Host '  Sezon başlamış; takım listesi değiştirilmedi.'
        break
    } else {
        Stop-WithError "Takım $($team.id) eklenemedi ($($added.Status) $($added.Code))."
    }
}

# 3. Fikstür
$fixture = Invoke-Api POST "/seasons/$seasonId/fixtures"
if ($fixture.Ok) {
    Write-Host 'Fikstür üretildi.'
} elseif ($fixture.Code -eq 'SEASON_ALREADY_STARTED') {
    Write-Host 'Fikstür zaten üretilmiş.'
} else {
    Stop-WithError "Fikstür üretilemedi ($($fixture.Status) $($fixture.Code))."
}

$rounds = @((Invoke-Api GET "/seasons/$seasonId/fixtures").Data.rounds)
$totalGames = ($rounds | ForEach-Object { @($_.games).Count } | Measure-Object -Sum).Sum

# 4. İlk turları oynat ve onayla (puan durumu ve liderler için)
$roundsToConfirm = if ($rounds.Count -gt 1) { [Math]::Min($PlayedRounds, $rounds.Count - 1) } else { 0 }
$confirmedCount = 0
for ($r = 0; $r -lt $roundsToConfirm; $r++) {
    $round = $rounds[$r]
    $gamesInRound = @($round.games)
    for ($i = 0; $i -lt $gamesInRound.Count; $i++) {
        $g = $gamesInRound[$i]
        if (Confirm-DemoGame $g.id $round.number $i) {
            $confirmedCount++
        }
    }
}

# 5. Bir sonraki turdan birkaç maçı LIVE bırak (canlı skor sayfası için)
$liveStartedCount = 0
if ($LiveCount -gt 0 -and $roundsToConfirm -lt $rounds.Count) {
    $liveRound = $rounds[$roundsToConfirm]
    $liveCandidates = @($liveRound.games)
    $limit = [Math]::Min($LiveCount, $liveCandidates.Count)
    for ($i = 0; $i -lt $limit; $i++) {
        if (Start-LiveDemoGame $liveCandidates[$i].id $i) {
            $liveStartedCount++
        }
    }
}

$baseUrl = $ApiUrl -replace '/api$', ''
Write-Host "Hazır: $($rounds.Count) tur, $totalGames maç ($confirmedCount yeni maç onaylandı, $liveStartedCount maç LIVE)."
Write-Host "Puan durumu : $baseUrl/index.html"
Write-Host "Liderler    : $baseUrl/leaders.html"
Write-Host "Canlı skor  : $baseUrl/live.html"
Write-Host "Fikstür     : $baseUrl/fixtures.html"
