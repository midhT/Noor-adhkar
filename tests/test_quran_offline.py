"""Offline: save text, translations+Tajweed, tafsir; then cut Quran.com and confirm they still render."""
import sys, os
sys.path.insert(0, os.path.dirname(__file__))
from playwright.sync_api import sync_playwright
from common import *
import quran_mock
R = Results()
srv = Server(8844)
with sync_playwright() as p:
    b = p.chromium.launch(args=['--no-sandbox'])
    ctx = b.new_context(viewport={'width': 380, 'height': 800}, is_mobile=True, has_touch=True)
    seed_returning_user(ctx); pg = ctx.new_page(); errs = []
    pg.on('pageerror', lambda e: errs.append(str(e)))
    quran_mock.install(pg, seconds=1.0)
    pg.goto(srv.url()); pg.wait_for_timeout(2200)
    pg.tap('.nav-item[data-screen="quranReaderScreen"]'); pg.wait_for_timeout(1000)
    pg.tap('[data-open-surah="2"]'); pg.wait_for_timeout(1400)
    pg.tap('#quranSettingsBtn'); pg.wait_for_timeout(600)
    pg.tap('[data-qs-tab="tr"]'); pg.wait_for_timeout(900)
    pg.tap('[data-qs-quick="english"]'); pg.wait_for_timeout(1200)
    pg.tap('[data-qs-tab="tf"]'); pg.wait_for_timeout(500)
    pg.tap('[data-qs-tfquick="english"]'); pg.wait_for_timeout(300)
    pg.tap('[data-qs-tab="off"]'); pg.wait_for_timeout(500)
    R.ok('Offline tab has four save rows', pg.evaluate("document.querySelectorAll('[data-qs-dl]').length===4"))
    for k in ('text', 'mp', 'tr', 'tf'):
        pg.tap(f'[data-qs-dl="{k}"]')
        pg.wait_for_function(f"/^Saved/.test(document.querySelector('[data-qs-dlmsg=\"{k}\"]').textContent)", timeout=240000)
        R.ok(f'{k} saved', True)
    pg.wait_for_function("/Mushaf pages 604/.test((document.getElementById('qsOffStat')||{}).textContent||'')", timeout=60000)
    R.ok('status line shows saved counts', pg.evaluate("/Mushaf pages 604\\/604/.test(document.getElementById('qsOffStat').textContent)"), pg.evaluate("document.getElementById('qsOffStat').textContent"))
    # go offline
    pg.route('**/api.quran.com/**', lambda r: r.abort())
    pg.evaluate("document.dispatchEvent(new CustomEvent('naseem:back',{cancelable:true,bubbles:true}))"); pg.wait_for_timeout(400)
    pg.reload(); pg.wait_for_timeout(2500)
    pg.tap('.nav-item[data-screen="quranReaderScreen"]'); pg.wait_for_timeout(1000)
    pg.tap('[data-open-surah="2"]'); pg.wait_for_timeout(2200)
    R.ok('offline: verses render', pg.evaluate("document.querySelectorAll('#quranVerses .quran-ayah').length>0"))
    R.ok('offline: translation renders', pg.evaluate("document.querySelectorAll('#quranVerses .qs-tr').length>0"))
    pg.tap('#quranSettingsBtn'); pg.wait_for_timeout(500)
    pg.tap('[data-qs-tab="read"]'); pg.wait_for_timeout(300)
    pg.tap('[data-qs-script="tajweed"]'); pg.wait_for_timeout(1800)
    R.ok('offline: Tajweed renders', pg.evaluate("!!document.querySelector('#quranVerses .tj-ghunnah')"))
    pg.evaluate("document.dispatchEvent(new CustomEvent('naseem:back',{cancelable:true,bubbles:true}))"); pg.wait_for_timeout(400)
    pg.tap('#quranBack'); pg.wait_for_timeout(600); pg.tap('#quranHome [data-qs-layout="mushaf"]'); pg.wait_for_timeout(300)
    pg.tap('[data-open-surah="3"]'); pg.wait_for_timeout(2500)
    R.ok('offline: printed Mushaf page renders', pg.evaluate("document.querySelectorAll('#quranVerses .qr-qcf-line').length>=8"))
    R.ok('no page errors', not errs, str(errs))
    ctx.close(); b.close()
srv.stop(); sys.exit(R.done("quran offline"))
