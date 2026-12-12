# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
import subprocess, hashlib, os, json, sys
sys.path.insert(0,'tools/ai')
import extract
idx={}
os.makedirs('ai-logs/all',exist_ok=True); os.makedirs('ai-logs/ev_all',exist_ok=True)
for u in open('ai-logs/urls.txt').read().split():
    tag=u.split('/attachments/')[1].replace('/','_')
    f='ai-logs/all/'+tag
    if not os.path.exists(f):
        subprocess.run(['curl','-sS','--max-time','120','-o',f+'.part',u])
        if not os.path.exists(f+'.part'): print('MISS',tag,flush=True); continue
        os.replace(f+'.part',f)
    try:
        sha=hashlib.sha1(open(f,'rb').read()).hexdigest()[:12]
        if sha in idx: continue
        idx[sha]=tag
        if not os.path.exists('ai-logs/ev_all/'+sha+'.json'): extract.main(f,'ai-logs/ev_all/'+sha+'.json')
    except Exception as e:
        print('ERR',tag,e,flush=True)
json.dump(idx,open('ai-logs/ev_all_index.json','w'))
print('done',len(idx),flush=True)
