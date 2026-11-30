"""Offline stand-in for the Quran.com public v4 API (and its audio host), used ONLY by browser tests.

The text below is test data, not shipped content: surah 1 uses the well-known Al-Fatihah wording so layout can be judged
realistically; every other surah is generated filler marked "[test]" so no test can be mistaken for real Quran text.
Audio is a short generated tone so the recitation follow-along logic (highlight, centring, advance) is exercised for real.
"""
import io, json, math, re, struct, wave

FATIHA = [
    'بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ',
    'ٱلْحَمْدُ لِلَّهِ رَبِّ ٱلْعَـٰلَمِينَ',
    'ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ',
    'مَـٰلِكِ يَوْمِ ٱلدِّينِ',
    'إِيَّاكَ نَعْبُدُ وَإِيَّاكَ نَسْتَعِينُ',
    'ٱهْدِنَا ٱلصِّرَٰطَ ٱلْمُسْتَقِيمَ',
    'صِرَٰطَ ٱلَّذِينَ أَنْعَمْتَ عَلَيْهِمْ غَيْرِ ٱلْمَغْضُوبِ عَلَيْهِمْ وَلَا ٱلضَّآلِّينَ',
]
FATIHA_EN = [
    'In the name of Allah, the Beneficent, the Merciful.',
    'Praise be to Allah, Lord of the Worlds,',
    'The Beneficent, the Merciful.',
    'Master of the Day of Judgment,',
    'Thee (alone) we worship; Thee (alone) we ask for help.',
    'Show us the straight path,',
    'The path of those whom Thou hast favoured; Not (the path) of those who earn Thine anger nor of those who go astray.',
]
BISMILLAH = FATIHA[0]
COUNTS = {1: 7, 2: 30, 3: 12, 9: 6}  # small, test-sized surahs; the list below still advertises 114 entries


def count(n):
    return COUNTS.get(n, 6)


def surah_list():
    return [{'number': n, 'name': f'سُورَةُ {n}', 'englishName': 'Al-Fatihah' if n == 1 else f'Test Surah {n}',
             'englishNameTranslation': 'The Opener' if n == 1 else f'Meaning {n}', 'numberOfAyahs': count(n),
             'revelationType': 'Meccan'} for n in range(1, 115)]


def surah_editions(n):
    meta = surah_list()[n - 1]
    ar, en = [], []
    for a in range(1, count(n) + 1):
        if n == 1:
            ta, te = FATIHA[a - 1], FATIHA_EN[a - 1]
        else:
            ta = FATIHA[(a - 1) % 7 + 0] if a > 1 else ('' if n == 9 else BISMILLAH + ' ') + 'الٓمٓ'
            te = f'[test] english meaning {n}:{a}'
        ar.append({'number': a, 'text': ta, 'numberInSurah': a, 'juz': 1, 'page': 1})
        en.append({'number': a, 'text': te, 'numberInSurah': a})
    base = {k: meta[k] for k in ('number', 'name', 'englishName', 'englishNameTranslation', 'revelationType')}
    base['numberOfAyahs'] = meta['numberOfAyahs']
    return [dict(base, edition={'identifier': 'quran-uthmani'}, ayahs=ar), dict(base, edition={'identifier': 'en.pickthall'}, ayahs=en)]


def tone_wav(seconds=1.2, freq=440):
    rate = 8000
    buf = io.BytesIO()
    with wave.open(buf, 'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(rate)
        w.writeframes(b''.join(struct.pack('<h', int(3000 * math.sin(2 * math.pi * freq * i / rate))) for i in range(int(rate * seconds))))
    return buf.getvalue()


RECITERS = [(7, 'Mishari Rashid al-`Afasy', None), (2, 'AbdulBaset AbdulSamad', 'Murattal'), (3, 'Abdur-Rahman as-Sudais', None),
            (5, 'Hani ar-Rifai', None), (6, 'Mahmoud Khalil Al-Husary', None)]
TRANSLATIONS = [(22, 'Marmaduke Pickthall', 'Pickthall', 'english'), (20, 'Saheeh International', 'Saheeh', 'english'),
                (54, 'Maulana Muhammad Junagarhi', 'Junagarhi', 'urdu')]
TAFSIRS = [(169, 'Tafsir Ibn Kathir (Abridged)', 'Ibn Kathir', 'english'), (160, 'Tafsir Ibn Kathir', 'Ibn Kathir', 'urdu')]


def chapters():
    return [{'id': r['number'], 'name_arabic': f'سُورَة {r["number"]}' if r['number'] != 1 else 'الفاتحة', 'name_simple': r['englishName'],
             'translated_name': {'name': r['englishNameTranslation']}, 'verses_count': r['numberOfAyahs'], 'revelation_place': 'makkah'}
            for r in surah_list()]


def verse_rows(n, ids, tajweed):
    rows = []
    for a in range(1, count(n) + 1):
        if n == 1:
            ta, te = FATIHA[a - 1], FATIHA_EN[a - 1]
        else:
            ta = FATIHA[(a - 1) % 7] if a > 1 else 'الٓمٓ'
            te = f'[test] english meaning {n}:{a}'
        v = {'id': (n - 1) * 10 + a, 'verse_number': a, 'verse_key': f'{n}:{a}', 'juz_number': 1, 'page_number': 1, 'rub_el_hizb_number': 1,
             'text_uthmani': ta, 'text_indopak': ta}
        if tajweed:
            v['text_uthmani_tajweed'] = 'ALIF <tajweed class=ghunnah>NUN</tajweed> <tajweed class="madda_normal">MAD</tajweed><span class=end>' + str(a) + '</span><script>window.__xss=1</script>'
        if ids:
            v['translations'] = [{'resource_id': int(i), 'resource_name': dict((t[0], t[1]) for t in TRANSLATIONS).get(int(i), 'R' + i),
                                  'text': ((f'اردو ترجمہ {n}:{a}' if int(i) == 54 else (te if int(i) == 22 else f'English {n}:{a}')) + '<sup foot_note=1>1</sup>')} for i in ids]
        rows.append(v)
    return rows


def timings(n, rid):
    ayahs = surah_editions(n)[0]['ayahs']
    out = []
    for a in ayahs:
        parts = a['text'].split()
        if n not in (1, 9) and a['numberInSurah'] == 1 and len(parts) > 4:
            parts = parts[4:]
        start = (a['numberInSurah'] - 1) * 1000
        step = max(1, 1000 // max(1, len(parts)))
        out.append({'verse_key': f'{n}:{a["numberInSurah"]}', 'timestamp_from': start, 'timestamp_to': start + 1000,
                    'segments': [[i + 1, start + i * step, start + (i + 1) * step] for i, _ in enumerate(parts)]})
    return out


def qcf_page(p):
    """A printed-page payload built from the real glyphs of that page's QCF V1 font (layout stand-in, not real verses)."""
    import os
    g = json.load(open(os.path.join(os.path.dirname(__file__), 'qcf_fixture_glyphs.json')))
    glyphs = g.get(str(p)) or g['5']
    lines = 8 if p <= 2 else 15; verses = []; i = 0; cur = None; idx = 0
    base = 3 * (p - 5) if p >= 5 else 0
    total = sum(5 + (ln % 3) for ln in range(1, lines + 1)); per = max(2, total // 3)
    vnum = base
    for ln in range(1, lines + 1):
        for k in range(5 + (ln % 3)):
            if cur is None:
                vnum += 1; cur = {'id': vnum, 'verse_number': vnum, 'verse_key': f'3:{vnum}', 'juz_number': 3, 'page_number': p, 'words': []}; verses.append(cur); pos = 0; cnt = 0
            pos += 1; cnt += 1; n = 1 + (i % 3); txt = ''.join(glyphs[(i + j) % len(glyphs)] for j in range(n)); i += n; idx += 1
            last = (cnt == per and len(verses) < 3) or (idx == total)
            cur['words'].append({'position': pos, 'page_number': p, 'v1_page': p, 'line_number': ln, 'code_v1': txt, 'text_indopak': ('' if last else 'علم' * n), 'char_type_name': 'end' if last else 'word', 'verse_key': cur['verse_key']})
            if last: cur = None
    return {'verses': verses, 'pagination': {'total_pages': 1}}

def install(page, seconds=1.2):
    """Route every Quran.com v4 request (and the mock audio host) on this page to the offline fixtures."""
    from urllib.parse import unquote, urlparse, parse_qs
    def quran_com(route):
        u = route.request.url
        pr = urlparse(u); path = unquote(pr.path).replace('/api/v4', ''); q = {k: v[0] for k, v in parse_qs(pr.query).items()}
        def ok(o): route.fulfill(status=200, content_type='application/json', headers={'Access-Control-Allow-Origin': '*'}, body=json.dumps(o))
        if path == '/chapters': return ok({'chapters': chapters()})
        if path == '/resources/translations': return ok({'translations': [{'id': i, 'name': nm, 'author_name': au, 'language_name': lg} for i, nm, au, lg in TRANSLATIONS]})
        if path == '/resources/tafsirs': return ok({'tafsirs': [{'id': i, 'name': nm, 'author_name': au, 'language_name': lg} for i, nm, au, lg in TAFSIRS]})
        if path == '/resources/chapter_reciters':
            return ok({'reciters': [{'id': i, 'name': nm, 'style': ({'name': st} if st else None)} for i, nm, st in RECITERS]})
        m = re.match(r'^/chapter_recitations/(\d+)/(\d+)$', path)
        if m:
            rid, n = int(m.group(1)), int(m.group(2))
            return ok({'audio_file': {'id': 1, 'chapter_id': n, 'audio_url': f'https://verses.quran.com/mock/{rid}/{n}/full.wav', 'timestamps': timings(n, rid)}})
        m = re.match(r'^/verses/by_chapter/(\d+)$', path)
        if m:
            n = int(m.group(1)); ids = [x for x in q.get('translations', '').split(',') if x]
            rows = verse_rows(n, ids, 'text_uthmani_tajweed' in q.get('fields', ''))
            per, pg_no = int(q.get('per_page', 10)), int(q.get('page', 1)); total = max(1, -(-len(rows) // per))
            return ok({'verses': rows[(pg_no - 1) * per: pg_no * per], 'pagination': {'per_page': per, 'current_page': pg_no, 'total_pages': total, 'total_records': len(rows)}})
        m = re.match(r'^/tafsirs/(\d+)/by_ayah/(\d+:\d+)$', path)
        if m: return ok({'tafsir': {'resource_id': int(m.group(1)), 'resource_name': 'Mock tafsir', 'text': '<p>[test] tafsir of ' + m.group(2) + '</p>'}})
        m = re.match(r'^/verses/by_key/(\d+:\d+)$', path)
        if m:
            sk, ak = [int(x) for x in m.group(1).split(':')]
            return ok({'verse': {'verse_key': m.group(1), 'page_number': 5 + (ak - 1) // 3 if sk == 3 else 5}})
        m = re.match(r'^/verses/by_juz/(\d+)$', path)
        if m: return ok({'verses': [{'id': 1, 'verse_number': 3, 'verse_key': '2:3', 'juz_number': int(m.group(1)), 'page_number': 2, 'text_uthmani': '[test] juz'}], 'pagination': {'total_pages': 1}})
        if path == '/pages/lookup':
            return ok({'lookup_range': {'from': q.get('from'), 'to': q.get('to')}, 'pages': {'6': {'first_verse_key': q.get('from'), 'last_verse_key': q.get('to')}}, 'total_page': 1})
        m = re.match(r'^/verses/by_page/(\d+)$', path)
        if m and q.get('mushaf') == '2':
            return ok(qcf_page(int(m.group(1))))
        if m:
            tr = q.get('translations')
            v = {'id': 12, 'verse_number': 2, 'verse_key': '3:2', 'juz_number': 1, 'page_number': int(m.group(1)), 'text_uthmani': '[test] Madani page Arabic'}
            v['words'] = [{'position': i + 1, 'page_number': int(m.group(1)), 'line_number': 1 + i // 3, 'text_indopak_nastaleeq': f'w{i}', 'text_indopak': f'w{i}', 'char_type_name': 'word', 'verse_key': '3:2'} for i in range(9)]
            if tr: v['translations'] = [{'resource_id': int(tr.split(',')[0]), 'resource_name': 'Pickthall', 'text': '[test] Madani page meaning'}]
            return ok({'verses': [v], 'pagination': {'total_pages': 1}})
        route.fallback()
    page.route('https://api.quran.com/api/v4/**', quran_com)
    def audio(route):
        body = tone_wav(40.0)
        requested = route.request.headers.get('range', '')
        headers = {'Access-Control-Allow-Origin': '*', 'Accept-Ranges': 'bytes'}
        if requested:
            match = re.match(r'bytes=(\d+)-(\d*)', requested)
            if match:
                start = int(match.group(1)); end = min(len(body) - 1, int(match.group(2)) if match.group(2) else len(body) - 1)
                if start <= end:
                    headers['Content-Range'] = f'bytes {start}-{end}/{len(body)}'
                    headers['Content-Length'] = str(end - start + 1)
                    return route.fulfill(status=206, content_type='audio/wav', headers=headers, body=body[start:end + 1])
        headers['Content-Length'] = str(len(body))
        route.fulfill(status=200, content_type='audio/wav', headers=headers, body=body)
    page.route('https://verses.quran.com/mock/**', audio)
