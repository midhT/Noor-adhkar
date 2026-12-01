/* Daily quotes + Suhoor/Iftar dua choices for Widget Studio and Glance. Data: data/quotes.json, data/duas.json (also bundled in the APK for the widgets). */
(function () {
  'use strict';
  var MEAL_KEY = 'naseem-meal-duas-v1';
  var cache = {};
  function load(name) {
    if (cache[name]) return cache[name];
    cache[name] = fetch('data/' + name + '.json').then(function (r) { return r.ok ? r.json() : null; }).catch(function () { return null; });
    return cache[name];
  }
  function dayOfYear(d) {
    d = d || new Date();
    return Math.floor((new Date(d.getFullYear(), d.getMonth(), d.getDate()) - new Date(d.getFullYear(), 0, 0)) / 864e5);
  }
  function quoteIndex(n, offset) { return (((dayOfYear() - 1 + (offset || 0)) % n) + n) % n; }
  function el(tag, cls, text) { var e = document.createElement(tag); if (cls) e.className = cls; if (text != null) e.textContent = text; return e; }
  function store(key, fallback) { try { return JSON.parse(localStorage.getItem(key)) || fallback; } catch (_) { return fallback; } }

  /* ---- Quote of the day ---- */
  function renderQuote(host, quotes, offset) {
    var n = quotes.length, i = quoteIndex(n, offset), q = quotes[i];
    host.querySelector('[data-q-text]').textContent = '“' + q.t + '”';
    host.querySelector('[data-q-by]').textContent = '— ' + q.a;
    host.querySelector('[data-q-src]').textContent = q.s + (q.g ? ' · ' + q.g : '');
    host.querySelector('[data-q-count]').textContent = (i + 1) + ' / ' + n;
  }
  function initQuote() {
    var glance = document.getElementById('glanceScreen');
    if (!glance || document.getElementById('quoteOfDay')) return !!document.getElementById('quoteOfDay');
    var anchor = glance.querySelector('.v404-card');
    if (!anchor) return false;
    var card = el('div', 'v404-card'); card.id = 'quoteOfDay';
    var row = el('div', 'v404-row'); row.appendChild(el('span', 'eyebrow', 'QUOTE OF THE DAY')); row.appendChild(el('span', 'v404-live-dot', 'OFFLINE'));
    var art = el('article', 'v404-glance');
    var text = el('p', null, 'Loading…'); text.setAttribute('data-q-text', '');
    var by = el('strong', null, ''); by.setAttribute('data-q-by', '');
    var src = el('small', null, ''); src.setAttribute('data-q-src', '');
    art.appendChild(text); art.appendChild(by); art.appendChild(el('br')); art.appendChild(src);
    var nav = el('div', 'v404-row');
    var prev = el('button', 'v404-secondary', 'Previous'); prev.type = 'button'; prev.id = 'quotePrev';
    var count = el('span', 'v404-note', ''); count.setAttribute('data-q-count', '');
    var next = el('button', 'v404-secondary', 'Next'); next.type = 'button'; next.id = 'quoteNext';
    nav.appendChild(prev); nav.appendChild(count); nav.appendChild(next);
    var note = el('p', 'v404-note', '');
    note.textContent = 'Sayings of the Prophet ﷺ and the Companions, each with its source. The home-screen widget shows today’s quote.';
    card.appendChild(row); card.appendChild(art); card.appendChild(nav); card.appendChild(note);
    anchor.parentNode.insertBefore(card, anchor);
    load('quotes').then(function (d) {
      var quotes = d && d.quotes; if (!quotes || !quotes.length) { text.textContent = 'Quotes are unavailable offline right now.'; return; }
      var off = 0; renderQuote(card, quotes, off);
      prev.addEventListener('click', function () { off -= 1; renderQuote(card, quotes, off); });
      next.addEventListener('click', function () { off += 1; renderQuote(card, quotes, off); });
      window.NaseemQuotes = { count: quotes.length, today: function () { return quotes[quoteIndex(quotes.length, 0)]; } };
      var t = quotes[quoteIndex(quotes.length, 0)];
      try { window.NoorNative && window.NoorNative.widgets && window.NoorNative.widgets.setReflection && window.NoorNative.widgets.setReflection({ text: t.t, source: t.a + ' · ' + t.s }); } catch (_) {}
    });
    return true;
  }

  /* ---- Suhoor / Iftar dua choice ---- */
  function selection(duas) {
    var saved = store(MEAL_KEY, null), out = { suhoor: [], iftar: [] };
    ['suhoor', 'iftar'].forEach(function (w) {
      var ids = saved && Array.isArray(saved[w]) ? saved[w] : null;
      out[w] = duas.filter(function (d) { return d.when === w && (ids ? ids.indexOf(d.id) >= 0 : d.default); }).map(function (d) { return d.id; });
    });
    return out;
  }
  function initMeal() {
    var theme = document.getElementById('studioWidgetTheme');
    if (!theme) return false;
    if (document.getElementById('studioMealCard')) return true;
    var anchor = theme.closest('.v404-card'); if (!anchor) return false;
    var card = el('div', 'v404-card v404-widget-card'); card.id = 'studioMealCard';
    var row = el('div', 'v404-row'); row.appendChild(el('span', 'eyebrow', 'SUHOOR & IFTAR WIDGET')); row.appendChild(el('span', 'v404-live-dot', 'AUTHENTIC DUAS'));
    card.appendChild(row);
    card.appendChild(el('p', 'v404-note', 'Shows both times, a live countdown and a dua for the next one. Choose which duas it may show; tap the dua on the widget to see the next one.'));
    var lists = el('div'); card.appendChild(lists);
    var save = el('button', 'v404-primary', 'Save dua choices'); save.type = 'button'; save.id = 'studioMealSave';
    var status = el('p', 'v404-note', ''); status.id = 'studioMealStatus'; status.setAttribute('aria-live', 'polite');
    card.appendChild(save); card.appendChild(status);
    anchor.parentNode.insertBefore(card, anchor);
    load('duas').then(function (d) {
      var duas = d && d.duas; if (!duas) { lists.appendChild(el('p', 'v404-note', 'Dua list unavailable.')); return; }
      var sel = selection(duas);
      [['suhoor', 'Suhoor'], ['iftar', 'Iftar']].forEach(function (pair) {
        lists.appendChild(el('span', 'eyebrow', pair[1].toUpperCase()));
        duas.filter(function (x) { return x.when === pair[0]; }).forEach(function (x) {
          var label = el('label', 'v404-label');
          var cb = document.createElement('input'); cb.type = 'checkbox'; cb.className = 'studio-dua-opt'; cb.value = x.id; cb.setAttribute('data-when', x.when);
          cb.checked = sel[x.when].indexOf(x.id) >= 0;
          label.appendChild(cb);
          label.appendChild(document.createTextNode(' ' + x.tr + ' — ' + x.src + ' (' + x.grade + ')'));
          lists.appendChild(label);
        });
      });
      lists.appendChild(el('p', 'v404-note', 'Only authentic items are listed. There is no established fixed wording for the suhoor intention, so suhoor offers authentic eating duas and the suhoor hadith reminder.'));
      save.addEventListener('click', function () {
        var pick = { suhoor: [], iftar: [] };
        card.querySelectorAll('.studio-dua-opt:checked').forEach(function (c) { pick[c.getAttribute('data-when')].push(c.value); });
        if (!pick.suhoor.length || !pick.iftar.length) { status.textContent = 'Choose at least one dua for Suhoor and one for Iftar.'; return; }
        try { localStorage.setItem(MEAL_KEY, JSON.stringify(pick)); } catch (_) {}
        var w = window.NoorNative && window.NoorNative.widgets;
        Promise.resolve(w && w.setMealDuas ? w.setMealDuas({ suhoor: pick.suhoor.join(','), iftar: pick.iftar.join(',') }) : false).then(function (ok) {
          status.textContent = ok ? 'Saved and synced to your Suhoor & Iftar widget.' : 'Saved on this device. Install the updated Android app to sync the widget.';
        });
      });
      // push the saved choice so the widget matches it after an update
      var w0 = window.NoorNative && window.NoorNative.widgets, saved = store(MEAL_KEY, null);
      if (saved && w0 && w0.setMealDuas) w0.setMealDuas({ suhoor: (saved.suhoor || []).join(','), iftar: (saved.iftar || []).join(',') });
    });
    return true;
  }

  function boot() {
    var tries = 0;
    (function tick() {
      var a = initQuote(), b = initMeal();
      if ((!a || !b) && tries++ < 40) setTimeout(tick, 250);
    })();
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', boot); else boot();
})();
