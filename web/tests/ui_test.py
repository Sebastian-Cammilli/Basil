"""Smoke test of Basil for iPhone in a phone-sized Chrome: every tab, the main flows, backups. Fails on any JS error."""
import subprocess, sys, time, os, json, re
from playwright.sync_api import sync_playwright
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
import shutil, urllib.request
shutil.rmtree(os.path.join(ROOT, 'share', 'sync'), ignore_errors=True)
srv = subprocess.Popen([sys.executable, os.path.join(ROOT, 'share/serve.py'), '--dir', os.path.join(ROOT, 'dist/basil-iphone'), '--port', '8765'],
                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
time.sleep(1.2)
errors = []
def settings(pg, topic):
    """Settings open from the gear; each topic has its own page."""
    pg.locator('#topAction button').last.click() if pg.locator('.t-settings').count() == 0 else pg.locator('#topBack button').click()
    time.sleep(0.2); pg.click('[data-topic=%s]' % topic); time.sleep(0.3)
def meal(pg, k): return pg.locator('.card.meal').nth(k)
def plan_json(pg): return pg.evaluate("new Promise(r => setTimeout(() => { const q = indexedDB.open('basil', 1); q.onsuccess = () => { const g = q.result.transaction('kv').objectStore('kv').get('state'); g.onsuccess = () => r(g.result); }; }, 400))")
shots = '/tmp/shots'
try:
    with sync_playwright() as p:
        b = p.chromium.launch(executable_path='/usr/bin/google-chrome', args=['--no-sandbox'])
        ctx = b.new_context(viewport={'width': 390, 'height': 844}, device_scale_factor=2, is_mobile=True, has_touch=True, locale='en-GB', accept_downloads=True)
        pg = ctx.new_page()
        pg.set_default_timeout(6000)
        pg.on('pageerror', lambda e: errors.append('pageerror: %s %s' % (e, e.stack)))
        pg.on('response', lambda r: print('HTTP', r.status, r.request.method, r.url, r.request.headers.get('if-match'), r.request.headers.get('if-none-match')) if r.status >= 400 else None)
        pg.on('console', lambda m: errors.append('console: ' + m.text) if m.type == 'error' else None)
        pg.goto('http://localhost:8765/')
        pg.wait_for_selector('text=Welcome to Basil')
        pg.screenshot(path=shots + '/01-welcome.png')
        pg.click('text=Set up my plan')
        pg.click('#topBack button'); pg.wait_for_selector('text=Welcome to Basil'); pg.click('text=Set up my plan')  # setup can go back
        pg.click('button.chip:has-text("Vegetarian")')
        pg.click('button.chip:has-text("Gluten")')
        pg.click('button.btn.primary:has-text("Next")')
        pg.click('button.chip:has-text("Breakfast")')
        pg.click('button.chip:has-text("Mon")'); pg.click('button.chip:has-text("Tue")')
        pg.click('button.btn.primary:has-text("Next")')
        pg.screenshot(path=shots + '/00-step3.png')
        pg.click('button.chip:has-text("Coop")', timeout=4000); pg.click('button.chip:has-text("Lidl")')
        pg.click('text=Plan my week')
        pg.wait_for_selector('#tabs button.on')
        time.sleep(0.4)
        pg.screenshot(path=shots + '/02-plan.png')
        # the plan opens on today, with a day strip and today's meals
        assert pg.locator('.days button.on.today').count() == 1, 'opens on today'
        n0 = pg.locator('.card.meal .name').all_inner_texts()
        # swap offers a few recipes; Undo brings the old one back
        meal(pg, 0).locator('.acts button:has-text("Swap")').click(); time.sleep(0.4)
        assert 1 <= pg.locator('.sheet.on .list-item').count() <= 4, 'suggestions'
        pg.locator('.sheet.on .list-item').first.click(); time.sleep(0.5)
        assert pg.locator('.card.meal .name').first.inner_text() != n0[0], 'swapped'
        # a background message (here: new version ready) must wait while Undo is on offer
        pg.evaluate("navigator.serviceWorker.dispatchEvent(new Event('controllerchange'))"); time.sleep(0.2)
        assert 'Undo' in pg.locator('#toast').inner_text(), 'undo stays'
        pg.click('#toast button'); time.sleep(0.4)
        assert pg.locator('.card.meal .name').all_inner_texts() == n0, 'undo swap'
        # cooking logs it, marks it and can be undone completely (plan, kitchen, food log, history)
        before = plan_json(pg)
        k = pg.locator('.card.meal').count() - 1
        first = meal(pg, k).locator('.acts button').first
        first.click(); time.sleep(0.4); pg.click('.sheet.on .btn.primary'); time.sleep(0.5)
        st = plan_json(pg); assert len(st['tables']['food_log']) == len(before['tables'].get('food_log', [])) + 1, 'logged'
        pg.click('#toast button'); time.sleep(0.4); st = plan_json(pg)
        for tb in ('plan', 'food_log', 'history', 'fridge'): assert st['tables'].get(tb, []) == before['tables'].get(tb, []), 'undo restores ' + tb
        # another day, then back to today
        pg.locator('.days button').nth(6).click(); time.sleep(0.2)
        assert pg.locator('.days button').nth(6).get_attribute('aria-selected') == 'true', 'other day'
        pg.click('#tabs button:has-text("Plan")'); time.sleep(0.2)
        assert pg.locator('.days button.on.today').count() == 1, 'back to today'
        # open a recipe and cook mode
        meal(pg, 1).locator('.name').click(); time.sleep(0.4)
        pg.screenshot(path=shots + '/03-recipe.png')
        pg.click('text=Cook mode'); time.sleep(0.3)
        pg.screenshot(path=shots + '/04-cook.png')
        pg.click('.cook .nav .btn.primary'); time.sleep(0.2)
        pg.locator('.page .icon-btn').first.click(); time.sleep(0.4)
        if pg.locator('.page').count(): pg.locator('.page .icon-btn').first.click(); time.sleep(0.3)
        # shop
        pg.click('#tabs button:has-text("Shop")'); time.sleep(0.4)
        pg.screenshot(path=shots + '/05-shop.png')
        assert pg.locator('.tick.done').count() == 0
        for _ in range(2): pg.locator('.tick:not(.done) .name').first.click(); time.sleep(0.3)  # anywhere on the line ticks it
        assert pg.locator('.tick.done').count() == 2, 'ticked'
        pg.click('text=Shops, prices and receipts'); time.sleep(0.2)
        pg.click('text=Split by aisle…'); time.sleep(0.4)
        pg.locator('.sheet.on button.chip:has-text("Lidl")').first.click()
        pg.click('.sheet.on .btn.primary'); time.sleep(0.4)
        if pg.locator('text=Put 2 items in the Kitchen').count():
            pg.click('text=Put 2 items in the Kitchen'); time.sleep(0.4); pg.click('.sheet.on .btn.primary'); time.sleep(0.4)
        pg.screenshot(path=shots + '/06-shop-after.png')
        # recipes tab + editor + import
        pg.click('#tabs button:has-text("Recipes")'); time.sleep(0.4)
        pg.fill('input[type=search]', 'pasta'); time.sleep(0.3)
        pg.screenshot(path=shots + '/07-recipes.png')
        pg.locator('#topAction button').first.click(); pg.click('text=Import a recipe (paste text or page)'); time.sleep(0.4)
        pg.fill('.sheet.on textarea', "Pasta e ceci della nonna\n320 g di pasta corta\nun barattolo di ceci\nuno spicchio d'aglio\n1 rametto di rosmarino\n2 cucchiai di olio\n100 g di nduja calabrese\nProcedimento\nSoffriggi aglio e rosmarino nell'olio per 2 minuti.\nAggiungi i ceci e cuoci 10 minuti.")
        pg.click('.sheet.on .btn.primary'); time.sleep(0.5)
        pg.screenshot(path=shots + '/08-editor.png')
        pg.click('text=Save recipe'); time.sleep(0.6)
        if pg.locator('.sheet.on').count(): pg.click('.sheet.on .btn.primary'); time.sleep(0.4)
        pg.locator('.page .icon-btn').first.click(); time.sleep(0.4)
        # kitchen
        pg.click('#tabs button:has-text("Kitchen")'); time.sleep(0.3)
        pg.click('#topAction button[aria-label="Add food"]'); time.sleep(0.4)
        pg.fill('.sheet.on input[type=search]', 'olive'); time.sleep(0.2)
        pg.locator('.sheet.on .list-item').first.click(); time.sleep(0.4)
        pg.click('.sheet.on .btn.primary'); time.sleep(0.4)
        pg.screenshot(path=shots + '/09-kitchen.png')
        # nutrition
        pg.click('#tabs button:has-text("Nutrition")'); time.sleep(0.3)
        pg.click('text=Quick entry'); time.sleep(0.3)
        pg.fill('.sheet.on input[type=text]', 'Espresso'); pg.locator('.sheet.on input[type=number]').first.fill('3')
        pg.click('.sheet.on .btn.primary'); time.sleep(0.6)
        pg.locator('.sheet.on .list-item').first.click(); time.sleep(0.4)
        pg.screenshot(path=shots + '/10-nutrition.png')
        # settings + export
        settings(pg, 'data')
        pg.screenshot(path=shots + '/11-settings.png', full_page=False)
        pg.click('text=Export backup'); time.sleep(0.5)
        with pg.expect_download() as dl:
            pg.click('.sheet.on button:has-text("Without passphrase")')
        path = dl.value.path()
        bk = json.load(open(path)); shutil.copy(path, '/tmp/iphone-export.json')
        # locked export: passphrase → encrypted file Android can open (tests/fixtures checks the format both ways)
        pg.click('text=Export backup'); time.sleep(0.5)
        pg.locator('.sheet.on input[type=password]').nth(0).fill('correct horse')
        pg.locator('.sheet.on input[type=password]').nth(1).fill('correct horse')
        with pg.expect_download() as dl2:
            pg.click('.sheet.on .btn.primary')
        enc = json.load(open(dl2.value.path())); shutil.copy(dl2.value.path(), '/tmp/iphone-export-locked.json')
        assert enc.get('encrypted') == 1 and enc['kdf'] == 'PBKDF2-SHA256' and 'tables' not in enc, 'encrypted export'
        assert bk['format'] == 3 and bk['tables']['plan'] and bk['tables']['meta'], 'export'
        assert any('nonna' in r['json'].lower() for r in bk['tables']['custom_recipes']), 'own recipe exported'
        # reminders → calendar file
        settings(pg, 'remind')
        pg.locator('label.check:has-text("What\'s for dinner") input').check(); time.sleep(0.3)
        with pg.expect_download() as cal:
            pg.click('text=Add this week to Calendar')
        ics = open(cal.value.path()).read()
        assert ics.startswith('BEGIN:VCALENDAR') and 'VALARM' in ics, 'calendar file'
        # sync: first upload from the iPhone
        print('STEP sync1')
        settings(pg, 'data')
        pg.click('text=Sync now'); time.sleep(1.2)
        st = json.loads(urllib.request.urlopen(urllib.request.Request('http://127.0.0.1:8765/dav/')).read())
        assert st['files'] == ['basil-backup.json'], 'uploaded: %s' % st
        # "Android" changes the server copy (If-Match with the current ETag, as Basil on Android does)
        opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
        r = opener.open(urllib.request.Request('http://127.0.0.1:8765/dav/basil-backup.json'))
        etag, remote = r.headers['ETag'], json.loads(r.read())
        remote['device'] = 'Galaxy Z Fold'
        remote['tables']['extras'] = [{'pos': 0, 'text': 'Panettone from Android'}]
        req = urllib.request.Request('http://127.0.0.1:8765/dav/basil-backup.json', data=json.dumps(remote).encode(), method='PUT', headers={'If-Match': etag, 'Content-Type': 'application/json'})
        assert opener.open(req).status in (200, 204), 'android put'
        pg.click('text=Sync now'); time.sleep(1.5)
        pg.click('#tabs button:has-text("Shop")'); time.sleep(0.4)
        assert 'Panettone from Android' in pg.locator('#main').inner_text(), 'iPhone got the Android change'
        # both change → conflict choice offered
        print('STEP conflict')
        pg.fill('.quickadd input', 'Mandarini'); pg.keyboard.press('Enter'); time.sleep(0.3)
        r = opener.open(urllib.request.Request('http://127.0.0.1:8765/dav/basil-backup.json')); etag, remote = r.headers['ETag'], json.loads(r.read())
        remote['tables']['extras'].append({'pos': 1, 'text': 'Torrone'})
        opener.open(urllib.request.Request('http://127.0.0.1:8765/dav/basil-backup.json', data=json.dumps(remote).encode(), method='PUT', headers={'If-Match': etag}))
        settings(pg, 'data')
        pg.click('text=Sync now'); time.sleep(1.5)
        # different records changed on each phone: merged without asking (2.3)
        assert pg.locator('.sheet.on').count() == 0, 'no question for a clean merge'
        final = json.loads(opener.open(urllib.request.Request('http://127.0.0.1:8765/dav/basil-backup.json')).read())
        texts = [x['text'] for x in final['tables']['extras']]
        assert 'Mandarini' in texts and 'Torrone' in texts and 'Panettone from Android' in texts, 'merged both phones: %s' % texts
        pg.click('#tabs button:has-text("Shop")'); time.sleep(0.4)
        assert 'Torrone' in pg.locator('#main').inner_text(), 'iPhone shows the merged list'
        # the same record changed on both (the plan): asked, and "this phone wins" keeps the iPhone's plan
        print('STEP clash')
        pg.click('#tabs button:nth-child(1)'); time.sleep(0.3)
        meal(pg, 0).locator('.acts button:has-text("Swap")').click(); time.sleep(0.4); pg.locator('.sheet.on .list-item').first.click(); time.sleep(0.6)
        r = opener.open(urllib.request.Request('http://127.0.0.1:8765/dav/basil-backup.json')); etag, remote = r.headers['ETag'], json.loads(r.read())
        pj = json.loads(remote['tables']['plan'][0]['json']); pj['created'] = pj.get('created', 0) + 1
        remote['tables']['plan'][0]['json'] = json.dumps(pj)
        remote['tables']['extras'].append({'pos': 9, 'text': 'Pandoro'})
        opener.open(urllib.request.Request('http://127.0.0.1:8765/dav/basil-backup.json', data=json.dumps(remote).encode(), method='PUT', headers={'If-Match': etag}))
        settings(pg, 'data')
        pg.click('text=Sync now'); time.sleep(1.5)
        assert pg.locator('.sheet.on:has-text("clash")').count() == 1, 'clash asked'
        pg.click('.sheet.on .list-item:has-text("this phone wins")'); time.sleep(1.5)
        final = json.loads(opener.open(urllib.request.Request('http://127.0.0.1:8765/dav/basil-backup.json')).read())
        texts = [x['text'] for x in final['tables']['extras']]
        assert 'Pandoro' in texts, 'non-clashing change still merged: %s' % texts
        assert json.loads(final['tables']['plan'][0]['json']).get('created') != pj['created'], 'iPhone plan kept'
        assert len(os.listdir(os.path.join(ROOT, 'share', 'sync', 'history'))) >= 2, 'server kept history'
        pg.screenshot(path=shots + '/11b-sync.png')
        # import the Android v1.9 fixture backup
        print('STEP import')
        with pg.expect_file_chooser() as fc:
            pg.click('text=Import backup')
        fc.value.set_files(os.path.join(ROOT, '..', 'tests', 'fixtures', 'v19-backup.json'))
        time.sleep(0.4); pg.click('.sheet.on .btn.primary'); time.sleep(0.8)
        pg.click('#tabs button:nth-child(1)'); time.sleep(0.4)
        pg.screenshot(path=shots + '/12-after-import.png')
        lang_it = pg.locator('#tabs').inner_text()
        assert 'Piano' in lang_it or 'Spesa' in lang_it, 'Italian after importing an Italian backup: ' + lang_it
        # reload: data persisted
        pg.reload(); time.sleep(1.0)
        assert pg.locator('.wk').count() == 7, 'plan persisted after reload'
        pg.click('#tabs button:nth-child(4)'); time.sleep(0.3)
        assert 'Carot' in pg.locator('#main').inner_text() or 'carot' in pg.locator('#main').inner_text().lower(), 'fridge from backup'
        # dark mode render
        pg.emulate_media(color_scheme='dark'); time.sleep(0.3)
        pg.click('#tabs button:nth-child(1)'); time.sleep(0.3)
        pg.screenshot(path=shots + '/13-dark.png')
        # folded, unfolded and landscape widths: every tab and settings page fits, and the recipe page sits beside the list when unfolded
        print('STEP sizes')
        for wd, ht in ((344, 882), (690, 829), (884, 700)):
            pg.set_viewport_size({'width': wd, 'height': ht}); time.sleep(0.2)
            for i in range(5):
                pg.locator('#tabs button').nth(i).click(); time.sleep(0.12)
                assert pg.evaluate("document.getElementById('main').scrollWidth <= document.getElementById('main').clientWidth"), 'tab %d too wide at %d' % (i, wd)
                if i == 2:
                    pg.locator('[data-rid]').first.click(); time.sleep(0.2)
                    assert (pg.locator('.page.docked').count() == 1) == (wd >= 600), 'recipe beside the list at %d' % wd
                    if wd >= 600: pg.locator('[data-rid]').nth(2).click(); time.sleep(0.2); assert pg.locator('.page').count() == 1
                    pg.locator('.page .pg-head .icon-btn').first.click(); time.sleep(0.3); assert pg.locator('.page').count() == 0
            pg.locator('#topAction button').last.click(); time.sleep(0.1)
            topics = pg.locator('[data-topic]').evaluate_all("l => l.map(e => e.getAttribute('data-topic'))")
            for tp in topics:
                if wd < 600 and pg.locator('[data-topic]').count() == 0: pg.locator('#topBack button').click(); time.sleep(0.05)
                pg.click('[data-topic=%s]' % tp); time.sleep(0.05)
                assert pg.evaluate("document.getElementById('main').scrollWidth <= document.getElementById('main').clientWidth"), '%s too wide at %d' % (tp, wd)
            assert not re.search(r'\b(undefined|NaN|null)\b', pg.locator('#main').inner_text()), 'stray value'
        b.close()
except Exception as e:
    try: pg.screenshot(path=shots + '/fail.png')
    except Exception: pass
    import traceback; print('FAILED:', str(e).splitlines()[0], traceback.extract_tb(e.__traceback__)[-1].lineno if False else [x.lineno for x in traceback.extract_tb(e.__traceback__) if x.filename.endswith('ui_test.py')]); print('\n'.join(errors)); raise SystemExit(2)
finally:
    srv.terminate()
    shutil.rmtree(os.path.join(ROOT, 'share', 'sync'), ignore_errors=True)
bad = [e for e in errors if 'favicon' not in e]
print('\n'.join(bad) if bad else 'UI smoke test: no errors')
sys.exit(1 if bad else 0)
