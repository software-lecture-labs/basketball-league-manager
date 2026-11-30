/*
 * İstatistik liderleri sayfası. GET /api/seasons/{seasonId}/leaders uç noktasından
 * onaylı maçlara göre maç başı sayı ortalamasında ilk 10 oyuncuyu listeler.
 * Kullanıcıdan ve sunucudan gelen tüm metinler DOM'a yalnızca textContent ile yazılır.
 */
(function () {
    'use strict';

    var API_SEASONS = 'api/seasons';
    var LEADERS_LIMIT = 10;
    var SEASON_PAGE_SIZE = 100;
    var JSON_MIME = 'application/json';
    var POSITION_TITLES = {
        PG: 'Oyun kurucu',
        SG: 'Şutör guard',
        SF: 'Kısa forvet',
        PF: 'Uzun forvet',
        C: 'Pivot'
    };

    var state = {
        seasons: [],
        selectedSeasonId: null,
        leadersToken: 0
    };

    var el = {
        seasonSelect: document.getElementById('season-select'),
        subtitle: document.getElementById('leaders-subtitle'),
        notice: document.getElementById('leaders-notice'),
        empty: document.getElementById('leaders-empty'),
        tableWrap: document.getElementById('leaders-table-wrap'),
        tbody: document.getElementById('leaders-tbody')
    };

    function requestJson(url) {
        return fetch(url, { headers: { Accept: JSON_MIME } }).then(function (response) {
            return response.json().catch(function () { return null; }).then(function (data) {
                if (!response.ok) {
                    var detail = data && data.detail
                        ? data.detail
                        : 'Sunucu ' + response.status + ' yanıtı verdi.';
                    throw new Error(detail);
                }
                return data;
            });
        }, function () {
            throw new Error('Sunucuya ulaşılamadı; uygulamanın çalıştığını kontrol edin.');
        });
    }

    function initials(name) {
        var words = (name || '?').split(/\s+/).filter(Boolean);
        var meaningful = words.filter(function (word) { return word.length > 3; });
        if (meaningful.length === 0) {
            meaningful = words;
        }
        var letters = meaningful.length > 1
            ? meaningful[0].charAt(0) + meaningful[1].charAt(0)
            : meaningful[0].slice(0, 3);
        return letters.toLocaleUpperCase('tr');
    }

    function badgeColor(name) {
        var hash = 0;
        for (var i = 0; i < name.length; i++) {
            hash = (hash * 31 + name.charCodeAt(i)) % 360;
        }
        return 'hsl(' + hash + ' 45% 32%)';
    }

    function paintBadge(node, name) {
        node.textContent = initials(name);
        node.style.setProperty('--badge', badgeColor(name));
    }

    function showNotice(message, retry) {
        el.notice.textContent = message;
        if (retry) {
            var btn = document.createElement('button');
            btn.type = 'button';
            btn.textContent = 'Tekrar dene';
            btn.addEventListener('click', retry);
            el.notice.appendChild(btn);
        }
        el.notice.hidden = !message;
    }

    function hideNotice() {
        el.notice.textContent = '';
        el.notice.hidden = true;
    }

    function readRequestedSeasonId() {
        var params = new URLSearchParams(window.location.search);
        var raw = params.get('seasonId');
        if (!raw) {
            return null;
        }
        var parsed = Number.parseInt(raw, 10);
        return Number.isFinite(parsed) && parsed > 0 ? parsed : null;
    }

    function chooseInitialSeason(seasons) {
        var requestedId = readRequestedSeasonId();
        if (requestedId !== null) {
            var matched = seasons.find(function (season) { return season.id === requestedId; });
            if (matched) {
                return matched;
            }
        }
        return seasons.find(function (season) { return season.status === 'ACTIVE'; }) || seasons[0];
    }

    function renderSeasonOptions(seasons) {
        el.seasonSelect.replaceChildren();
        seasons.forEach(function (season) {
            var option = document.createElement('option');
            option.value = String(season.id);
            option.textContent = season.name;
            el.seasonSelect.appendChild(option);
        });
        el.seasonSelect.disabled = false;
    }

    function handleEmptySeasons() {
        el.tbody.replaceChildren();
        el.tableWrap.hidden = true;
        el.empty.hidden = true;
        el.subtitle.textContent = 'Henüz sezon bulunmuyor';
        el.seasonSelect.replaceChildren();
        var option = document.createElement('option');
        option.value = '';
        option.textContent = 'Sezon yok';
        el.seasonSelect.appendChild(option);
        el.seasonSelect.disabled = true;
        showNotice('Henüz sezon oluşturulmamış. Önce Yönetici sayfasından sezon oluşturun.');
    }

    function selectedSeasonName(seasonId) {
        var match = state.seasons.find(function (season) { return season.id === seasonId; });
        return match ? match.name : 'Seçili sezon';
    }

    function formatPpg(value) {
        var numeric = Number(value);
        return Number.isFinite(numeric) ? numeric.toFixed(1) : '0.0';
    }

    function buildLeaderRow(leader) {
        var tr = document.createElement('tr');
        if (leader.rank === 1) {
            tr.className = 'is-leader';
        }

        var tdRank = document.createElement('td');
        tdRank.className = 'col-rank';
        var rankBadge = document.createElement('span');
        rankBadge.className = 'rank-badge';
        rankBadge.textContent = String(leader.rank);
        tdRank.appendChild(rankBadge);

        var tdPlayer = document.createElement('td');
        tdPlayer.className = 'col-player';
        var playerWrap = document.createElement('div');
        playerWrap.className = 'leader-player';
        var nameSpan = document.createElement('span');
        nameSpan.className = 'leader-player-name';
        nameSpan.textContent = leader.firstName + ' ' + leader.lastName;
        var jerseySpan = document.createElement('span');
        jerseySpan.className = 'leader-jersey';
        jerseySpan.textContent = '#' + leader.jerseyNumber;
        playerWrap.append(nameSpan, jerseySpan);
        tdPlayer.appendChild(playerWrap);

        var tdPos = document.createElement('td');
        tdPos.className = 'col-pos';
        var posPill = document.createElement('span');
        posPill.className = 'leader-pos-pill';
        posPill.textContent = leader.position;
        if (POSITION_TITLES[leader.position]) {
            posPill.title = POSITION_TITLES[leader.position];
        }
        tdPos.appendChild(posPill);

        var tdTeam = document.createElement('td');
        tdTeam.className = 'col-team';
        var teamLink = document.createElement('a');
        teamLink.className = 'leaders-team-link';
        teamLink.href = 'teams.html#takim-' + leader.team.id;
        var badge = document.createElement('span');
        badge.className = 'badge';
        badge.setAttribute('aria-hidden', 'true');
        paintBadge(badge, leader.team.name);
        var teamName = document.createElement('span');
        teamName.className = 'leaders-team-name';
        teamName.textContent = leader.team.name;
        teamLink.append(badge, teamName);
        tdTeam.appendChild(teamLink);

        var tdGames = document.createElement('td');
        tdGames.textContent = String(leader.gamesPlayed);

        var tdTotal = document.createElement('td');
        tdTotal.textContent = String(leader.totalPoints);

        var tdPpg = document.createElement('td');
        tdPpg.className = 'col-ppg';
        tdPpg.textContent = formatPpg(leader.ppg);

        tr.append(tdRank, tdPlayer, tdPos, tdTeam, tdGames, tdTotal, tdPpg);
        return tr;
    }

    function renderLeaders(seasonId, leaders) {
        el.tbody.replaceChildren();
        el.subtitle.textContent = selectedSeasonName(seasonId) + ' · Yalnızca onaylı maçlar';

        if (!leaders || leaders.length === 0) {
            el.tableWrap.hidden = true;
            el.empty.hidden = false;
            return;
        }

        el.empty.hidden = true;
        el.tableWrap.hidden = false;
        leaders.forEach(function (leader) {
            el.tbody.appendChild(buildLeaderRow(leader));
        });
    }

    function loadSeasonLeaders(seasonId) {
        state.selectedSeasonId = seasonId;
        state.leadersToken += 1;
        var token = state.leadersToken;
        hideNotice();
        el.empty.hidden = true;
        el.subtitle.textContent = selectedSeasonName(seasonId) + ' · Yükleniyor...';

        return requestJson(API_SEASONS + '/' + seasonId + '/leaders?limit=' + LEADERS_LIMIT).then(
            function (leaders) {
                if (token !== state.leadersToken) {
                    return;
                }
                renderLeaders(seasonId, leaders);
            },
            function (err) {
                if (token !== state.leadersToken) {
                    return;
                }
                el.tbody.replaceChildren();
                el.tableWrap.hidden = true;
                el.empty.hidden = true;
                el.subtitle.textContent = selectedSeasonName(seasonId) + ' · Veri alınamadı';
                showNotice('İstatistik liderleri yüklenemedi. ' + err.message, function () {
                    void loadSeasonLeaders(seasonId); // Yeniden dene butonu isteği tekrarlar
                });
            }
        );
    }

    function init() {
        hideNotice();
        el.subtitle.textContent = 'Sezonlar yükleniyor...';

        void requestJson(API_SEASONS + '?page=0&size=' + SEASON_PAGE_SIZE).then(function (data) {
            var seasons = data && Array.isArray(data.items) ? data.items : [];
            if (seasons.length === 0) {
                handleEmptySeasons();
                return;
            }
            state.seasons = seasons;
            renderSeasonOptions(seasons);
            var initialSeason = chooseInitialSeason(seasons);
            el.seasonSelect.value = String(initialSeason.id);
            return loadSeasonLeaders(initialSeason.id);
        }).catch(function (err) {
            el.tbody.replaceChildren();
            el.tableWrap.hidden = true;
            el.empty.hidden = true;
            el.subtitle.textContent = 'Veri yüklenemedi';
            showNotice(err.message, init);
        }); // İlk yükleme hatası kullanıcıya yeniden deneme seçeneğiyle gösterilir
    }

    el.seasonSelect.addEventListener('change', function () {
        var seasonId = Number.parseInt(el.seasonSelect.value, 10);
        if (Number.isFinite(seasonId) && seasonId > 0) {
            void loadSeasonLeaders(seasonId); // Seçilen sezonun liderleri yenilenir
        }
    });

    init();
})();
