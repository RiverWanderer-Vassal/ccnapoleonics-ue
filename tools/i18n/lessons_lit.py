import sys,re,json,os
sys.path.insert(0,'tools/i18n'); import lessons as L
def norm(s): return re.sub(r"<[^>]+>|\u2026|\.\.\.|[:：]\s*$|\(.*?\)|（.*?）|\{.*?\}","",s).strip().lower()
en=json.load(open('tools/i18n/en.json'))
tot=0
for lang in L.LANGS:
    xx=json.load(open(f'tools/i18n/{lang}.json')); bad=[]
    for lid in L.lesson_ids():
        tr=L.read_tr(L.tr_path(lid,lang)); cur=None; steps=[]
        for raw in open(f'{L.LDIR}/{lid}.txt').read().splitlines():
            s=raw.strip()
            if s in('step:','try:'): cur={'keys':[],'text':[]}; steps.append(cur); continue
            if cur is None: continue
            m=re.match(r'(point|wait):\s*(.*)',s)
            if m: cur['keys']+=re.findall(r'key:([\w.]+)',m.group(2))
            m=L.READ.match(raw)
            if m and m.group(1) in('say','todo','done','hint'): cur['text'].append(m.group(2))
        for st in steps:
            entxt=' '.join(st['text']); trtxt=' '.join(tr.get(L.key(t),t) for t in st['text'])
            for k in dict.fromkeys(st['keys']):
                if k not in xx or k not in en: continue
                e=norm(en[k]); x=norm(xx[k])
                if not x or e.lower() not in norm(entxt).lower() and e.split()[0].lower() not in entxt.lower(): continue  # English doesn't name it either
                if x.lower() not in norm(trtxt).lower() and x.lower() not in trtxt.lower():
                    bad.append(f"{lid} {k}: '{xx[k]}'")
    tot+=len(bad); print(lang,len(bad)); [print('   ',b) for b in bad[:40]]
print('total',tot)
