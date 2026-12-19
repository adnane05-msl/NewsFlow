import os,time,json

def campaign(app,paths):
 def toggle(enabled):
  app.get('/api/admin/cache/toggle','PATCH',{'enabled':enabled})
 def purge():
  keys={'newsflow:homepage'}
  for kind,path in paths:
   if kind=='detail':keys.add('newsflow:article:slug:'+path.split('?')[0].split('/')[-1])
   if kind=='category':keys.add('newsflow:category:'+path.split('/')[-1]+':page:0:size:12')
  app.redis('UNLINK',*sorted(keys))
 count=int(os.getenv('REQUESTS','200'))
 assert count%100==0
 for vus in map(int,os.getenv('LEVELS','10,50,100').split(',')):
  assert 1<=vus<=200 and count%vus==0
  for repeat in range(1,int(os.getenv('REPEATS','1'))+1):
   for mode in 'ABC':
    toggle(mode!='A')
    if mode=='B':purge()
    if mode=='C':
     for k,path in sorted(set(map(tuple,paths))):
      if k in ['home','detail','category']:app.get(path)
    data=app.run(f'{mode}-{vus}-{repeat}',vus,count,paths)
    if data['minFreeMiB']<1400 or data['hostCpuPct']>97:
     raise RuntimeError('Resource guard')
    time.sleep(2)
