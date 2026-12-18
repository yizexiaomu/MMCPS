"""12 desktop clients and busy worlds, with optional independent worker JVMs."""
from fixture import *
import json
def run(seconds=3600,count=12):
 v='160.8'; jar=desktop(v);port=available_port()
 check=base/'build'/('soak-'+time.strftime('%m%d-%H%M%S'));check.mkdir()
 print(check,flush=True)
 sp.run(['javac','-encoding','UTF-8','-cp',str(jar),'-d',str(check),str(base/'tests/CheckClient.java')],check=True)
 with tempfile.TemporaryDirectory(dir=base/'build',prefix='load-',ignore_cleanup_errors=True) as tmp,(check/'session.log').open('w',encoding='utf8') as log:
  mods=Path(tmp)/'config/mods';mods.mkdir(parents=True);inject(mods,v,'Scenario')
  procs=[];clients=[]
  def start(tag,*args,profile=None):
   p=Process(tmp,log,*args,tag=tag,profile=profile);procs.append(p);return p
  def server():
   s=start('S','-XX:ActiveProcessorCount=16','-Xmx13g','-jar',stock/(v+'.jar'),'config port '+port+',config uuidChangeLimit 16,campaign');s.expect('战役就绪',60);return s
  def peer(i):
   profile=Path(tmp)/('client-'+str(i));profile.mkdir()
   tag='Pilot'+str(i)
   return start(tag,'-XX:ActiveProcessorCount=3','-Xmx1600m','-Dmindustry.data.dir='+str(profile),'-Dtest.fps=15','-Dtest.width=480','-Dtest.height=320','-cp',os.pathsep.join((str(check),str(jar))),'CheckClient',port,tag,profile=profile)
  def verify(p,loc,n=1):
   line=p.cmd('stats','CHECK STATS ')
   assert 'serpulo '+loc+' ' in line and 'players='+str(n)+' ' in line and 'alive=true' in line and 'paused=false' in line,line
  def scenario(cmd,token):
   s.send('scenario '+cmd)
   line=s.expect('SCENARIO ',90);assert 'SCENARIO '+token in line,line
   return line
  try:
   digest=hashlib.sha256(servermod.read_bytes()).hexdigest()
   print('TEST',v,digest,file=log,flush=True)
   s=server()
   process=os.environ.get('MMCPS_TEST_PROCESS')=='1'
   if process:s.cmd('campprocess mode process','独立进程')
   scenario('calm 170','calm')
   s.cmd('multi limit 12','上限已设为');s.cmd('multi on','并行模式已开启')
   ids=['170']
   for name in ['frozenForest','crateredBattleground','biomassFacility','taintedWoods','ruinousShores','windsweptIslands','stainedMountains','tarFields','coastline','facility32m','frontier'][:count-1]:
    ids.append(scenario('open '+name,'opened').split('opened ')[-1].split()[0])
   for loc in ids:scenario('load '+loc,'load '+loc)
   for src,dest in zip(ids,ids[1:]+ids[:1]):
    s.send('camproute '+dest+' '+src);s.expect('→',90)
   s.send('campsave');s.expect('Campaign saved',90)
   for i in range(0,count,3):
    batch=[peer(k) for k in range(i,min(i+3,count))];clients.extend(batch)
    for p in batch:p.expect('CHECK READY',100)
    for p in batch:s.expect('has connected.',65)
    sleep(2)
    for k,p in enumerate(batch,i):
     if k:p.send('/multi join serpulo '+ids[k]);sleep(.9)
   sleep(12)
   for p,loc in zip(clients,ids):verify(p,loc)
   dump=sp.check_output(['jcmd',str(s.p.pid),'Thread.print'],encoding='utf8',errors='replace')
   names=[l.split('"')[1] for l in dump.splitlines() if l.startswith('"campaign-')]
   assert len(names)==count-1,names
   def check_pids():
    s.cmd('campprocess status','新分区默认模式')
    pids=[int(re.search(r'PID (\d+)',s.expect('serpulo '+sector+' · local · PID'))[1]) for sector in ids[1:]]
    assert len(set(pids))==count-1 and s.p.pid not in pids
    return pids
   pids=check_pids() if process else []
   begin=time.monotonic();previous=None;records=[];saves=[]
   while True:
    line=s.cmd('scenario sample','SAMPLE ').split('SAMPLE ')[-1]
    data=[list(map(int,x.split(':'))) for x in line.split()[:-1]]
    elapsed=round(time.monotonic()-begin,3)
    if process:assert check_pids()==pids
    rec=dict(elapsed=elapsed,wall=time.strftime('%Y-%m-%d %H:%M:%S'),worlds=data,heapMiB=int(line.split('heap=')[-1]))
    with (check/'samples.jsonl').open('a',encoding='utf8') as f:print(json.dumps(rec),file=f)
    print(rec['wall'],elapsed,'s','min belts occupied',min(x[4] for x in data),'heap',rec['heapMiB'],flush=True)
    assert [str(x[0]) for x in data]==ids and all(x[2]==1 and x[3]>=1200 and x[4]>=400 and x[5]>=60 and x[6]==1 for x in data),data
    if previous: assert all(a[1]>b[1] for a,b in zip(data,previous)),(data,previous)
    previous=data;records.append(rec)
    for p,loc in zip(clients,ids):verify(p,loc)
    if elapsed>=seconds:break
    if elapsed>=(len(saves)+1)*300:
     t=time.monotonic();s.send('campsave');s.expect('Campaign saved',90);saves.append(round(time.monotonic()-t,3))
    sleep(max(.05,min(30,seconds-(time.monotonic()-begin))))
   assert all(x[7]>0 and x[8]>0 for x in data) or seconds<120,data
   (check/'duration.json').write_text(json.dumps(dict(duration=elapsed,pids=pids,sha256=digest,workers=names,saves=saves,final=data),indent=2),encoding='utf8')
   s.send('campsave');s.expect('Campaign saved',90)
   s.send('multi off home');s.expect('集合 serpulo',120);sleep(5)
   for p in clients:verify(p,'170',count)
   with cf.ThreadPoolExecutor(12) as pool:list(pool.map(lambda p:p.close(),clients))
   s.close();s=server()
   s.cmd('multi on','并行模式已开启')
   for loc in ids[1:]:
    s.send('multi open serpulo '+loc);s.expect('已开放 serpulo',90)
   if process:check_pids()
   line=s.cmd('scenario sample','SAMPLE ').split('SAMPLE ')[-1]
   restored=[list(map(int,x.split(':'))) for x in line.split()[:-1]]
   assert len(restored)==count and all(x[3]>=1200 and x[5]>=60 for x in restored),restored
   problems=[l for p in procs for l in p.lines if not (p.tag!="S" and l.startswith("[E] Failed to fetch community servers:")) and re.search(r'Exception|\[E\]|CHECK FAILED|Sector stopped:|OutOfMemoryError',l)]
   assert not problems,problems[:4]
   result=dict(sha256=digest,workers=names,duration=elapsed,ids=ids,saves=saves,samples=len(records),sent=sum(x[7] for x in data),arrivals=sum(x[8] for x in data),minOccupied=min(x[4] for r in records for x in r['worlds']),peakHeapMiB=max(r['heapMiB'] for r in records),ticksPerSecond=[round((a[1]-b[1])/elapsed,2) for a,b in zip(data,records[0]['worlds'])],restored=restored)
   (check/'pass.json').write_text(json.dumps(result,indent=2),encoding='utf8');print('PASS',result,flush=True)
  finally:
   with cf.ThreadPoolExecutor(12) as pool:list(pool.map(lambda p:p.close(),[p for p in procs if p.tag!='S']))
   for p in procs:
    if p.tag=='S':p.close()
if __name__=='__main__':run(*map(int,sys.argv[1:]))
