// Shared code for all statistics pages: helpers, navigation, the Period dropdown and auto-refresh.

const REFRESH_MS = 5000;
const PERIOD_STORAGE_KEY = 'messageWorkflow.period';

const nf = new Intl.NumberFormat();
const pct = (n, total) => total ? (100 * n / total).toFixed(1) + '%' : '0.0%';
const fmtTime = iso => iso ? new Date(iso).toLocaleString(undefined,
  { weekday: 'short', day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' }) : '';

function el(tag, attrs = {}, ...children) {
  const e = document.createElement(tag);
  for (const [k, v] of Object.entries(attrs)) {
    if (k === 'style') e.style.cssText = v;
    else if (k.startsWith('on')) e.addEventListener(k.slice(2), v);
    else e.setAttribute(k, v);
  }
  for (const c of children) e.append(c);
  return e;
}

// ---- Period ---------------------------------------------------------------

// The period comes from the address bar (?period=...), so it survives reloads and can be
// shared; otherwise from the last one chosen in this browser; otherwise "all".
let currentPeriod = (() => {
  const fromUrl = new URLSearchParams(location.search).get('period');
  if (fromUrl) return fromUrl;
  try { return localStorage.getItem(PERIOD_STORAGE_KEY) || 'all'; } catch { return 'all'; }
})();

function setPeriod(id) {
  currentPeriod = id;
  try { localStorage.setItem(PERIOD_STORAGE_KEY, id); } catch { /* storage unavailable */ }
  const url = new URL(location.href);
  if (id === 'all') url.searchParams.delete('period'); else url.searchParams.set('period', id);
  history.replaceState(null, '', url);
  updateNav();
}

// Keep the chosen period when moving between tabs.
function updateNav() {
  for (const a of document.querySelectorAll('.tabs a')) {
    const path = a.dataset.path;
    a.href = path + (currentPeriod === 'all' ? '' : '?period=' + encodeURIComponent(currentPeriod));
    if (path === location.pathname) a.setAttribute('aria-current', 'page');
  }
}

// Fill the dropdown from the server's list (once) and show the period the server actually used.
function syncPeriodSelect(data) {
  const select = document.getElementById('period');
  if (select.options.length === 0) {
    select.replaceChildren(...data.periods.map(p => el('option', { value: p.id }, p.label)));
  }
  if (data.period.id !== currentPeriod) setPeriod(data.period.id);
  select.value = data.period.id;
}

function describePeriod(period) {
  if (!period.from) return 'All messages';
  return `${period.label}: ${fmtTime(period.from)} – ${period.to ? fmtTime(period.to) : 'now'}`;
}

// ---- Loading --------------------------------------------------------------

function showStatus(ok, text) {
  document.getElementById('dot').className = 'status-dot' + (ok ? '' : ' err');
  document.getElementById('updated').textContent = text;
}

/**
 * Loads apiPath (with the current period added) every few seconds, and immediately when
 * the period changes, passing the JSON to render(). Out-of-date responses are ignored.
 */
function startAutoRefresh(apiPath, render) {
  let latestRequest = 0;

  async function refresh() {
    const request = ++latestRequest;
    const errBox = document.getElementById('error');
    const sep = apiPath.includes('?') ? '&' : '?';
    try {
      const res = await fetch(apiPath + sep + 'period=' + encodeURIComponent(currentPeriod), { cache: 'no-store' });
      const data = await res.json();
      if (!res.ok) throw new Error(data.error || res.statusText);
      if (request !== latestRequest) return;
      syncPeriodSelect(data);
      render(data);
      errBox.style.display = 'none';
      showStatus(true, 'Updated ' + new Date().toLocaleTimeString());
    } catch (e) {
      if (request !== latestRequest) return;
      errBox.textContent = 'Could not load statistics: ' + e.message +
        (e instanceof TypeError ? ' (is the Java app still running?)' : '');
      errBox.style.display = 'block';
      showStatus(false, 'Update failed ' + new Date().toLocaleTimeString());
    }
  }

  document.getElementById('period').addEventListener('change', e => {
    setPeriod(e.target.value);
    refresh();
  });
  updateNav();
  refresh();
  setInterval(refresh, REFRESH_MS);
}
