"""Rebuild the offline charts and verify all recorded HTTP points."""
from pathlib import Path
from collections import Counter
import json, gzip, csv, statistics
import os

root=Path(__file__).parent/'results'
source=os.getenv('OUTPUT','raw')
dest=root if source=='raw' else root/source
modes={'A':'Sans cache','B':'Départ froid','C':'Cache chaud'}
routes=['home','list','detail','category','search','ranking']
names=['Accueil','Liste','Détail','Rubrique','Recherche','Classement']
def read(folder):
 rows=[]
 for p in sorted(folder.glob('*.server.json')):
  key=p.name.split('.')[0]
  s=json.loads(p.read_text())
  metrics=json.loads((folder/(key+'.json')).read_text())['metrics']
  m={k:v['values'] for k,v in metrics.items()}
  counts=Counter()
  with gzip.open(folder/(key+'.ndjson.gz'),'rt') as stream:
   for line in stream:
    point=json.loads(line)
    if point['type']=='Point':counts[point['metric']]+=1
  assert counts['http_reqs']==m['http_reqs']['count']==s['expected']
  if key=='smoke':continue
  assert [counts['route_'+r] for r in routes]==[s['expected']*n//100 for n in (15,10,50,10,5,10)]
  h=m['http_req_duration']
  b=s['spring']
  row=dict(campaign=folder.name,run=key,mode=key[0],vus=s['vus'],requests=counts['http_reqs'],
    errors=m['http_req_failed']['passes'],errorPct=100*m['http_req_failed']['rate'],rps=m['http_reqs']['rate'],
    avg=h['avg'],p50=h['med'],p95=h['p(95)'],p99=h['p(99)'],hits=b['cacheHits'],misses=b['cacheMisses'],
    ratio=b['cacheHitRatio'] if b['cacheHits']+b['cacheMisses'] else None,
    reads=b['mongoQueries'],cpu=s['hostCpuPct'],ram=s['hostPeakRamPct'],free=s['minFreeMiB'])
  for k in ['avg','p50','p95','p99']:row['spring_'+k]=b[k]
  for k in routes:row[k]=m['route_'+k]['avg']
  rows.append(row)
 for r in rows:
  ref=next(a for a in rows if a['run'][1:]==r['run'][1:] and a['mode']=='A')
  for k in ['avg','p95','reads','rps']:
   r['gain_'+k]=(r[k]/ref[k]-1)*100*(1 if k=='rps' else -1)
 return sorted(rows,key=lambda r:(r['vus'],r['run'].split('-')[-1],r['mode']))

def fmt(v):
 if v is None:return '—'
 if isinstance(v,float):return f'{v:.2f}'.replace('.',',')
 return str(v)
def table(rows,cols,titles):
 result='<div class="scroll"><table><thead><tr>'+''.join('<th>'+x+'</th>' for x in titles)+'</tr></thead><tbody>'
 for r in rows:
  result+='<tr>'+''.join('<td>'+fmt(r[k])+'</td>' for k in cols.split())+'</tr>'
 return result+'</tbody></table></div>'
def chart(rows,k,title):
 peak=max(r[k] for r in rows)
 text='<article><h3>'+title+'</h3>'
 for r in rows:
  text+=f'<div class="bar"><b>{r["run"]}</b><span><i class="{r["mode"]}" style="width:{100*r[k]/peak:.2f}%"></i></span><strong>{fmt(r[k])}</strong></div>'
 return text+'</article>'

style="""
body{margin:0;background:#f1f5f9;color:#0f172a;font:15px/1.6 system-ui;font-variant-numeric:tabular-nums}main{max-width:1220px;margin:auto;padding:3vw}header{background:#0f172a;color:white;padding:28px 4vw}header b{font: bold 30px Georgia}em{color:#83b4ff}h1,h2{font-family:Georgia}h2{margin:38px 0 10px}h3{margin-top:8px}article,.scroll{background:white;border-radius:12px;padding:16px;overflow:auto;break-inside:avoid}section{display:grid;grid-template-columns:1fr 1fr;gap:18px}.bar{display:grid;grid-template-columns:70px 1fr 83px;align-items:center;font-size:13px;margin:9px 0}.bar span{background:#edf2fa;border-radius:4px}.bar i{display:block;height:12px;border-radius:4px}.A{background:#475569}.B{background:#c06009}.C{background:#2563eb}.bar strong{text-align:right}table{border-collapse:collapse;font-size:13px;width:100%}th,td{padding:8px;border-bottom:1px solid #e2e8f0;text-align:right;white-space:nowrap}th{background:#eff6ff}td:first-child{text-align:left;font-weight:bold}a{color:#1d4ed8}summary{cursor:pointer;font-weight:650;margin:20px 0}@media(max-width:760px){section{grid-template-columns:1fr}}@media print{body{font-size:11px}td,th{padding:3px;font-size:9px}.scroll{padding:0}*{print-color-adjust:exact}}
"""
html=f'<!doctype html><html lang="fr"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>NewsFlow · Performances</title><style>{style}</style><header><b>News<em>Flow</em></b><h1>Performances de lecture · Phase 10</h1>50 000 articles · 100 000 commentaires · k6 et Spring Boot</header><main>'
html+='<p><b>A</b> Sans cache · <b>B</b> Départ froid, puis remplissage · <b>C</b> Cache préchauffé. Chaque identifiant indique le mode, les utilisateurs virtuels et la répétition. Les gains sont calculés face à A au même palier. Une valeur négative indique une dégradation.</p>'
allrows=[]
for folder,title in [(source,'Campagne progressive'),('pilot','Essai initial interrompu')]:
 rows=read(root/folder)
 if not rows:continue
 allrows.extend(rows)
 html+='<h2>'+title+'</h2><p>'+('Pause de 2,5 s et montée de 12 VU/s. Le débit inclut les pauses et la montée. Les VU ne correspondent pas à autant de requêtes simultanées.' if folder==source else 'Départ simultané et pause de 150 ms. Arrêt après B à 50 VU au seuil de protection CPU. Aucun résultat extrapolé.')+'</p>'
 html+='<section>'+''.join(chart(rows,*item) for item in [('avg','Moyenne HTTP · ms'),('p95','P95 HTTP · ms'),('rps','Débit · requêtes/s'),('reads','Commandes de lecture MongoDB')])+'</section>'
 for subtitle,cols,labels in [
 ('HTTP · k6','run requests errors errorPct avg p50 p95 p99 rps','Série Requêtes Erreurs % Moy. P50 P95 P99 Req/s'),
 ('Cache et gains relatifs en %','run hits misses ratio reads gain_avg gain_p95 gain_rps gain_reads','Série Hits Misses Succès% Lectures Moyenne P95 Débit Lectures_évitées'),
 ('Spring Boot · ms et ressources de l’hôte','run spring_avg spring_p50 spring_p95 spring_p99 cpu ram free','Série Moy. P50 P95 P99 CPU_moy.% RAM_pic% Libre_min_Mio'),
 ('Moyenne HTTP par route · ms','run '+' '.join(routes),'Série '+' '.join(names))]:
  html+='<h3>'+subtitle+'</h3>'+table(rows,cols,labels.split())
html+='<p>Spring mesure le traitement interne, k6 le temps HTTP hors connexion. Les sondes administratives ajoutent une lecture de profil par relevé. CPU et mémoire mesurés sur Windows pendant les exécutions Docker, démarrage inclus.</p>'
p=root/source/'recovery.json'
if p.exists():
 d=json.loads(p.read_text())
 html+='<h2>Concurrence et panne isolée</h2>'
 def avg(k):return statistics.mean(d[k]['ms'])
 for k,title in [('concurrent','Concurrence'),('baseline','Avant panne'),('offline','Redis arrêté'),('online','Après reprise')]:
  if k in d:html+=f'<p>{title} · {len(d[k]["ms"])} requêtes · {fmt(avg(k))} ms en moyenne · {d[k]["errors"]} erreurs</p>'
 if 'final' in d:
  html+=f'<p>Vues MongoDB : {d["initial"]} → {d["stored"]} → {d["final"]}. Score horaire après concurrence : {d["ranking"]}. Relectures à jour après modification : {d["afterEdit"]["titles"].count(d["expectedTitle"])}/10.</p>'
html+='<p><a href="mesures.csv">Exporter les séries CSV</a> · <a href="raw/">Résultats bruts</a></p></main></html>'
(dest/'rapport.html').write_text(html.replace('href="raw/"','href="./"') if source!='raw' else html,encoding='utf8')
with (dest/'mesures.csv').open('w',encoding='utf-8-sig',newline='') as stream:
 writer=csv.DictWriter(stream,fieldnames=list(allrows[0]),delimiter=';')
 writer.writeheader()
 for row in allrows:writer.writerow({k:fmt(v) for k,v in row.items()})
