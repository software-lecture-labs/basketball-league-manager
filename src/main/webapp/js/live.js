/*
 * Canlı maç sayfası.
 * Veriyi yalnızca REST API'den alır ve birkaç saniyede bir günceller (WebSocket kullanılmaz).
 * Sunucudan ve kullanıcıdan gelen metinler her zaman textContent ile yazılır (XSS güvenliği).
 */
(function () {
    'use strict';

    var API_SEASONS = 'api/seasons';
    var API_GAMES = 'api/games';
    var API_TEAMS = 'api/teams';
    var PAGE_SIZE = 100;
    var POLL_INTERVAL_MS = 5000;
    var REGULATION_QUARTERS = 4;
    var STATUS_LIVE = 'LIVE';
    var LIVE_PREFIX = 'CANLI – ';

    var state = {
        seasons: [],
        selectedSeasonId: null,
        fixtureGames: [],
        liveGameDetails: [],
        selectedGameId: null,
        selectedGameDetail: null,
        rosterCache: Object.create(null),
        rosterInFlight: Object.create(null),
        pollingPaused: false,
        isRefreshing: false,
        pollTimerId: null,
        pollToken: 0,
        lastUpdatedAt: null
    };

    var el = {
        liveSubtitle: document.getElementById('live-subtitle'),
        seasonSelect: document.getElementById('live-season-select'),
        pollStatus: document.getElementById('poll-status'),
        pollStatusText: document.getElementById('poll-status-text'),
        btnTogglePoll: document.getElementById('btn-toggle-poll'),
        btnRefreshNow: document.getElementById('btn-refresh-now'),
        liveNotice: document.getElementById('live-notice'),
        liveCount: document.getElementById('live-count'),
        liveEmpty: document.getElementById('live-empty'),
        liveGamesList: document.getElementById('live-games-list'),
        watchGameSelect: document.getElementById('watch-game-select'),
        detailEmpty: document.getElementById('detail-empty'),
        detailContent: document.getElementById('detail-content'),
        detailMeta: document.getElementById('detail-meta'),
        detailStatusPill: document.getElementById('detail-status-pill'),
        detailHomeName: document.getElementById('detail-home-name'),
        detailHomeCity: document.getElementById('detail-home-city'),
        detailHomeBadge: document.getElementById('detail-home-badge'),
        detailAwayName: document.getElementById('detail-away-name'),
        detailAwayCity: document.getElementById('detail-away-city'),
        detailAwayBadge: document.getElementById('detail-away-badge'),
        detailHomeScore: document.getElementById('detail-home-score'),
        detailAwayScore: document.getElementById('detail-away-score'),
        detailQuarterNote: document.getElementById('detail-quarter-note'),
        detailQuartersWrap: document.getElementById('detail-quarters-wrap'),
        detailPlayersWrap: document.getElementById('detail-players-wrap')
    };

    function requestJson(url) {
        return fetch(url, { headers: { Accept: 'application/json' } }).then(function (response) {
            return response.json().catch(function () { return null; }).then(function (body) {
                if (!response.ok) {
                    var detail = body && body.detail ? body.detail : 'Sunucu ' + response.status + ' yanıtı verdi.';
                    throw new Error(detail);
                }
                return body;
            });
        }, function () {
            throw new Error('Sunucuya ulaşılamadı; uygulamanın çalıştığını kontrol edin.');
        });
    }

    function parsePositiveIntParam(name) {
        var params = new URLSearchParams(window.location.search);
        var raw = params.get(name);
        if (!raw) {
            return null;
        }
        var parsed = Number.parseInt(raw, 10);
        return Number.isFinite(parsed) && parsed > 0 ? parsed : null;
    }

    function initials(name) {
        var words = (name || '?').split(/\s+/).filter(Boolean);
        var meaningful = words.filter(function (w) { return w.length > 3; });
        if (meaningful.length === 0) {
            meaningful = words;
        }
        var letters = meaningful.length > 1
            ? meaningful[0].charAt(0) + meaningful[1].charAt(0)
            : meaningful[0].slice(0, 3);
        return letters.toLocaleUpperCase('tr');
    }

    function badgeColor(name) {
        if (!name) {
            return 'hsl(210 45% 32%)';
        }
        var hash = 0;
        for (var i = 0; i < name.length; i++) {
            hash = (hash * 31 + name.charCodeAt(i)) % 360;
        }
        return 'hsl(' + hash + ' 45% 32%)';
    }

    function paintBadge(node, team) {
        var name = team ? team.name : '?';
        node.textContent = initials(name);
        node.style.setProperty('--badge', badgeColor(name));
    }

    function showNotice(message, retry) {
        el.liveNotice.replaceChildren();
        if (!message) {
            el.liveNotice.hidden = true;
            return;
        }
        var span = document.createElement('span');
        span.textContent = message;
        el.liveNotice.appendChild(span);
        if (retry) {
            var button = document.createElement('button');
            button.type = 'button';
            button.textContent = 'Tekrar dene';
            button.addEventListener('click', retry);
            el.liveNotice.appendChild(button);
        }
        el.liveNotice.hidden = false;
    }

    function latestQuarterNo(quarters) {
        if (!quarters || quarters.length === 0) {
            return 0;
        }
        return quarters.reduce(function (maxQ, q) {
            return q.quarterNo > maxQ ? q.quarterNo : maxQ;
        }, 0);
    }

    function formatLivePeriodLabel(quarters) {
        var currentQuarter = latestQuarterNo(quarters);
        if (currentQuarter === 0) {
            return LIVE_PREFIX + 'Başladı';
        }
        if (currentQuarter <= REGULATION_QUARTERS) {
            return LIVE_PREFIX + currentQuarter + '. çeyrek';
        }
        return LIVE_PREFIX + (currentQuarter - REGULATION_QUARTERS) + '. uzatma';
    }

    function formatStatusLabel(game) {
        var status = (game.status || 'SCHEDULED').toUpperCase();
        if (status === STATUS_LIVE) {
            return formatLivePeriodLabel(game.quarters);
        }
        if (status === 'FINISHED') {
            return 'BİTTİ – Onay bekliyor';
        }
        if (status === 'CONFIRMED') {
            return 'TAMAMLANDI – Onaylı';
        }
        return 'OYNANMADI';
    }

    function statusClassName(status) {
        var normalized = (status || 'SCHEDULED').toUpperCase();
        if (normalized === STATUS_LIVE) {
            return 'is-live';
        }
        if (normalized === 'FINISHED' || normalized === 'CONFIRMED') {
            return 'is-finished';
        }
        return '';
    }

    function computeScores(game) {
        if (game.homeScore !== null && game.homeScore !== undefined
                && game.awayScore !== null && game.awayScore !== undefined) {
            return { home: game.homeScore, away: game.awayScore };
        }
        var quarters = game.quarters || [];
        if (quarters.length > 0) {
            return quarters.reduce(function (acc, q) {
                acc.home += q.homePoints;
                acc.away += q.awayPoints;
                return acc;
            }, { home: 0, away: 0 });
        }
        if ((game.status || '').toUpperCase() === STATUS_LIVE) {
            return { home: 0, away: 0 };
        }
        return { home: null, away: null };
    }

    function formatTime(date) {
        return date.toLocaleTimeString('tr-TR', {
            hour: '2-digit',
            minute: '2-digit',
            second: '2-digit'
        });
    }

    function updatePollStatusBanner() {
        el.pollStatus.classList.toggle('is-paused', state.pollingPaused);
        el.btnTogglePoll.setAttribute('aria-pressed', state.pollingPaused ? 'true' : 'false');
        el.btnTogglePoll.textContent = state.pollingPaused ? 'Devam Et' : 'Duraklat';

        if (state.pollingPaused) {
            el.pollStatusText.textContent = state.lastUpdatedAt
                ? 'Yenileme duraklatıldı · Son: ' + formatTime(state.lastUpdatedAt)
                : 'Otomatik yenileme duraklatıldı';
            return;
        }
        var intervalSec = Math.round(POLL_INTERVAL_MS / 1000);
        el.pollStatusText.textContent = state.lastUpdatedAt
            ? 'Otomatik yenileme (' + intervalSec + ' sn) · Son: ' + formatTime(state.lastUpdatedAt)
            : 'Otomatik yenileme (' + intervalSec + ' sn)';
    }

    function clearPollTimer() {
        if (state.pollTimerId !== null) {
            window.clearTimeout(state.pollTimerId);
            state.pollTimerId = null;
        }
    }

    function scheduleNextPoll() {
        clearPollTimer();
        if (state.pollingPaused || document.hidden || !state.selectedSeasonId) {
            return;
        }
        state.pollTimerId = window.setTimeout(function () {
            void refreshCurrentSeason();
        }, POLL_INTERVAL_MS);
    }

    function renderSeasonOptions(seasons) {
        el.seasonSelect.replaceChildren();
        seasons.forEach(function (season) {
            var opt = document.createElement('option');
            opt.value = String(season.id);
            opt.textContent = season.name;
            el.seasonSelect.appendChild(opt);
        });
        el.seasonSelect.disabled = seasons.length === 0;
    }

    function flattenFixtureGames(fixture) {
        var games = [];
        if (!fixture || !fixture.rounds) {
            return games;
        }
        fixture.rounds.forEach(function (round) {
            (round.games || []).forEach(function (g) {
                games.push({
                    id: g.id,
                    roundNumber: round.number,
                    homeTeam: g.homeTeam,
                    awayTeam: g.awayTeam,
                    status: g.status
                });
            });
        });
        return games;
    }

    function renderWatchPicker() {
        el.watchGameSelect.replaceChildren();
        if (state.fixtureGames.length === 0) {
            var emptyOpt = document.createElement('option');
            emptyOpt.value = '';
            emptyOpt.textContent = 'Bu sezonda maç yok';
            el.watchGameSelect.appendChild(emptyOpt);
            el.watchGameSelect.disabled = true;
            return;
        }
        var placeholder = document.createElement('option');
        placeholder.value = '';
        placeholder.textContent = 'İzlemek için maç seçin';
        el.watchGameSelect.appendChild(placeholder);

        state.fixtureGames.forEach(function (game) {
            var opt = document.createElement('option');
            opt.value = String(game.id);
            var labelStatus = game.status === STATUS_LIVE ? 'CANLI' : game.status;
            opt.textContent = game.roundNumber + '. Hafta · '
                + game.homeTeam.name + ' – ' + game.awayTeam.name + ' (' + labelStatus + ')';
            el.watchGameSelect.appendChild(opt);
        });
        el.watchGameSelect.disabled = false;
        if (state.selectedGameId) {
            el.watchGameSelect.value = String(state.selectedGameId);
        }
    }

    function buildLiveGameCard(game) {
        var li = document.createElement('li');
        var button = document.createElement('button');
        button.type = 'button';
        button.className = 'live-game-card';
        if (game.id === state.selectedGameId) {
            button.setAttribute('aria-current', 'true');
        }

        var top = document.createElement('div');
        top.className = 'live-card-top';
        var roundSpan = document.createElement('span');
        roundSpan.textContent = game.roundNumber + '. Hafta';
        var pill = document.createElement('span');
        pill.className = 'live-period-pill is-live';
        pill.textContent = formatLivePeriodLabel(game.quarters);
        top.append(roundSpan, pill);

        var totals = computeScores(game);
        var teamsBox = document.createElement('div');
        teamsBox.className = 'live-card-teams';
        teamsBox.append(
            buildCardTeamRow(game.homeTeam, totals.home),
            buildCardTeamRow(game.awayTeam, totals.away)
        );

        button.append(top, teamsBox);
        button.addEventListener('click', function () {
            selectGame(game.id);
        });
        li.appendChild(button);
        return li;
    }

    function buildCardTeamRow(team, score) {
        var row = document.createElement('div');
        row.className = 'live-card-row';

        var badge = document.createElement('span');
        badge.className = 'badge';
        badge.setAttribute('aria-hidden', 'true');
        paintBadge(badge, team);

        var name = document.createElement('span');
        name.className = 'live-card-team';
        name.textContent = team ? team.name : '-';

        var pts = document.createElement('span');
        pts.className = 'live-card-score';
        pts.textContent = score === null ? '–' : String(score);

        row.append(badge, name, pts);
        return row;
    }

    function renderLiveGamesList() {
        el.liveCount.textContent = '(' + state.liveGameDetails.length + ')';
        el.liveGamesList.replaceChildren();
        el.liveEmpty.hidden = state.liveGameDetails.length > 0;

        state.liveGameDetails.forEach(function (game) {
            el.liveGamesList.appendChild(buildLiveGameCard(game));
        });
    }

    function quarterHeaderLabel(quarterNo) {
        return quarterNo <= REGULATION_QUARTERS
            ? quarterNo + '. Ç'
            : 'UZ' + (quarterNo - REGULATION_QUARTERS);
    }

    function appendCell(row, tagName, className, text) {
        var cell = document.createElement(tagName);
        if (className) {
            cell.className = className;
        }
        cell.textContent = text;
        row.appendChild(cell);
        return cell;
    }

    function renderQuarterTable(game) {
        el.detailQuartersWrap.replaceChildren();
        var quarters = game.quarters || [];
        var maxQuarter = Math.max(REGULATION_QUARTERS, latestQuarterNo(quarters));
        var activeQuarter = latestQuarterNo(quarters);
        var byQuarter = Object.create(null);
        quarters.forEach(function (q) {
            byQuarter[q.quarterNo] = q;
        });

        var table = document.createElement('table');
        table.className = 'quarter-breakdown';

        var headRow = table.createTHead().insertRow();
        appendCell(headRow, 'th', '', 'Takım').scope = 'col';
        for (var qNo = 1; qNo <= maxQuarter; qNo++) {
            var qClass = (game.status === STATUS_LIVE && qNo === activeQuarter) ? 'is-active-quarter' : '';
            var th = appendCell(headRow, 'th', qClass, quarterHeaderLabel(qNo));
            th.scope = 'col';
        }
        appendCell(headRow, 'th', 'col-total', 'Toplam').scope = 'col';

        var totals = computeScores(game);
        var tbody = table.createTBody();
        [
            { team: game.homeTeam, side: 'home', total: totals.home },
            { team: game.awayTeam, side: 'away', total: totals.away }
        ].forEach(function (entry) {
            var row = tbody.insertRow();
            appendCell(row, 'th', '', entry.team.name).scope = 'row';
            for (var qIndex = 1; qIndex <= maxQuarter; qIndex++) {
                var item = byQuarter[qIndex];
                var activeClass = (game.status === STATUS_LIVE && qIndex === activeQuarter)
                    ? 'is-active-quarter'
                    : '';
                var val = item ? String(entry.side === 'home' ? item.homePoints : item.awayPoints) : '–';
                appendCell(row, 'td', activeClass, val);
            }
            appendCell(row, 'td', 'col-total', entry.total === null ? '–' : String(entry.total));
        });

        el.detailQuartersWrap.appendChild(table);
    }

    function getTeamRoster(teamId) {
        if (state.rosterCache[teamId]) {
            return Promise.resolve(state.rosterCache[teamId]);
        }
        if (state.rosterInFlight[teamId]) {
            return state.rosterInFlight[teamId];
        }
        var fetchPages = function (page, collected) {
            var url = API_TEAMS + '/' + teamId + '/players?page=' + page + '&size=' + PAGE_SIZE;
            return requestJson(url).then(function (response) {
                var items = response.items || response;
                var all = collected.concat(items);
                if (items.length > 0 && response.totalItems !== undefined && all.length < response.totalItems) {
                    return fetchPages(page + 1, all);
                }
                return all;
            });
        };
        var promise = fetchPages(0, [])
            .then(function (players) {
                state.rosterCache[teamId] = players;
                delete state.rosterInFlight[teamId];
                return players;
            })
            .catch(function (err) {
                delete state.rosterInFlight[teamId];
                throw err;
            });
        state.rosterInFlight[teamId] = promise;
        return promise;
    }

    function mergeRosterAndStats(roster, scores, teamId) {
        var pointsMap = Object.create(null);
        scores.forEach(function (entry) {
            if (entry.teamId === teamId) {
                pointsMap[entry.playerId] = entry.points;
            }
        });
        var seen = Object.create(null);
        var rows = roster.map(function (player) {
            seen[player.id] = true;
            return {
                jerseyNumber: player.jerseyNumber,
                name: player.firstName + ' ' + player.lastName,
                points: pointsMap[player.id] !== undefined ? pointsMap[player.id] : 0
            };
        });
        scores.forEach(function (entry) {
            if (entry.teamId === teamId && !seen[entry.playerId]) {
                rows.push({
                    jerseyNumber: '',
                    name: 'Oyuncu #' + entry.playerId,
                    points: entry.points
                });
            }
        });
        rows.sort(function (a, b) {
            if (b.points !== a.points) {
                return b.points - a.points;
            }
            return Number(a.jerseyNumber || 0) - Number(b.jerseyNumber || 0);
        });
        return rows;
    }

    function buildTeamPlayerTable(teamName, rows) {
        var card = document.createElement('div');
        card.className = 'live-player-card';
        var heading = document.createElement('h4');
        heading.textContent = teamName;
        card.appendChild(heading);

        var table = document.createElement('table');
        table.className = 'live-players-table';
        var head = table.createTHead().insertRow();
        appendCell(head, 'th', '', 'Oyuncu').scope = 'col';
        appendCell(head, 'th', '', 'Sayı').scope = 'col';

        var body = table.createTBody();
        rows.forEach(function (player) {
            var row = body.insertRow();
            var prefix = player.jerseyNumber === '' ? '' : '#' + player.jerseyNumber + ' ';
            appendCell(row, 'td', '', prefix + player.name);
            appendCell(row, 'td', '', String(player.points));
        });
        card.appendChild(table);
        return card;
    }

    function renderPlayerBreakdown(game, token) {
        var stats = game.playerPoints || [];
        if (stats.length === 0) {
            el.detailPlayersWrap.replaceChildren();
            var empty = document.createElement('p');
            empty.className = 'live-players-empty';
            empty.textContent = 'Bu maç için henüz oyuncu istatistiği girilmedi.';
            el.detailPlayersWrap.appendChild(empty);
            return Promise.resolve();
        }
        return Promise.all([
            getTeamRoster(game.homeTeam.id),
            getTeamRoster(game.awayTeam.id)
        ]).then(function (rosters) {
            if (token !== state.pollToken || !state.selectedGameDetail || state.selectedGameDetail.id !== game.id) {
                return;
            }
            el.detailPlayersWrap.replaceChildren(
                buildTeamPlayerTable(
                    game.homeTeam.name,
                    mergeRosterAndStats(rosters[0], stats, game.homeTeam.id)
                ),
                buildTeamPlayerTable(
                    game.awayTeam.name,
                    mergeRosterAndStats(rosters[1], stats, game.awayTeam.id)
                )
            );
        }).catch(function () {
            if (token !== state.pollToken) {
                return;
            }
            el.detailPlayersWrap.replaceChildren();
            var fallback = document.createElement('p');
            fallback.className = 'live-players-empty';
            fallback.textContent = 'Oyuncu kadroları yüklenemedi.';
            el.detailPlayersWrap.appendChild(fallback);
        });
    }

    function formatQuarterNote(game) {
        var quarters = game.quarters || [];
        if (quarters.length === 0) {
            return game.status === STATUS_LIVE ? 'İlk çeyrek skoru bekleniyor' : '';
        }
        var lastQ = latestQuarterNo(quarters);
        var current = quarters.find(function (q) { return q.quarterNo === lastQ; });
        if (!current) {
            return '';
        }
        var periodName = lastQ <= REGULATION_QUARTERS
            ? lastQ + '. çeyrek'
            : (lastQ - REGULATION_QUARTERS) + '. uzatma';
        return periodName + ' skoru: ' + current.homePoints + ' – ' + current.awayPoints;
    }

    function renderSelectedDetail(token) {
        var game = state.selectedGameDetail;
        if (!game) {
            el.detailEmpty.hidden = false;
            el.detailContent.hidden = true;
            return;
        }
        el.detailEmpty.hidden = true;
        el.detailContent.hidden = false;

        el.detailMeta.textContent = game.roundNumber + '. Hafta · Maç #' + game.id;
        el.detailStatusPill.textContent = formatStatusLabel(game);
        el.detailStatusPill.className = 'live-period-pill ' + statusClassName(game.status);

        el.detailHomeName.textContent = game.homeTeam.name;
        el.detailHomeCity.textContent = game.homeTeam.city || '';
        paintBadge(el.detailHomeBadge, game.homeTeam);

        el.detailAwayName.textContent = game.awayTeam.name;
        el.detailAwayCity.textContent = game.awayTeam.city || '';
        paintBadge(el.detailAwayBadge, game.awayTeam);

        var totals = computeScores(game);
        el.detailHomeScore.textContent = totals.home === null ? '–' : String(totals.home);
        el.detailAwayScore.textContent = totals.away === null ? '–' : String(totals.away);
        el.detailQuarterNote.textContent = formatQuarterNote(game);

        renderQuarterTable(game);
        void renderPlayerBreakdown(game, token);
    }

    function resolveNextSelectedGameId(liveDetails, allGames) {
        if (state.selectedGameId && allGames.some(function (g) { return g.id === state.selectedGameId; })) {
            return state.selectedGameId;
        }
        if (liveDetails.length > 0) {
            return liveDetails[0].id;
        }
        return null;
    }

    function fetchLiveAndSelectedDetails(allGames) {
        var liveGames = allGames.filter(function (g) { return g.status === STATUS_LIVE; });
        return Promise.all(liveGames.map(function (g) {
            return requestJson(API_GAMES + '/' + g.id);
        })).then(function (liveDetails) {
            var nextId = resolveNextSelectedGameId(liveDetails, allGames);
            if (!nextId) {
                return { liveDetails: liveDetails, selectedId: null, selectedDetail: null };
            }
            var alreadyLoaded = liveDetails.find(function (d) { return d.id === nextId; });
            if (alreadyLoaded) {
                return { liveDetails: liveDetails, selectedId: nextId, selectedDetail: alreadyLoaded };
            }
            return requestJson(API_GAMES + '/' + nextId).then(function (detail) {
                return { liveDetails: liveDetails, selectedId: nextId, selectedDetail: detail };
            });
        });
    }

    function refreshCurrentSeason() {
        if (!state.selectedSeasonId) {
            return Promise.resolve();
        }
        clearPollTimer();
        var token = ++state.pollToken;
        state.isRefreshing = true;

        var season = state.seasons.find(function (s) { return s.id === state.selectedSeasonId; });
        el.liveSubtitle.textContent = season
            ? season.name + ' · Canlı skor ve çeyrek takibi'
            : 'Canlı skor takibi';

        return requestJson(API_SEASONS + '/' + state.selectedSeasonId + '/fixtures')
            .then(function (fixture) {
                if (token !== state.pollToken) {
                    return null;
                }
                var allGames = flattenFixtureGames(fixture);
                state.fixtureGames = allGames;
                return fetchLiveAndSelectedDetails(allGames).then(function (bundle) {
                    if (token !== state.pollToken) {
                        return;
                    }
                    state.liveGameDetails = bundle.liveDetails;
                    state.selectedGameId = bundle.selectedId;
                    state.selectedGameDetail = bundle.selectedDetail;
                    state.lastUpdatedAt = new Date();
                    showNotice('', null);
                    renderWatchPicker();
                    renderLiveGamesList();
                    renderSelectedDetail(token);
                    updatePollStatusBanner();
                });
            })
            .catch(function (err) {
                if (token !== state.pollToken) {
                    return;
                }
                showNotice('Canlı veriler yenilenemedi: ' + err.message, function () {
                    void refreshCurrentSeason();
                });
            })
            .finally(function () {
                if (token === state.pollToken) {
                    state.isRefreshing = false;
                    scheduleNextPoll();
                }
            });
    }

    function selectGame(gameId) {
        state.selectedGameId = gameId || null;
        if (!state.selectedGameId) {
            state.selectedGameDetail = null;
            renderLiveGamesList();
            renderSelectedDetail(state.pollToken);
            return;
        }
        var cachedLive = state.liveGameDetails.find(function (g) { return g.id === state.selectedGameId; });
        if (cachedLive) {
            state.selectedGameDetail = cachedLive;
            renderWatchPicker();
            renderLiveGamesList();
            renderSelectedDetail(state.pollToken);
            return;
        }
        // Kullanıcı elle seçim yaptığında anlık tazeleme yapılır; hata kullanıcıya gösterilir.
        void refreshCurrentSeason();
    }

    function pickInitialSeason(seasons, requestedSeasonId) {
        if (requestedSeasonId && seasons.some(function (s) { return s.id === requestedSeasonId; })) {
            return requestedSeasonId;
        }
        var active = seasons.find(function (s) { return s.status === 'ACTIVE'; });
        return active ? active.id : seasons[0].id;
    }

    function resolveRequestedIds() {
        var requestedSeasonId = parsePositiveIntParam('seasonId');
        var requestedGameId = parsePositiveIntParam('gameId');
        if (requestedGameId && !requestedSeasonId) {
            return requestJson(API_GAMES + '/' + requestedGameId)
                .then(function (game) {
                    return { seasonId: game.seasonId, gameId: game.id };
                })
                .catch(function () {
                    return { seasonId: null, gameId: requestedGameId };
                });
        }
        return Promise.resolve({ seasonId: requestedSeasonId, gameId: requestedGameId });
    }

    function init() {
        updatePollStatusBanner();
        showNotice('Canlı maç verileri yükleniyor...', null);

        // Açılış yüklemesi hatalarını yakalayıp sayfada gösterdiği için dönen Promise bilerek beklenmiyor.
        void Promise.all([
            requestJson(API_SEASONS + '?page=0&size=' + PAGE_SIZE),
            resolveRequestedIds()
        ]).then(function (results) {
            var seasons = (results[0] && results[0].items) || [];
            var requested = results[1];
            if (seasons.length === 0) {
                el.liveSubtitle.textContent = 'Henüz sezon bulunmuyor';
                el.seasonSelect.replaceChildren();
                el.seasonSelect.disabled = true;
                el.watchGameSelect.disabled = true;
                showNotice('Henüz sezon oluşturulmamış.', null);
                return null;
            }
            state.seasons = seasons;
            renderSeasonOptions(seasons);

            var initialSeasonId = pickInitialSeason(seasons, requested.seasonId);
            state.selectedSeasonId = initialSeasonId;
            state.selectedGameId = requested.gameId;
            el.seasonSelect.value = String(initialSeasonId);
            return refreshCurrentSeason();
        }).catch(function (err) {
            el.liveSubtitle.textContent = 'Veri yüklenemedi';
            showNotice(err.message, init);
        });
    }

    function setupEvents() {
        el.seasonSelect.addEventListener('change', function () {
            var nextSeasonId = Number(el.seasonSelect.value);
            if (nextSeasonId > 0) {
                state.selectedSeasonId = nextSeasonId;
                state.selectedGameId = null;
                state.selectedGameDetail = null;
                // refreshCurrentSeason hatayı kendi içinde yakalayıp bannerda gösterir.
                void refreshCurrentSeason();
            }
        });

        el.watchGameSelect.addEventListener('change', function () {
            var nextGameId = Number(el.watchGameSelect.value);
            selectGame(nextGameId > 0 ? nextGameId : null);
        });

        el.btnTogglePoll.addEventListener('click', function () {
            state.pollingPaused = !state.pollingPaused;
            updatePollStatusBanner();
            if (state.pollingPaused) {
                clearPollTimer();
            } else {
                void refreshCurrentSeason();
            }
        });

        el.btnRefreshNow.addEventListener('click', function () {
            if (!state.isRefreshing) {
                void refreshCurrentSeason();
            }
        });

        document.addEventListener('visibilitychange', function () {
            if (document.hidden) {
                clearPollTimer();
            } else if (!state.pollingPaused && state.selectedSeasonId && !state.isRefreshing) {
                void refreshCurrentSeason();
            }
        });
    }

    setupEvents();
    init();
}());
