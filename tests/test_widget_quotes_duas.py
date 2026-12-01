import os, sys, json
from playwright.sync_api import sync_playwright
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import Server, open_settings

srv=Server(8797)
try:
    with sync_playwright() as p:
        browser=p.chromium.launch(executable_path=os.environ.get('CHROMIUM_PATH'),args=['--no-sandbox'])
        ctx=browser.new_context(viewport={'width':360,'height':800},is_mobile=True,has_touch=True)
        ctx.add_init_script("localStorage.setItem('naseem-onboarding-complete-v1','1')")
        page=ctx.new_page();errors=[];page.on('pageerror',lambda e:errors.append(str(e)))
        page.goto(srv.url());page.wait_for_timeout(900)
        page.evaluate("""() => { window.__meal=[]; window.__refl=[]; window.NoorNative.widgets={
          setStyle:async()=>true,setCustomWidget:async()=>true,setPrayerTimes:async()=>true,setTasbeeh:async()=>true,setHijriDate:async()=>true,
          setReflection:async x=>{window.__refl.push(x);return true;},
          setMealDuas:async x=>{window.__meal.push(x);return true;}
        }; }""")
        # quote of the day exists and is sourced
        page.wait_for_selector('#quoteOfDay [data-q-text]',state='attached',timeout=8000)
        page.wait_for_function("document.querySelector('#quoteOfDay [data-q-count]').textContent.includes('/')",timeout=8000)
        t0=page.inner_text('#quoteOfDay [data-q-text]') if page.is_visible('#quoteOfDay') else page.evaluate("document.querySelector('#quoteOfDay [data-q-text]').textContent")
        assert len(t0)>20,t0
        src=page.evaluate("document.querySelector('#quoteOfDay [data-q-src]').textContent")
        assert ('Bukhari' in src or 'Muslim' in src or 'Tirmidhi' in src or 'Dawud' in src or 'Sirah' in src or 'Hisham' in src or 'Hakim' in src or 'Majah' in src or 'Nasa' in src or 'Hilyat' in src or 'Jami' in src or 'Adab' in src or 'Musnad' in src or 'Kathir' in src or 'Barr' in src or 'Tabarani' in src or 'Bayhaqi' in src or 'Shaybah' in src),src
        n=page.evaluate("window.NaseemQuotes.count");assert n>=100,n
        # day-of-year rule shared with the Android widget
        idx=page.evaluate("""()=>{const d=new Date();const doy=Math.floor((new Date(d.getFullYear(),d.getMonth(),d.getDate())-new Date(d.getFullYear(),0,0))/864e5);return (doy-1)%window.NaseemQuotes.count}""")
        today=page.evaluate("window.NaseemQuotes.today().id");assert today==idx+1,(today,idx)
        page.evaluate("document.getElementById('quoteNext').click()")
        t1=page.evaluate("document.querySelector('#quoteOfDay [data-q-text]').textContent");assert t1!=t0
        # Widget Studio dua chooser
        open_settings(page);page.wait_for_timeout(100)
        page.click('.you-shortcut[data-open-screen="featuresScreen"]');page.wait_for_timeout(100)
        page.click('[data-open-v404="widgets"]');page.wait_for_timeout(300)
        page.wait_for_selector('#studioMealCard .studio-dua-opt',timeout=8000)
        ids=page.evaluate("[...document.querySelectorAll('.studio-dua-opt')].map(c=>c.value+':'+c.dataset.when+':'+c.checked)")
        assert any(x.startswith('i-dhahaba:iftar:true') for x in ids),ids
        assert not any('laka' in x for x in ids)
        page.evaluate("document.querySelectorAll('.studio-dua-opt[data-when=\"iftar\"]').forEach(c=>c.checked=false)")
        page.click('#studioMealSave')
        assert 'at least one' in page.inner_text('#studioMealStatus')
        page.check('.studio-dua-opt[value="i-taqabbal"]');page.check('.studio-dua-opt[value="i-dhahaba"]')
        page.click('#studioMealSave');page.wait_for_timeout(150)
        calls=page.evaluate('window.__meal');last=calls[-1]
        assert set(last['iftar'].split(','))=={'i-taqabbal','i-dhahaba'},last
        assert last['suhoor'],last
        stored=page.evaluate("JSON.parse(localStorage.getItem('naseem-meal-duas-v1'))")
        assert 'i-dhahaba' in stored['iftar']
        assert 'synced' in page.inner_text('#studioMealStatus')
        # accent "auto" exists and is the default
        assert page.evaluate("document.getElementById('studioWidgetAccent').value")=='auto'
        assert not errors,errors
        print('Quotes and Suhoor/Iftar dua choices OK, quotes:',n)
        browser.close()
finally:
    srv.stop() if hasattr(srv,'stop') else None
