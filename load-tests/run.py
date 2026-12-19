"""Local Windows campaign. Run from the repository root with the project venv."""
from pathlib import Path as P
import os, subprocess as sp, ctypes, bcrypt, random, sys
from dotenv import dotenv_values
from pymongo import MongoClient
from pymongo.uri_parser import parse_uri
from urllib.parse import urlsplit
uri=dotenv_values('.env')['MONGO_URI']
if parse_uri(uri)['nodelist'] not in [[('localhost',27018)],[('127.0.0.1',27018)]]:
 raise RuntimeError('MongoDB Docker 27018 required')
db=MongoClient(uri,directConnection=True).newsflow
import xml.etree.ElementTree as ET,urllib.request as http,time,socket,json,secrets
cp=ET.parse(next(P('backend/target/surefire-reports').glob('TEST-*.xml'))).find(".//property[@name='java.class.path']").attrib['value']
cp=';'.join(x for x in cp.split(';') if 'test-classes' not in x)
def start(port,uri,**args):
 global base,token
 base='http://127.0.0.1:'+str(port)
 token=None
 with socket.socket() as sock:sock.bind(('127.0.0.1',port))
 proc=sp.Popen(['java','-Xmx640m','-cp',cp,'com.newsflow.NewsflowBackendApplication','--server.port='+str(port)],cwd='backend',env=dict(os.environ,SPRING_DATA_MONGODB_URI=uri,**args),stdin=sp.DEVNULL,stdout=sp.DEVNULL,stderr=sp.DEVNULL,creationflags=sp.CREATE_NO_WINDOW)
 print('pid',proc.pid)
 for i in range(120):
  if proc.poll()!=None:raise RuntimeError('startup failed')
  try:
   with socket.create_connection(('127.0.0.1',port),timeout=1):return proc
  except OSError:time.sleep(1)
 proc.terminate()
 raise TimeoutError()
def get(path,method='GET',body=None):
 headers={'Content-Type':'application/json'}
 if token:headers['Authorization']='Bearer '+token
 with http.urlopen(http.Request(base+path,json.dumps(body).encode() if body else None,headers,method=method),timeout=30) as r:
  data=r.read()
  return json.loads(data) if data and 'json' in r.headers.get('Content-Type','') else data

out=P('load-tests/results')/os.getenv('OUTPUT','replay')
out=out.resolve()
if out.parent != P('load-tests/results').resolve() or out.name in ('raw','pilot') or (out.exists() and any(out.iterdir())):
 raise RuntimeError('Choose a new OUTPUT subdirectory')
out.mkdir(exist_ok=True,parents=True)
name='newsflow_perf_'+secrets.token_hex(6)
tmp=db.client[name]
container=name+'_redis'
def docker(*args):
 return sp.check_output(['docker',*args],text=True).strip()

def setup():
 assert not tmp.list_collection_names()
 for col in ['articles','comments','categories','tags','authors']:
  list(db[col].aggregate([{'$out':{'db':name,'coll':col}}]))
  for label,d in db[col].index_information().items():
   if label=='_id_':continue
   keys=d['key']
   opts={k:d[k] for k in ['unique','default_language','weights'] if k in d}
   if 'weights' in opts:keys=[(k,'text') for k in opts['weights']]
   tmp[col].create_index(keys,name=label,**opts)
  print(col,tmp[col].count_documents({}),flush=True)
 assert tmp.articles.count_documents({})==50000 and tmp.comments.count_documents({})==100000
 pw=secrets.token_urlsafe(24)
 email='perf@example.org'
 tmp.admins.insert_one(dict(email=email,passwordHash=bcrypt.hashpw(pw.encode(),bcrypt.gensalt()).decode(),role='ROLE_ADMIN',name='Test'))
 docker('run','--name',container,'-d','-p','127.0.0.1:16387:6379','redis:7.4-alpine','redis-server','--save','','--appendonly','no','--maxmemory','192mb')
 return email,pw

def redis(*args):
 return docker('exec',container,'redis-cli','--raw',*args)

def routes():
 docs=list(tmp.articles.find({'status':'PUBLISHED'}).sort('publishedAt',-1).limit(24))
 cats=[c['slug'] for c in tmp.categories.find()]
 # 50 % details, 15 % home, 10 % list, 10 % category, 5 % search, 10 % ranking
 paths=[]
 for i in range(10):
  for j in range(5):
   idx=(i*4+j)%4 if j<4 else 4+i%16
   paths.append(['detail','/api/articles/'+docs[idx]['slug']+'?trackView=false'])
  paths.extend([['home','/api/homepage'],['list','/api/articles?size=12&page='+str(i%3)],
    ['category','/api/articles/category/'+cats[i%4]],['ranking','/api/trending/hourly'],
    ['search','/api/articles/search?q=cloud&size=12'] if i%2==0 else ['home','/api/homepage']])
 random.Random(42).shuffle(paths)
 return paths

def resources():
 # Windows RAM load, cumulative idle, kernel + user ticks
 mem=(ctypes.c_ulonglong*8)()
 mem[0]=64
 ctypes.windll.kernel32.GlobalMemoryStatusEx(ctypes.byref(mem))
 a,b,c=[ctypes.c_ulonglong() for _ in range(3)]
 ctypes.windll.kernel32.GetSystemTimes(ctypes.byref(a),ctypes.byref(b),ctypes.byref(c))
 return [mem[0]>>32,mem[2]//1048576,a.value,b.value+c.value]

def run(label,vus,count,paths):
 global token
 get('/api/admin/metrics/reset','POST')
 env=dict(os.environ,ROUTES=json.dumps(paths),RUN=label,VUS=str(vus),LOOPS=str(count//vus),
          BASE_URL='http://host.docker.internal:18087',RAMP=os.getenv('RAMP','12'),PAUSE=os.getenv('PAUSE','2.5'))
 cmd=['docker','run','--rm','--name',name+'_k6','--mount','type=bind,source='+str(out)+',target=/out']
 for var in ['ROUTES','RUN','BASE_URL','VUS','LOOPS','PAUSE','RAMP']:cmd+=['-e',var]
 cmd+=['-i','grafana/k6','run','--quiet','--out','json=/out/'+label+'.ndjson.gz','-']
 samples=[resources()]
 proc=sp.Popen(cmd,stdin=P('load-tests/visitors.js').open('rb'),env=env)
 while proc.poll() is None:
  time.sleep(1)
  samples.append(resources())
  if samples[-1][1]<900 or len(samples)>155:
   sp.run(['docker','stop',name+'_k6'])
   raise RuntimeError('Resource guard')
 stats=get('/api/admin/metrics')
 a,b=samples[0],samples[-1]
 cpu=100*(1-(b[2]-a[2])/max(1,b[3]-a[3]))
 data=dict(pause=env['PAUSE'],ramp=env['RAMP'],spring=stats,hostCpuPct=cpu,hostPeakRamPct=max(x[0] for x in samples),minFreeMiB=min(x[1] for x in samples),vus=vus,expected=count,exit=proc.returncode)
 (out/(label+'.server.json')).write_text(json.dumps(data,indent=2))
 metrics=json.loads((out/(label+'.json')).read_text())['metrics']
 print(label,metrics['http_reqs']['values'],metrics['http_req_duration']['values'],stats['cacheHits'],stats['cacheMisses'],stats['mongoQueries'],round(cpu,1),data['minFreeMiB'],flush=True)
 if proc.returncode or metrics['http_reqs']['values']['count']!=count:raise RuntimeError('k6 issue: '+label)
 return data

def main():
 global token
 proc=None
 try:
  email,pw=setup()
  proc=start(18087,urlsplit(uri)._replace(path='/'+name).geturl(),SERVER_ADDRESS='127.0.0.1',JWT_SECRET=secrets.token_hex(48),SPRING_DATA_REDIS_HOST='127.0.0.1',SPRING_DATA_REDIS_PORT='16387',SPRING_DATA_REDIS_PASSWORD='',APP_VIEWS_SYNC_MS='3000')
  token=get('/api/auth/login','POST',dict(email=email,password=pw))['token']
  paths=routes()
  (out/'routes.json').write_text(json.dumps(paths))
  get('/api/admin/cache/toggle','PATCH',{'enabled':False})
  smoke=list({k:[k,v] for k,v in paths}.values())
  run('smoke',1,len(smoke),smoke)
  from scenarios import campaign
  if os.getenv('RECOVERY_ONLY') != '1':
   campaign(sys.modules[__name__],paths)
  if resources()[1]>1800:
   time.sleep(12)
   get('/api/admin/cache/toggle','PATCH',{'enabled':True})
   from recovery import validate
   validate(sys.modules[__name__])
 finally:
  if proc:
   try:get('/api/admin/cache/toggle','PATCH',{'enabled':True})
   finally:proc.terminate();proc.wait()
  if container in docker('ps','-a','--format','{{.Names}}').splitlines():docker('rm','-f',container)
  db.client.drop_database(name)

if __name__=='__main__':main()
