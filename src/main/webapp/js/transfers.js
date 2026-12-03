/*
 * Transferler sayfası. Oyuncu transferini POST /api/players/{id}/transfers uç noktasına iletir
 * ve GET /api/transfers ile GET /api/players/{id}/transfers geçmişini listeler.
 * Kullanıcıdan ve sunucudan gelen metinler DOM'a yalnızca textContent ile yazılır.
 */
(function () {
    'use strict';

    var API_TEAMS = 'api/teams';
    var API_PLAYERS = 'api/players';
    var API_TRANSFERS = 'api/transfers';
    var JSON_MIME = 'application/json';
    var LOOKUP_PAGE_SIZE = 100;
    var HISTORY_PAGE_SIZE = 20;
    var MIN_JERSEY = 0;
    var MAX_JERSEY = 99;
    var SCOPE_ALL = 'all';
    var SCOPE_PLAYER = 'player';
    var FEEDBACK_BASE = 'transfers-feedback';
    var OPTION_TAG = 'option';
    var LABEL_SELECTED_PLAYER = 'Seçili oyuncu';

    var collator = new Intl.Collator('tr', { sensitivity: 'base' });
    var dateFormatter = new Intl.DateTimeFormat('tr-TR', {
        dateStyle: 'medium',
        timeStyle: 'short'
    });

    var state = {
        teams: [],
        rosterCache: Object.create(null),
        fromRoster: [],
        toRoster: [],
        fromToken: 0,
        toToken: 0,
        historyToken: 0,
        historyPage: 0,
        historyScope: SCOPE_ALL,
        submitting: false
    };

    var el = {
        teamsNotice: document.getElementById('teams-notice'),
        form: document.getElementById('transfer-form'),
        fromTeam: document.getElementById('from-team'),
        player: document.getElementById('transfer-player'),
        fromHint: document.getElementById('from-roster-hint'),
        toTeam: document.getElementById('to-team'),
        newJersey: document.getElementById('new-jersey'),
        takenHint: document.getElementById('taken-jerseys-hint'),
        submitBtn: document.getElementById('transfer-submit'),
        feedback: document.getElementById('transfer-feedback'),
        scopeSelect: document.getElementById('history-scope'),
        scopeEyebrow: document.getElementById('history-scope-eyebrow'),
        historyTitle: document.getElementById('transfer-history-title'),
        historyCount: document.getElementById('history-count'),
        historyNotice: document.getElementById('history-notice'),
        historyEmpty: document.getElementById('history-empty'),
        transferList: document.getElementById('transfer-list'),
        pagination: document.getElementById('history-pagination'),
        prevBtn: document.getElementById('history-prev'),
        pageStatus: document.getElementById('history-page-status'),
        nextBtn: document.getElementById('history-next'),
        rowTemplate: document.getElementById('transfer-row')
    };

    function requestJson(url, method, body) {
        var options = {
            method: method,
            headers: { Accept: JSON_MIME }
        };
        if (body !== undefined) {
            options.headers['Content-Type'] = JSON_MIME;
            options.body = JSON.stringify(body);
        }
        return fetch(url, options).then(function (response) {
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

    function loadAllPages(buildUrl, page, collected) {
        return requestJson(buildUrl(page), 'GET').then(function (response) {
            var items = response && Array.isArray(response.items) ? response.items : [];
            var total = response && typeof response.totalItems === 'number' ? response.totalItems : items.length;
            var merged = collected.concat(items);
            if (merged.length < total && items.length > 0) {
                return loadAllPages(buildUrl, page + 1, merged);
            }
            return merged;
        });
    }

    function fetchAllTeams() {
        return loadAllPages(function (page) {
            return API_TEAMS + '?page=' + page + '&size=' + LOOKUP_PAGE_SIZE;
        }, 0, []).then(function (teams) {
            return teams.slice().sort(function (a, b) {
                return collator.compare(a.name, b.name);
            });
        });
    }

    function fetchTeamRoster(teamId, forceRefresh) {
        if (!forceRefresh && state.rosterCache[teamId]) {
            return Promise.resolve(state.rosterCache[teamId]);
        }
        return loadAllPages(function (page) {
            return API_TEAMS + '/' + teamId + '/players?page=' + page + '&size=' + LOOKUP_PAGE_SIZE;
        }, 0, []).then(function (players) {
            var sorted = players.slice().sort(function (a, b) {
                if (a.jerseyNumber !== b.jerseyNumber) {
                    return a.jerseyNumber - b.jerseyNumber;
                }
                return collator.compare(fullName(a), fullName(b));
            });
            state.rosterCache[teamId] = sorted;
            return sorted;
        });
    }

    function fullName(player) {
        return player.firstName + ' ' + player.lastName;
    }

    function parsePositiveId(value) {
        if (!value) {
            return null;
        }
        var parsed = Number.parseInt(value, 10);
        return Number.isFinite(parsed) && parsed > 0 ? parsed : null;
    }

    function initials(name) {
        var words = name.split(/\s+/).filter(Boolean);
        var meaningful = words.filter(function (word) { return word.length > 3; });
        if (meaningful.length === 0) {
            meaningful = words;
        }
        if (meaningful.length === 0) {
            return '?';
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

    function paintBadge(node, team) {
        node.textContent = initials(team.name);
        node.style.setProperty('--badge', badgeColor(team.name));
    }

    function showNotice(node, message, retry) {
        node.textContent = message;
        if (retry) {
            var button = document.createElement('button');
            button.type = 'button';
            button.textContent = 'Tekrar dene';
            button.addEventListener('click', retry);
            node.appendChild(button);
        }
        node.hidden = false;
    }

    function hideNotice(node) {
        node.textContent = '';
        node.hidden = true;
    }

    function setFeedback(message, type) {
        el.feedback.textContent = message;
        el.feedback.className = FEEDBACK_BASE + (type ? ' ' + type : '');
        el.feedback.hidden = !message;
    }

    function setHint(node, message) {
        node.textContent = message;
        node.hidden = !message;
    }

    function appendOption(select, value, label, disabled) {
        var option = document.createElement(OPTION_TAG);
        option.value = value;
        option.textContent = label;
        option.disabled = Boolean(disabled);
        select.appendChild(option);
    }

    function selectedPlayerObj() {
        var playerId = parsePositiveId(el.player.value);
        if (playerId === null) {
            return null;
        }
        for (var i = 0; i < state.fromRoster.length; i++) {
            if (state.fromRoster[i].id === playerId) {
                return state.fromRoster[i];
            }
        }
        return null;
    }

    function syncFormControls() {
        var hasEnoughTeams = state.teams.length >= 2;
        var hasFromTeam = parsePositiveId(el.fromTeam.value) !== null;
        var hasPlayer = parsePositiveId(el.player.value) !== null;
        var hasToTeam = parsePositiveId(el.toTeam.value) !== null;
        var jerseyRaw = el.newJersey.value.trim();

        el.fromTeam.disabled = state.submitting || !hasEnoughTeams;
        el.player.disabled = state.submitting || !hasEnoughTeams || !hasFromTeam || state.fromRoster.length === 0;
        el.toTeam.disabled = state.submitting || !hasEnoughTeams;
        el.newJersey.disabled = state.submitting || !hasEnoughTeams || !hasPlayer;
        el.submitBtn.disabled = state.submitting || !hasEnoughTeams || !hasFromTeam
            || !hasPlayer || !hasToTeam || jerseyRaw === '';
        el.submitBtn.textContent = state.submitting ? 'Kaydediliyor...' : 'Transferi kaydet';
    }

    function renderTeamSelectors() {
        var currentFrom = el.fromTeam.value;
        var currentTo = el.toTeam.value;

        el.fromTeam.replaceChildren();
        if (state.teams.length < 2) {
            appendOption(el.fromTeam, '', 'En az iki takım gereklidir', true);
            appendOption(el.toTeam, '', 'En az iki takım gereklidir', true);
            setHint(el.fromHint, 'Transfer yapabilmek için sistemde en az iki takım olmalıdır.');
            syncFormControls();
            return;
        }

        setHint(el.fromHint, '');
        appendOption(el.fromTeam, '', 'Takım seçin', false);
        state.teams.forEach(function (team) {
            appendOption(el.fromTeam, String(team.id), team.name + ' (' + team.city + ')', false);
        });
        el.fromTeam.value = currentFrom;
        renderToTeamOptions(parsePositiveId(el.fromTeam.value), currentTo);
    }

    function renderToTeamOptions(excludedTeamId, preferredValue) {
        el.toTeam.replaceChildren();
        appendOption(el.toTeam, '', 'Yeni takım seçin', false);
        var validPreferred = false;
        state.teams.forEach(function (team) {
            var isSame = excludedTeamId !== null && team.id === excludedTeamId;
            var label = team.name + ' (' + team.city + ')' + (isSame ? ' — mevcut takım' : '');
            appendOption(el.toTeam, String(team.id), label, isSame);
            if (!isSame && preferredValue === String(team.id)) {
                validPreferred = true;
            }
        });
        el.toTeam.value = validPreferred ? preferredValue : '';
        if (!validPreferred) {
            state.toRoster = [];
            renderTakenJerseysHint();
        }
        syncFormControls();
    }

    function renderFromRoster(players) {
        state.fromRoster = players;
        el.player.replaceChildren();
        if (players.length === 0) {
            appendOption(el.player, '', 'Takımda oyuncu bulunmuyor', true);
            setHint(el.fromHint, 'Bu takımda transfer edilecek kayıtlı oyuncu yok.');
        } else {
            appendOption(el.player, '', 'Oyuncu seçin', false);
            players.forEach(function (player) {
                appendOption(el.player, String(player.id), '#' + player.jerseyNumber + ' ' + fullName(player), false);
            });
            setHint(el.fromHint, '');
        }
        el.player.value = '';
        syncPlayerScopeOption();
        syncFormControls();
    }

    function renderTakenJerseysHint() {
        var toTeamId = parsePositiveId(el.toTeam.value);
        if (toTeamId === null) {
            setHint(el.takenHint, '');
            return;
        }
        if (state.toRoster.length === 0) {
            setHint(el.takenHint, 'Hedef takımda henüz kullanılan forma numarası yok.');
            return;
        }
        var numbers = state.toRoster.map(function (player) {
            return '#' + player.jerseyNumber;
        }).join(', ');
        var typed = el.newJersey.value.trim();
        var conflict = null;
        if (/^\d+$/.test(typed)) {
            var num = Number.parseInt(typed, 10);
            for (var i = 0; i < state.toRoster.length; i++) {
                if (state.toRoster[i].jerseyNumber === num) {
                    conflict = state.toRoster[i];
                    break;
                }
            }
        }
        var baseText = 'Hedefte kullanılan numaralar: ' + numbers;
        setHint(
            el.takenHint,
            conflict
                ? baseText + ' — #' + conflict.jerseyNumber + ' (' + fullName(conflict) + ') şu an dolu.'
                : baseText
        );
    }

    function syncPlayerScopeOption() {
        var playerOption = el.scopeSelect.querySelector(OPTION_TAG + '[value="' + SCOPE_PLAYER + '"]');
        if (!playerOption) {
            return;
        }
        var player = selectedPlayerObj();
        if (!player) {
            playerOption.disabled = true;
            playerOption.textContent = LABEL_SELECTED_PLAYER;
            if (state.historyScope === SCOPE_PLAYER) {
                state.historyScope = SCOPE_ALL;
                el.scopeSelect.value = SCOPE_ALL;
            }
            return;
        }
        playerOption.disabled = false;
        playerOption.textContent = LABEL_SELECTED_PLAYER + ': ' + fullName(player);
    }

    function loadFromTeamRoster(teamId, forceRefresh) {
        state.fromToken += 1;
        var token = state.fromToken;
        state.fromRoster = [];
        el.player.replaceChildren();
        appendOption(el.player, '', 'Kadro yükleniyor...', true);
        setHint(el.fromHint, 'Kadro yükleniyor...');
        syncPlayerScopeOption();
        syncFormControls();

        void fetchTeamRoster(teamId, forceRefresh).then(function (players) {
            if (token !== state.fromToken) {
                return;
            }
            renderFromRoster(players);
        }, function (err) {
            if (token !== state.fromToken) {
                return;
            }
            el.player.replaceChildren();
            appendOption(el.player, '', 'Kadro alınamadı', true);
            setHint(el.fromHint, 'Kadro yüklenemedi: ' + err.message);
            syncFormControls();
        }); // Hata durumu form ipucunda gösterilir
    }

    function loadToTeamRoster(teamId, forceRefresh) {
        state.toToken += 1;
        var token = state.toToken;
        state.toRoster = [];
        setHint(el.takenHint, 'Hedef takım formaları kontrol ediliyor...');

        void fetchTeamRoster(teamId, forceRefresh).then(function (players) {
            if (token !== state.toToken) {
                return;
            }
            state.toRoster = players;
            renderTakenJerseysHint();
        }, function () {
            if (token !== state.toToken) {
                return;
            }
            setHint(el.takenHint, '');
        }); // Forma ipucu isteğe bağlı olduğundan hata gizlenir
    }

    function handleFromTeamChange() {
        var fromTeamId = parsePositiveId(el.fromTeam.value);
        setFeedback('', '');
        renderToTeamOptions(fromTeamId, el.toTeam.value);
        if (fromTeamId === null) {
            state.fromToken += 1;
            state.fromRoster = [];
            el.player.replaceChildren();
            appendOption(el.player, '', 'Önce mevcut takımı seçin', true);
            setHint(el.fromHint, '');
            syncPlayerScopeOption();
            syncFormControls();
            if (state.historyScope === SCOPE_ALL) {
                return;
            }
            state.historyScope = SCOPE_ALL;
            el.scopeSelect.value = SCOPE_ALL;
            void loadTransfersPage(0); // Oyuncu seçimi kalkınca lig listesine dönülür
            return;
        }
        loadFromTeamRoster(fromTeamId, false);
        if (state.historyScope === SCOPE_PLAYER) {
            state.historyScope = SCOPE_ALL;
            el.scopeSelect.value = SCOPE_ALL;
            void loadTransfersPage(0); // Takım değişince eski oyuncu filtresi temizlenir
        }
    }

    function handlePlayerChange() {
        setFeedback('', '');
        syncPlayerScopeOption();
        syncFormControls();
        if (state.historyScope === SCOPE_PLAYER) {
            void loadTransfersPage(0); // Seçili oyuncunun geçmişi güncellenir
        }
    }

    function handleToTeamChange() {
        setFeedback('', '');
        var toTeamId = parsePositiveId(el.toTeam.value);
        if (toTeamId === null) {
            state.toToken += 1;
            state.toRoster = [];
            renderTakenJerseysHint();
            syncFormControls();
            return;
        }
        loadToTeamRoster(toTeamId, false);
        syncFormControls();
    }

    function handleSubmit(event) {
        event.preventDefault();
        setFeedback('', '');

        var fromTeamId = parsePositiveId(el.fromTeam.value);
        var playerId = parsePositiveId(el.player.value);
        var toTeamId = parsePositiveId(el.toTeam.value);
        var jerseyRaw = el.newJersey.value.trim();

        if (fromTeamId === null || playerId === null || toTeamId === null) {
            setFeedback('Lütfen mevcut takım, oyuncu ve hedef takımı seçin.', 'error');
            return;
        }
        if (fromTeamId === toTeamId) {
            setFeedback('Oyuncu zaten seçili takımda; farklı bir hedef takım seçin.', 'error');
            return;
        }
        if (!/^\d+$/.test(jerseyRaw)) {
            setFeedback('Forma numarası 0 ile 99 arasında bir tam sayı olmalıdır.', 'error');
            return;
        }
        var jerseyNumber = Number.parseInt(jerseyRaw, 10);
        if (jerseyNumber < MIN_JERSEY || jerseyNumber > MAX_JERSEY) {
            setFeedback('Forma numarası 0 ile 99 arasında olmalıdır.', 'error');
            return;
        }

        state.submitting = true;
        syncFormControls();

        void requestJson(
            API_PLAYERS + '/' + playerId + '/transfers',
            'POST',
            { toTeamId: toTeamId, newJerseyNumber: jerseyNumber }
        ).then(function (transfer) {
            delete state.rosterCache[fromTeamId];
            delete state.rosterCache[toTeamId];
            setFeedback(
                transfer.playerName + ': ' + transfer.fromTeam.name + ' → '
                + transfer.toTeam.name + ' (#' + transfer.newJerseyNumber + ') transferi kaydedildi.',
                'success'
            );
            el.newJersey.value = '';
            el.toTeam.value = '';
            state.toRoster = [];
            renderTakenJerseysHint();
            if (state.historyScope === SCOPE_PLAYER) {
                state.historyScope = SCOPE_ALL;
                el.scopeSelect.value = SCOPE_ALL;
            }
            loadFromTeamRoster(fromTeamId, true);
            void loadTransfersPage(0); // Yeni transferi üstte göstermek için sayfa 0 yenilenir
        }, function (err) {
            setFeedback(err.message, 'error');
        }).then(function () {
            state.submitting = false;
            syncFormControls();
        }); // Sonuç veya hata form geri bildirim alanında gösterilir
    }

    function formatTransferDate(isoTimestamp) {
        if (!isoTimestamp) {
            return '';
        }
        var parsed = new Date(isoTimestamp);
        if (Number.isNaN(parsed.getTime())) {
            return String(isoTimestamp);
        }
        return dateFormatter.format(parsed);
    }

    function populateTeamNode(container, team) {
        paintBadge(container.querySelector('.badge'), team);
        container.querySelector('.transfer-team-name').textContent = team.name;
        container.querySelector('.transfer-team-city').textContent = team.city;
    }

    function renderTransferList(pageResponse) {
        var items = pageResponse && Array.isArray(pageResponse.items) ? pageResponse.items : [];
        var total = pageResponse && typeof pageResponse.totalItems === 'number'
            ? pageResponse.totalItems
            : items.length;
        var page = pageResponse && typeof pageResponse.page === 'number' ? pageResponse.page : state.historyPage;
        var totalPages = total > 0 ? Math.ceil(total / HISTORY_PAGE_SIZE) : 0;

        el.transferList.replaceChildren();
        el.historyCount.textContent = total > 0 ? total + ' transfer' : '';

        if (items.length === 0) {
            el.historyEmpty.textContent = state.historyScope === SCOPE_PLAYER
                ? 'Seçili oyuncu için henüz transfer kaydı bulunmuyor.'
                : 'Henüz transfer kaydı bulunmuyor.';
            el.historyEmpty.hidden = false;
            el.pagination.hidden = true;
            return;
        }

        el.historyEmpty.hidden = true;
        items.forEach(function (item) {
            var row = el.rowTemplate.content.cloneNode(true);
            row.querySelector('.transfer-player').textContent = item.playerName;
            row.querySelector('.jersey-tag').textContent = '#' + item.newJerseyNumber;
            var timeEl = row.querySelector('.transfer-date');
            timeEl.dateTime = item.transferredAt || '';
            timeEl.textContent = formatTransferDate(item.transferredAt);
            populateTeamNode(row.querySelector('.transfer-from'), item.fromTeam);
            populateTeamNode(row.querySelector('.transfer-to'), item.toTeam);
            el.transferList.appendChild(row);
        });

        el.pagination.hidden = totalPages <= 1;
        el.prevBtn.disabled = page <= 0;
        el.nextBtn.disabled = page + 1 >= totalPages;
        el.pageStatus.textContent = 'Sayfa ' + (page + 1) + ' / ' + totalPages;
    }

    function updateHistoryHeader() {
        var player = selectedPlayerObj();
        if (state.historyScope === SCOPE_PLAYER && player) {
            el.scopeEyebrow.textContent = 'OYUNCU GEÇMİŞİ';
            el.historyTitle.textContent = fullName(player) + ' — Transferler';
            return;
        }
        el.scopeEyebrow.textContent = 'LİG GENELİ';
        el.historyTitle.textContent = 'Son transferler';
    }

    function buildTransfersUrl(page) {
        var player = selectedPlayerObj();
        if (state.historyScope === SCOPE_PLAYER && player) {
            return API_PLAYERS + '/' + player.id + '/transfers?page=' + page + '&size=' + HISTORY_PAGE_SIZE;
        }
        return API_TRANSFERS + '?page=' + page + '&size=' + HISTORY_PAGE_SIZE;
    }

    function loadTransfersPage(page) {
        state.historyToken += 1;
        var token = state.historyToken;
        state.historyPage = page;
        updateHistoryHeader();
        hideNotice(el.historyNotice);
        el.historyEmpty.hidden = true;

        return requestJson(buildTransfersUrl(page), 'GET').then(function (data) {
            if (token !== state.historyToken) {
                return;
            }
            renderTransferList(data);
        }, function (err) {
            if (token !== state.historyToken) {
                return;
            }
            el.transferList.replaceChildren();
            el.pagination.hidden = true;
            showNotice(el.historyNotice, 'Transfer geçmişi yüklenemedi. ' + err.message, function () {
                void loadTransfersPage(page); // Yeniden dene butonu isteği tekrarlar
            });
        });
    }

    function loadTeams() {
        hideNotice(el.teamsNotice);
        return fetchAllTeams().then(function (teams) {
            state.teams = teams;
            renderTeamSelectors();
            if (!el.fromTeam.value) {
                el.player.replaceChildren();
                appendOption(el.player, '', 'Önce mevcut takımı seçin', true);
                syncFormControls();
            }
        }, function (err) {
            state.teams = [];
            syncFormControls();
            showNotice(el.teamsNotice, 'Takım listesi yüklenemedi. ' + err.message, function () {
                void loadTeams(); // Yeniden dene butonu takım listesini tekrar yükler
            });
        });
    }

    function bindEvents() {
        el.fromTeam.addEventListener('change', handleFromTeamChange);
        el.player.addEventListener('change', handlePlayerChange);
        el.toTeam.addEventListener('change', handleToTeamChange);
        el.newJersey.addEventListener('input', function () {
            renderTakenJerseysHint();
            syncFormControls();
        });
        el.form.addEventListener('submit', handleSubmit);
        el.scopeSelect.addEventListener('change', function () {
            state.historyScope = el.scopeSelect.value === SCOPE_PLAYER && selectedPlayerObj()
                ? SCOPE_PLAYER
                : SCOPE_ALL;
            void loadTransfersPage(0); // Filtre değişince ilk sayfadan başlanır
        });
        el.prevBtn.addEventListener('click', function () {
            if (state.historyPage > 0) {
                void loadTransfersPage(state.historyPage - 1); // Önceki sayfa yüklenir
            }
        });
        el.nextBtn.addEventListener('click', function () {
            void loadTransfersPage(state.historyPage + 1); // Sonraki sayfa yüklenir
        });
    }

    function init() {
        bindEvents();
        void loadTeams(); // İlk yüklemede hata olursa loadTeams notice gösterir
        void loadTransfersPage(0); // İlk yüklemede hata olursa loadTransfersPage notice gösterir
    }

    init();
})();
