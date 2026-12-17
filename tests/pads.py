"""Exercise native advanced launch/landing pads. No manufactured rate or landing RPC."""
from fixture import *
import json
def run(v='160.8'):
 jar=desktop(v);port=available_port();folder=base/'build'/('pads-'+v);folder.mkdir(exist_ok=True)
 sp.run(['javac','-encoding','UTF-8','-cp',str(jar),'-d',str(folder),str(base/'tests/CheckClient.java')],check=True)
 with tempfile.TemporaryDirectory(dir=base/'build',prefix='pads-',ignore_cleanup_errors=True) as tmp,(folder/'session.log').open('w',encoding='utf8') as log:
  mods=Path(tmp)/'config/mods';mods.mkdir(parents=True);inject(mods,v,'Scenario')
  procs=[];checks=[];begin=time.monotonic()
  def ok(name):
   checks.append(name);print('OK',name,flush=True);print('OK',name,file=log,flush=True)
  def start(tag,*args,profile=None):
   p=Process(tmp,log,*args,tag=tag,profile=profile);procs.append(p);return p
  def server():
   s=start('S','-XX:ActiveProcessorCount=6','-Xmx3g','-jar',stock/(v+'.jar'),'config port '+port+',campaign')
   s.expect('战役就绪',40);return s
  def peer(tag):
   profile=Path(tmp)/tag;md=profile/'mods';md.mkdir(parents=True,exist_ok=True)
   shutil.copy2(base/'build'/artifact(v),md)
   return start(tag,'-Xmx1200m','-Duser.language=zh','-Duser.country=CN','-Dmindustry.data.dir='+str(profile),'-Dtest.fps=30','-Dtest.width=1060','-Dtest.height=680','-cp',os.pathsep.join((str(folder),str(jar))),'CheckClient',port,tag,profile=profile)
  def connect(*names):
   clients=[peer(n) for n in names]
   for p in clients:p.expect('CHECK READY',75)
   for p in clients:s.expect('has connected.',45)
   sleep(2)
   return clients
  def move(p,loc):
   p.send('/multi join serpulo '+str(loc));s.expect('Sector transfer '+p.tag);sleep(1.5)
   assert 'serpulo '+str(loc)+' ' in p.cmd('stats','CHECK STATS ')
  def cmd(op):
   s.send('scenario '+op)
   line=s.expect('SCENARIO ',50)
   assert 'SCENARIO '+('opened' if op.startswith('open ') else op.split()[0])+' ' in line,line
   return line
  def data(loc,op='peek',args=''):
   line=cmd(op+' '+str(loc)+' '+str(args))
   d=dict(kv.split('=',1) for kv in line.split() if '=' in kv)
   for k,val in list(d.items()):
    if k in ['p0','p1']:
     a=val.split(',');d[k]=[int(a[0]),int(a[1]),int(a[2]),a[3],float(a[4]),float(a[5]),a[6],int(a[7])]
    elif k not in ['legacy']:d[k]=float(val)
   return d
  def until(loc,pred,timeout=18):
   end=time.monotonic()+timeout
   while time.monotonic()<end:
    d=data(loc)
    if pred(d):return d
    sleep(.18)
   raise AssertionError((loc,d))
  def photo(p,name):
   p.cmd('shot '+name,'CHECK SCREEN');shutil.copy2(Path(tmp)/(name+'.png'),folder)
  def close(clients):
   with cf.ThreadPoolExecutor(3) as pool:list(pool.map(lambda p:p.close(),clients))
  try:
   digest=hashlib.sha256(servermod.read_bytes()).hexdigest()
   print('TEST',v,digest,hashlib.sha256((base/'build'/artifact(v)).read_bytes()).hexdigest(),file=log)
   s=server();cmd('calm groundZero');s.cmd('multi on','并行模式已开启')
   ids=[int(cmd('stat groundZero').split('stat ')[1].split()[0])]+[int(cmd('open '+n).split('opened ')[-1].split()[0]) for n in ('frozenForest','biomassFacility' if v=='147' else 'crateredBattleground')]
   h,b,c=ids
   for loc in ids:
    d=data(loc,'factory','4 '+('0' if loc==c else '2'));assert d['legacy']=='false'
   for src,dest in zip(ids,ids[1:]+[h]):s.cmd('camproute '+str(dest)+' '+str(src),'→')
   players=connect('North','East','West');a,m,z=players
   move(m,b);move(z,c)
   s.cmd('admin add North','Changed admin status')
   cash={loc:data(loc)['core'] for loc in ids}
   s.cmd('speed 8','全服速度 8')
   for loc in ids:
    d=until(loc,lambda d:d['sent']>=400 and d['in']>0,24)
    assert d['out']>0 and d['power']>0,d
   ok('three real four-pad factories, all three routing directions')
   for loc in (h,b):
    d=until(loc,lambda d:d['timer']>=1.1)
    assert all(d[k][0]==0 and d[k][3]=='-' for k in ['p0','p1']),d
   for loc in ids:assert data(loc)['core']==cash[loc]
   s.cmd('camproute status','在途物资 0')
   ok('no water / no pad: no delivery, no core credit, no direct ledger')
   for loc in [h,b]:
    d=data(loc,'water',1499);sleep(.4)
    assert data(loc)['p0'][3]=='-'
    data(loc,'water',3000)
    d=until(loc,lambda d:d['p0'][0]==100)
    assert d['p0'][1]==1500 and d['p0'][2]==11 and d['p1'][2]==10 and d['p1'][0]==0,d
    d=until(loc,lambda d:d['p1'][0]==100)
    assert d['p1'][1]==1500 and d['p0'][0]==100 and d['core']==cash[loc],d
    d=until(loc,lambda d:d['timer']>=1.1)
    assert d['p0'][1]==d['p1'][1]==1500 and d['p0'][5]==0,d
   ok('water threshold, exact 100/1500 batches, priority swap, cooldown, occupied slots')
   s.cmd('speed 1','全服速度 1×')
   for p in [a,m]:
    p.cmd('openpad','CHECK OPENPAD');sleep(1.55)
    line=p.cmd('padui','CHECK PADUI')
    assert '来源 1' in line and '每分钟' in line and ('button=enabled' if p==a else 'button=none') in line,line
    photo(p,'pad-'+p.tag)
   ok('live native picker, player read-only and admin controls')
   m.send('/camproute gather copper');sleep(.7)
   assert data(h)['dest']==b and data(c)['dest']==h
   a.send('redirect');sleep(.65);assert '确认改线' in a.cmd('menu','CHECK MENU')
   a.send('button 确认改线');sleep(1.1)
   assert data(b)['dest']==h and data(c)['dest']==h
   d=until(h,lambda d:abs(d['in']-data(b)['out']-data(c)['out'])<.03)
   assert data(c)['in']==0
   ok('permission gate, redirect confirmation, two sources combined, old target stopped')
   a.send('close');sleep(.5)
   s.cmd('camproute off '+str(b),'停运');s.cmd('camproute off '+str(c),'停运')
   until(h,lambda d:d['in']==0 and d['timer']==0)
   s.cmd('camproute gather copper','改线基地 2')
   d=until(h,lambda d:d['in']>0)
   assert data(h,'turn')['in']>0 and data(b,'turn')['in']>0
   ok('stop resets timer, console gather and vanilla turn refresh')
   data(h,'drain');until(h,lambda d:d['p0'][0]<100)
   ok('physical conveyor output')
   data(b,'water',2000);data(b,'empty')
   until(b,lambda d:d['p0'][3]!='-' or d['p1'][3]!='-',30)
   s.cmd('speed pause','已暂停');sleep(.4)
   d=data(b);key=next(k for k in ['p0','p1'] if d[k][3]=='copper')
   data(b,'change','lead');saved=data(b)[key]
   assert 0<saved[4]<1 and 0<saved[7]<1500 and saved[6]=='lead',saved
   s.cmd('campsave','Campaign saved');close(players);s.close()
   s=server();s.cmd('multi on','并行模式已开启');s.cmd('multi open serpulo '+str(b),'已开放 serpulo')
   d=data(b);restored=d[key]
   assert restored==saved,(saved,restored)
   data(h,'supply');data(b,'supply')
   a,m=connect('North','East');move(m,b)
   d=until(b,lambda d:d[key][0]==100)
   assert d[key][1]==500 and d[key][6]=='lead' and d['core']==cash[b],d
   ok('in-flight save, process restart, exact progress and water, configuration change retained original cargo')
   d=data(h);old=data(b)['out']
   assert d['in']>old+.01,(d,old)
   ok('offline source + live source after restart')
   s.cmd('multi off home','集合 serpulo');sleep(2)
   assert data(h)['in']>0
   ok('merge restored vanilla single-sector import calculation')
   errors=[l for p in procs for l in p.lines if ('[E]' in l or 'Exception' in l or 'CHECK FAILED' in l) and 'Failed to fetch community servers' not in l]
   assert not errors,errors[:4]
   result=dict(version=v,sha256=digest,checks=checks,elapsed=round(time.monotonic()-begin,1))
   (folder/'pass.json').write_text(json.dumps(result,indent=2),encoding='utf8')
   print('PASS',v,flush=True)
  finally:
   close([p for p in procs if p.tag!='S'])
   for p in procs:
    if p.tag=='S':p.close()
if __name__=='__main__':run(*sys.argv[1:])
