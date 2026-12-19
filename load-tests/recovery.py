from concurrent.futures import ThreadPoolExecutor
import time,statistics,json
from bson import ObjectId

def validate(app):
 get=app.get
 a=get('/api/articles?size=1')['content'][0]
 id=a['id']
 path='/api/articles/'+a['slug']
 read=path+'?trackView=false'
 doc=get(read)
 initial=doc['viewCount']
 def stored():return app.tmp.articles.find_one({'_id':ObjectId(id)})['viewCount']
 def wait(total):
  for _ in range(25):
   if stored()==total:break
   time.sleep(1)
  return stored()
 def batch(n,track):
  def visit(i):
   start=time.perf_counter()
   try:
    data=get(path if track else read)
    return [1000*(time.perf_counter()-start),data['viewCount'],data['title']]
   except Exception:return [1000*(time.perf_counter()-start),None,None]
  with ThreadPoolExecutor(10) as pool:rows=list(pool.map(visit,range(n)))
  return dict(ms=[round(v[0],2) for v in rows],errors=sum(v[1] is None for v in rows),totals=[v[1] for v in rows],titles=[v[2] for v in rows])
 results={'initial':initial}
 def save():
  (app.out/'recovery.json').write_text(json.dumps(results,indent=2))
 results['concurrent']=batch(40,True)
 results['ranking']=next((x['hourlyViews'] for x in get('/api/trending/hourly')['items'] if x['article']['id']==id),0)
 results['stored']=wait(initial+40)
 time.sleep(3.5)
 results['replay']=stored()
 save()
 data={k:doc.get(k) for k in ['title','slug','summary','content','coverImage','status','featured','breaking']}
 data.update(authorId=doc['author']['id'],categoryId=doc['category']['id'],tagIds=[t['id'] for t in doc['tags']])
 data['title']='Validation locale : '+data['title'][:190]
 with ThreadPoolExecutor(2) as pool:
  pending=pool.submit(batch,60,False)
  time.sleep(.05)
  get('/api/admin/articles/'+id,'PUT',data)
  results['overlap']=not pending.done()
  results['duringEdit']=pending.result()
 results['afterEdit']=batch(10,False)
 results['expectedTitle']=data['title']
 save()
 results['baseline']=batch(10,False)
 app.docker('stop','-t','3',app.container)
 try:
  results['offline']=batch(10,True)
  results['down']=get('/api/admin/metrics')['redisStatus']
 finally:app.docker('start',app.container)
 for _ in range(30):
  if get('/api/admin/metrics')['redisStatus']=='UP':break
  time.sleep(1)
 results['online']=batch(10,True)
 results['final']=wait(initial+50)
 results['up']=get('/api/admin/metrics')['redisStatus']
 save()
 print('concurrency/recovery',initial,results['stored'],results['ranking'],results['final'])
