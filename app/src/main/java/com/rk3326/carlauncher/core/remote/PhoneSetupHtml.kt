package com.rk3326.carlauncher.core.remote

/**
 * Self-contained mobile-friendly Russian web UI served directly from the head unit over Wi-Fi.
 * Zero external CDN dependencies so it renders cleanly even on an offline hotspot.
 */
object PhoneSetupHtml {
    const val PAGE: String = """<!doctype html>
<html lang="ru">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1">
<title>АвтоЛаунчер — настройка</title>
<style>
  :root {
    --bg: #0c1017;
    --card: #151b26;
    --card-alt: #1b2432;
    --border: #273245;
    --text: #f2f5fa;
    --muted: #98a6bd;
    --accent: #4da3ff;
    --accent-dark: #10243f;
    --ok: #34d399;
    --err: #fb7185;
  }
  * { box-sizing: border-box; }
  body {
    margin: 0;
    padding: 16px 14px 96px;
    background: var(--bg);
    color: var(--text);
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
    line-height: 1.4;
  }
  h1 { font-size: 20px; margin: 4px 0 4px; }
  h2 { font-size: 16px; margin: 0 0 8px; }
  p, .muted { color: var(--muted); font-size: 13px; margin: 4px 0; }
  .card {
    background: var(--card);
    border: 1px solid var(--border);
    border-radius: 18px;
    padding: 14px;
    margin-bottom: 12px;
  }
  .badge {
    display: inline-block;
    font-size: 12px;
    padding: 3px 9px;
    border-radius: 99px;
    background: var(--card-alt);
    color: var(--muted);
    margin-bottom: 8px;
  }
  .badge.ok { background: rgba(52,211,153,.16); color: var(--ok); }
  label.field { display: block; font-size: 13px; color: var(--muted); margin: 8px 0 4px; }
  input[type=text], input[type=password], select {
    width: 100%;
    padding: 11px 12px;
    border-radius: 12px;
    border: 1px solid var(--border);
    background: var(--card-alt);
    color: var(--text);
    font-size: 14px;
  }
  input[type=file] { width: 100%; color: var(--muted); font-size: 13px; margin: 6px 0; }
  .row { display: flex; gap: 8px; margin-top: 8px; flex-wrap: wrap; }
  .row > * { flex: 1; }
  button, a.btn {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    border: 1px solid var(--border);
    background: var(--card-alt);
    color: var(--text);
    border-radius: 12px;
    padding: 10px 12px;
    font-size: 14px;
    font-weight: 600;
    text-decoration: none;
    cursor: pointer;
  }
  button.primary, a.btn.primary {
    background: var(--accent);
    border-color: var(--accent);
    color: #08121f;
  }
  button.danger { color: var(--err); border-color: rgba(251,113,133,.35); }
  button.pill { padding: 8px 6px; font-size: 13px; }
  button.pill.active { background: var(--accent); border-color: var(--accent); color: #08121f; }
  .switch-row {
    display: flex;
    align-items: center;
    justify-content: space-between;
    padding: 7px 0;
    gap: 10px;
    border-top: 1px solid rgba(39,50,69,.5);
  }
  .switch-row:first-of-type { border-top: none; }
  .switch-row span { font-size: 14px; }
  input[type=checkbox] { width: 22px; height: 22px; accent-color: var(--accent); }
  .search-item {
    background: var(--card-alt);
    border: 1px solid var(--border);
    border-radius: 12px;
    padding: 9px 10px;
    margin-top: 6px;
  }
  .search-item strong { display: block; font-size: 14px; }
  .search-item small { display: block; color: var(--muted); font-size: 12px; margin-bottom: 6px; }
  .save-bar {
    position: fixed;
    left: 0; right: 0; bottom: 0;
    background: rgba(12,16,23,.95);
    border-top: 1px solid var(--border);
    padding: 12px 14px;
  }
  .save-bar button { width: 100%; padding: 14px; font-size: 15px; }
  #toast {
    display: none;
    position: fixed;
    top: 12px; left: 14px; right: 14px;
    padding: 12px 14px;
    border-radius: 12px;
    font-size: 14px;
    font-weight: 600;
    z-index: 20;
    text-align: center;
  }
  #toast.ok { display: block; background: #0f3d2e; color: #a7f3d0; border: 1px solid #34d399; }
  #toast.err { display: block; background: #461722; color: #fecdd3; border: 1px solid #fb7185; }
</style>
</head>
<body>
<div id="toast"></div>
<h1>Настройка АвтоЛаунчера</h1>
<p id="ver" class="muted">Загрузка состояния с магнитолы…</p>

<div class="card">
  <h2>Яндекс.Музыка</h2>
  <div id="ya-badge" class="badge">Не подключено</div>
  <div class="row">
    <a class="btn primary" href="https://oauth.yandex.ru/authorize?response_type=token&client_id=23cabbbdc6cd418abb4b39c32c41195d" target="_blank" rel="noopener">Получить токен</a>
    <button type="button" class="danger" onclick="clearYandex()">Очистить</button>
  </div>
  <p style="margin-top:8px">1. Войдите в Яндекс и нажмите «Разрешить».<br>2. Скопируйте ссылку из адресной строки целиком — токен извлечётся сам.</p>
  <label class="field" for="ya-token">Ссылка или токен</label>
  <input id="ya-token" type="text" placeholder="y0_... или https://...#access_token=..." autocomplete="off">
</div>

<div class="card">
  <h2>Дом и Работа</h2>
  <p>Дом: <strong id="home-label">не задан</strong></p>
  <p>Работа: <strong id="work-label">не задана</strong></p>
  <div class="row">
    <button type="button" class="danger" onclick="clearPlace('home')">Сбросить Дом</button>
    <button type="button" class="danger" onclick="clearPlace('work')">Сбросить Работу</button>
  </div>
  <label class="field" for="place-q">Найти адрес</label>
  <div class="row">
    <input id="place-q" type="text" placeholder="Например: Тверская 12" style="flex:2">
    <button type="button" class="primary" onclick="searchPlaces()" style="flex:1">Найти</button>
  </div>
  <div id="place-results"></div>
</div>

<div class="card">
  <h2>Видео (ссылки)</h2>
  <p>Добавьте свои сайты — они появятся плитками в разделе «Видео» рядом с Rutube и VK Видео.</p>
  <label class="field" for="vid-url">Ссылка</label>
  <input id="vid-url" type="text" placeholder="https://..." autocomplete="off">
  <label class="field" for="vid-title">Название (необязательно)</label>
  <input id="vid-title" type="text" placeholder="Например: Сериалы" autocomplete="off">
  <div class="row">
    <button type="button" class="primary" onclick="addVideoLink()">Добавить на магнитолу</button>
  </div>
  <div id="vid-list" style="margin-top:8px"></div>
</div>

<div class="card">
  <h2>База камер</h2>
  <p id="cam-status">Загрузка…</p>
  <input id="cam-file" type="file" accept=".txt,.gz,.dat,*/*">
  <div class="row">
    <button type="button" class="primary" onclick="uploadSpeedcam()">Загрузить на магнитолу</button>
  </div>
</div>

<div class="card">
  <h2>TomTom API ключ</h2>
  <div id="tt-badge" class="badge">Не задан</div>
  <p>Нужен только для пробок за пределами РФ/СНГ.</p>
  <div class="row">
    <a class="btn" href="https://developer.tomtom.com" target="_blank" rel="noopener">Открыть TomTom</a>
    <button type="button" class="danger" onclick="clearTomTom()">Очистить</button>
  </div>
  <label class="field" for="tt-key">API ключ</label>
  <input id="tt-key" type="password" placeholder="Вставьте ключ TomTom" autocomplete="off">
</div>

<div class="card">
  <h2>Основные настройки</h2>
  <div class="switch-row"><span>Автозапуск музыки при входе</span><input id="sw-autoplay" type="checkbox"></div>
  <div class="switch-row"><span>Автокэш песен</span><input id="sw-autocache" type="checkbox"></div>
  <label class="field">Лимит кэша песен</label>
  <div class="row" id="cache-pills">
    <button type="button" class="pill" data-val="512" onclick="pickCache(512)">512 МБ</button>
    <button type="button" class="pill" data-val="1024" onclick="pickCache(1024)">1 ГБ</button>
    <button type="button" class="pill" data-val="2048" onclick="pickCache(2048)">2 ГБ</button>
    <button type="button" class="pill" data-val="4096" onclick="pickCache(4096)">4 ГБ</button>
  </div>
  <label class="field">Тема карты</label>
  <div class="row" id="theme-pills">
    <button type="button" class="pill" data-val="NIGHT" onclick="pickTheme('NIGHT')">Ночь</button>
    <button type="button" class="pill" data-val="AUTO_SOLAR" onclick="pickTheme('AUTO_SOLAR')">По солнцу</button>
    <button type="button" class="pill" data-val="DAY" onclick="pickTheme('DAY')">День</button>
  </div>
  <div class="switch-row" style="margin-top:6px"><span>Пробки на карте</span><input id="sw-traffic" type="checkbox"></div>
  <div class="switch-row"><span>ДТП и перекрытия</span><input id="sw-incidents" type="checkbox"></div>
  <label class="field">Порог превышения скорости (км/ч)</label>
  <div class="row" id="thr-pills">
    <button type="button" class="pill" data-val="0" onclick="pickThreshold(0)">0</button>
    <button type="button" class="pill" data-val="10" onclick="pickThreshold(10)">+10</button>
    <button type="button" class="pill" data-val="15" onclick="pickThreshold(15)">+15</button>
    <button type="button" class="pill" data-val="20" onclick="pickThreshold(20)">+20</button>
  </div>
  <div class="switch-row" style="margin-top:6px"><span>Звук камер</span><input id="sw-camsound" type="checkbox"></div>
  <div class="switch-row"><span>Голос о камерах</span><input id="sw-camvoice" type="checkbox"></div>
</div>

<div class="save-bar">
  <button type="button" class="primary" onclick="saveSettings()">Сохранить на магнитолу</button>
</div>

<script>
const T = new URLSearchParams(location.search).get('t') || '';
let state = { trackCacheLimitMb: 2048, dayNightMode: 'NIGHT', speedcamOverspeedThresholdKmh: 20 };

function toast(msg, isErr) {
  const el = document.getElementById('toast');
  el.textContent = msg;
  el.className = isErr ? 'err' : 'ok';
  clearTimeout(window._tt);
  window._tt = setTimeout(() => { el.className = ''; }, 3500);
}
function markPills(containerId, val) {
  document.querySelectorAll('#' + containerId + ' .pill').forEach(btn => {
    btn.classList.toggle('active', String(btn.dataset.val) === String(val));
  });
}
function pickCache(v) { state.trackCacheLimitMb = v; markPills('cache-pills', v); }
function pickTheme(v) { state.dayNightMode = v; markPills('theme-pills', v); }
function pickThreshold(v) { state.speedcamOverspeedThresholdKmh = v; markPills('thr-pills', v); }

async function loadState() {
  try {
    const r = await fetch('/api/state?t=' + encodeURIComponent(T));
    if (!r.ok) throw new Error('HTTP ' + r.status);
    const s = await r.json();
    state = s;
    document.getElementById('ver').textContent = 'Подключено • версия ' + s.version;
    const ya = document.getElementById('ya-badge');
    ya.textContent = s.hasYandexToken ? ('Подключено: ' + (s.yandexAccountName || 'аккаунт')) : 'Не подключено';
    ya.className = 'badge' + (s.hasYandexToken ? ' ok' : '');
    const tt = document.getElementById('tt-badge');
    tt.textContent = s.hasTomTomKey ? 'Ключ задан' : 'Не задан';
    tt.className = 'badge' + (s.hasTomTomKey ? ' ok' : '');
    document.getElementById('home-label').textContent = s.homeName || 'не задан';
    document.getElementById('work-label').textContent = s.workName || 'не задана';
    document.getElementById('cam-status').textContent = (s.speedcamSource || 'База камер') + ' • ' + s.speedcamCount + ' точек';
    document.getElementById('sw-autoplay').checked = !!s.autoPlayMusicOnStart;
    document.getElementById('sw-autocache').checked = !!s.autoCacheTracks;
    document.getElementById('sw-traffic').checked = !!s.trafficLayerEnabled;
    document.getElementById('sw-incidents').checked = !!s.incidentsLayerEnabled;
    document.getElementById('sw-camsound').checked = !!s.speedcamSoundEnabled;
    document.getElementById('sw-camvoice').checked = !!s.speedcamVoiceEnabled;
    markPills('cache-pills', s.trackCacheLimitMb);
    markPills('theme-pills', s.dayNightMode);
    markPills('thr-pills', s.speedcamOverspeedThresholdKmh);
    renderVideoLinks(s.videoBookmarks || []);
  } catch (e) {
    toast('Ошибка связи: ' + e.message, true);
  }
}

async function postPatch(patch) {
  const r = await fetch('/api/settings?t=' + encodeURIComponent(T), {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(patch),
  });
  const txt = await r.text();
  if (!r.ok) throw new Error(txt || ('HTTP ' + r.status));
  return txt;
}

async function saveSettings() {
  const patch = {
    autoPlayMusicOnStart: document.getElementById('sw-autoplay').checked,
    autoCacheTracks: document.getElementById('sw-autocache').checked,
    trackCacheLimitMb: state.trackCacheLimitMb,
    dayNightMode: state.dayNightMode,
    trafficLayerEnabled: document.getElementById('sw-traffic').checked,
    incidentsLayerEnabled: document.getElementById('sw-incidents').checked,
    speedcamOverspeedThresholdKmh: state.speedcamOverspeedThresholdKmh,
    speedcamSoundEnabled: document.getElementById('sw-camsound').checked,
    speedcamVoiceEnabled: document.getElementById('sw-camvoice').checked,
  };
  const ya = document.getElementById('ya-token').value.trim();
  if (ya) patch.yandexToken = ya;
  const tt = document.getElementById('tt-key').value.trim();
  if (tt) patch.tomtomApiKey = tt;
  try {
    await postPatch(patch);
    document.getElementById('ya-token').value = '';
    document.getElementById('tt-key').value = '';
    toast('Настройки отправлены на магнитолу', false);
    setTimeout(loadState, 600);
  } catch (e) {
    toast('Ошибка сохранения: ' + e.message, true);
  }
}

async function clearYandex() {
  try { await postPatch({ clearYandexToken: true }); toast('Токен Яндекса очищен', false); setTimeout(loadState, 400); }
  catch (e) { toast(e.message, true); }
}
async function clearTomTom() {
  try { await postPatch({ clearTomTomKey: true }); toast('Ключ TomTom очищен', false); setTimeout(loadState, 400); }
  catch (e) { toast(e.message, true); }
}
async function clearPlace(which) {
  try {
    await postPatch(which === 'home' ? { clearHome: true } : { clearWork: true });
    toast(which === 'home' ? 'Дом сброшен' : 'Работа сброшена', false);
    setTimeout(loadState, 400);
  } catch (e) { toast(e.message, true); }
}

async function searchPlaces() {
  const q = document.getElementById('place-q').value.trim();
  const box = document.getElementById('place-results');
  if (q.length < 2) { box.textContent = 'Введите минимум 2 символа'; return; }
  box.textContent = 'Поиск…';
  try {
    const r = await fetch('/api/search?t=' + encodeURIComponent(T) + '&q=' + encodeURIComponent(q));
    if (!r.ok) throw new Error('HTTP ' + r.status);
    const items = await r.json();
    box.innerHTML = '';
    if (!items.length) { box.textContent = 'Ничего не найдено'; return; }
    items.slice(0, 6).forEach(it => {
      const div = document.createElement('div');
      div.className = 'search-item';
      const title = document.createElement('strong');
      title.textContent = it.name;
      const sub = document.createElement('small');
      sub.textContent = it.subtitle || '';
      const row = document.createElement('div');
      row.className = 'row';
      const bHome = document.createElement('button');
      bHome.type = 'button';
      bHome.textContent = 'Как Дом';
      bHome.onclick = () => savePlace('home', it);
      const bWork = document.createElement('button');
      bWork.type = 'button';
      bWork.textContent = 'Как Работу';
      bWork.onclick = () => savePlace('work', it);
      row.append(bHome, bWork);
      div.append(title, sub, row);
      box.append(div);
    });
  } catch (e) {
    box.textContent = 'Ошибка поиска: ' + e.message;
  }
}

async function savePlace(which, it) {
  const place = { id: which, name: it.name, subtitle: it.subtitle || '', lat: it.lat, lon: it.lon };
  try {
    await postPatch(which === 'home' ? { homePlace: place } : { workPlace: place });
    toast(which === 'home' ? 'Дом сохранён' : 'Работа сохранена', false);
    document.getElementById('place-results').innerHTML = '';
    setTimeout(loadState, 400);
  } catch (e) { toast(e.message, true); }
}

function renderVideoLinks(items) {
  const box = document.getElementById('vid-list');
  if (!box) return;
  box.innerHTML = '';
  const custom = items.filter(it => !it.isBuiltIn);
  if (!custom.length) { box.innerHTML = '<p class="muted">Своих ссылок пока нет.</p>'; return; }
  custom.forEach(it => {
    const div = document.createElement('div');
    div.className = 'search-item';
    const title = document.createElement('strong');
    title.textContent = it.title;
    const sub = document.createElement('small');
    sub.textContent = it.url;
    const del = document.createElement('button');
    del.type = 'button';
    del.className = 'danger';
    del.textContent = 'Удалить';
    del.onclick = () => removeVideoLink(it.id);
    div.append(title, sub, del);
    box.append(div);
  });
}

async function addVideoLink() {
  const url = document.getElementById('vid-url').value.trim();
  const title = document.getElementById('vid-title').value.trim();
  if (!url) { toast('Введите ссылку', true); return; }
  try {
    await postPatch({ addVideoUrl: url, addVideoTitle: title || null });
    document.getElementById('vid-url').value = '';
    document.getElementById('vid-title').value = '';
    toast('Ссылка добавлена в «Видео»', false);
    setTimeout(loadState, 400);
  } catch (e) { toast(e.message, true); }
}

async function removeVideoLink(id) {
  try {
    await postPatch({ removeVideoBookmarkId: id });
    toast('Ссылка удалена', false);
    setTimeout(loadState, 400);
  } catch (e) { toast(e.message, true); }
}

async function uploadSpeedcam() {
  const input = document.getElementById('cam-file');
  if (!input.files || !input.files.length) { toast('Сначала выберите файл камер', true); return; }
  const file = input.files[0];
  try {
    const r = await fetch('/api/speedcam?t=' + encodeURIComponent(T) + '&name=' + encodeURIComponent(file.name), {
      method: 'POST',
      body: file,
    });
    const txt = await r.text();
    if (!r.ok) throw new Error(txt || ('HTTP ' + r.status));
    toast(txt || 'База камер загружена', false);
    input.value = '';
    setTimeout(loadState, 400);
  } catch (e) {
    toast('Ошибка загрузки: ' + e.message, true);
  }
}

loadState();
</script>
</body>
</html>"""
}
