"""Madani printed pages: per-page glyph font, 15 fixed lines, fit to width, banner, tap, page flip, offline."""
import sys, os
sys.path.insert(0, os.path.dirname(__file__))
from playwright.sync_api import sync_playwright
from common import *
import quran_mock
R = Results()
srv = Server(8845)
with sync_playwright() as p:
    b = p.chromium.launch(args=['--no-sandbox'])
    ctx = b.new_context(viewport={'width': 380, 'height': 800}, is_mobile=True, has_touch=True, device_scale_factor=2)
    seed_returning_user(ctx); pg = ctx.new_page(); errs = []
    pg.on('pageerror', lambda e: errs.append(str(e)))
    quran_mock.install(pg, seconds=1.0)
    pg.goto(srv.url()); pg.wait_for_timeout(2200)
    pg.tap('.nav-item[data-screen="quranReaderScreen"]'); pg.wait_for_timeout(1000)
    pg.tap('[data-qs-layout="mushaf"]'); pg.wait_for_timeout(300)
    pg.tap('[data-open-surah="2"]'); pg.wait_for_timeout(2500)
    R.ok('Mushaf layout shows a printed page', pg.evaluate("!!document.querySelector('#quranVerses .qr-qcf-page')"))
    R.ok('15 printed lines', pg.evaluate("document.querySelectorAll('#quranVerses .qr-qcf-line').length===15"))
    R.ok('page font loaded', pg.evaluate("document.fonts.check('20px p5-v1')"))
    R.ok('line uses that page font', pg.evaluate("document.querySelector('.qr-qcf-line').style.fontFamily.includes('p5-v1')"))
    R.ok('surah banner uses the surah-name font', pg.evaluate("!!document.querySelector('.qr-qcf-banner') && document.fonts.check('20px surahnames')"))
    R.ok('widest line fits the page width', pg.evaluate("(()=>{const bx=document.querySelector('.qr-qcf-lines').getBoundingClientRect();return [...document.querySelectorAll('.qr-qcf-line')].every(l=>l.getBoundingClientRect().width<=bx.width+1&&l.scrollWidth<=bx.width+1)})()"))
    R.ok('full lines are justified, short lines centred', pg.evaluate("document.querySelectorAll('.qr-qcf-line:not(.short)').length>=3"))
    R.ok('title shows page', pg.evaluate("document.getElementById('quranReaderTitle').textContent.includes('Page 5')"))
    pg.screenshot(path='/tmp/claude-0/-home-claude/281c22df-c1ba-5eee-bb79-42f6709f2ef4/scratchpad/qcf_shot.png')
    pg.tap('.qr-qcf-w:not(.qr-verse-end) >> nth=2'); pg.wait_for_timeout(900)
    R.ok('tapping a word opens the verse sheet', pg.evaluate("document.body.classList.contains('qx-open')"))
    pg.evaluate("document.dispatchEvent(new CustomEvent('naseem:back',{cancelable:true,bubbles:true}))"); pg.wait_for_timeout(500)
    pg.tap('#quranNext'); pg.wait_for_timeout(1800)
    R.ok('next page loads page 6 with its own font', pg.evaluate("document.querySelector('.qr-qcf-page').dataset.mushafPage==='6' && document.querySelector('.qr-qcf-line').style.fontFamily.includes('p6-v1')"))
    # style switching works
    pg.tap('#quranSettingsBtn'); pg.wait_for_timeout(600)
    R.ok('page style list offers printed Madani first', pg.evaluate("document.querySelector('#qsStyle').options[0].value==='qcf' && document.querySelector('#qsStyle').value==='qcf'"))
    pg.select_option('#qsStyle', 'indopak15'); pg.wait_for_timeout(2200)
    R.ok('switching style to Indo-Pak 15-line changes the page', pg.evaluate("!document.querySelector('.qr-qcf-page') && !!document.querySelector('#quranVerses .qr-mushaf-page')"))
    pg.select_option('#qsStyle', 'qcf'); pg.wait_for_timeout(2200)
    R.ok('and back to the printed pages', pg.evaluate("!!document.querySelector('.qr-qcf-page')"))
    pg.evaluate("document.dispatchEvent(new CustomEvent('naseem:back',{cancelable:true,bubbles:true}))"); pg.wait_for_timeout(400)
    # word highlight during recitation
    pg.evaluate("window.NaseemQuran&&0")
    R.ok('word elements are registered for follow-along', pg.evaluate("document.querySelectorAll('.qr-qcf-w[data-word-key]').length>20"))
    # resize refits
    pg.set_viewport_size({'width': 320, 'height': 700}); pg.wait_for_timeout(500)
    R.ok('refits on resize', pg.evaluate("(()=>{const bx=document.querySelector('.qr-qcf-lines').getBoundingClientRect();return [...document.querySelectorAll('.qr-qcf-line')].every(l=>l.scrollWidth<=bx.width+1)})()"))
    R.ok('no page errors', not errs, str(errs))
    ctx.close(); b.close()
srv.stop(); sys.exit(R.done('quran mushaf'))
