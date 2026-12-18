from play import *
def run(v,mode='split'):
 jar=desktop(v);clientmod=base/'build'/artifact(v)
 check=base/'build'/(mode+'-'+v);check.mkdir(exist_ok=True)
 sp.run(['javac','-J-Duser.language=en','-encoding','UTF-8','-cp',str(jar),'-d',str(check),str(base/'tests/CheckClient.java')],check=True)
 port=available_port()
 with tempfile.TemporaryDirectory(dir=base/'build',prefix='check-',ignore_cleanup_errors=True) as tmp,(check/'session.log').open('w',encoding='utf8') as log:
  print('TEST',v,mode,hashlib.sha256(servermod.read_bytes()).hexdigest(),hashlib.sha256(clientmod.read_bytes()).hexdigest(),file=log)
  mods=Path(tmp)/'config/mods';mods.mkdir(parents=True);shutil.copy2(servermod,mods)
  external=os.environ.get('COOP_TEST_CONTENT') if mode=='modded' else None
  if external:shutil.copy2(external,mods)
  if mode in ('async','modded'):
   from fixture import inject
   inject(mods,v)
  procs=[]
  def start(tag,*args,profile=None):
   p=Process(tmp,log,*args,tag=tag,profile=profile);procs.append(p);return p
  def peer(tag,touch=False,mod=True):
   profile=Path(tmp)/('client-'+tag);md=profile/'mods';md.mkdir(parents=True)
   if mod:shutil.copy2(clientmod,md)
   if external:
    shutil.copy2(external,md)
    for archive in os.environ.get('COOP_TEST_CLIENT_MODS','').split(os.pathsep):
     if archive:shutil.copy2(archive,md)
   return start(tag,'-Xmx1600m','-Duser.language=zh','-Duser.country=CN','-Dmindustry.data.dir='+str(profile),'-Dtest.touch='+str(touch).lower(),'-Dtest.width='+('730' if touch else '1280'),'-Dtest.height='+('490' if touch else '800'),'-cp',os.pathsep.join((str(check),str(jar))),'CheckClient',port,tag,profile=profile)
  def stats(p,*expect):
   line=p.cmd('stats','CHECK STATS ')
   for it in expect:assert it in line,(p.tag,it,line)
   return line
  def photo(p,n):
   p.cmd('shot '+n,'CHECK SCREEN '+n);shutil.copy2(Path(tmp)/(n+'.png'),check)
  def action(p,t,delay=.75):
   p.send(t);sleep(delay)
  def server():
   s=start('S','-Xmx2200m','-jar',stock/(v+'.jar'),'config port '+port+',campaign');s.expect('战役就绪',35);return s
  try:
   s=server()
   if os.environ.get('MMCPS_TEST_PROCESS')=='1':s.cmd('campprocess mode process','独立进程')
   a=peer('Summer');b=peer('Winter',mode=='touch',mode!='bare')
   for p in [a,b]:p.expect('CHECK READY',65)
   for i in range(2):s.expect('has connected.',30)
   sleep(2)
   for p in [a,b]:stats(p,'serpulo','players=2')
   if mode=='touch':
    action(b,'launcher');stats(b,'menu=coop-controls');photo(b,'controls')
    action(b,'act coop-map');stats(b,'menu=coop-atlas');photo(b,'globe')
    action(b,'act atlas-list');photo(b,'sectors')
    action(b,'act atlas-planet-erekir');action(b,'act atlas-info');photo(b,'detail')
    action(b,'act atlas-back');action(b,'launcher');action(b,'act coop-tech')
    assert 'tree=true' in b.cmd('status','CHECK STATUS ')
    action(b,'pan conveyor');action(b,'click conveyor');assert '确认投入' in b.cmd('menu','CHECK MENU ')
    photo(b,'research');action(b,'close',.3);action(b,'close',.5)
   action(b,'/multi on');s.cmd('multi list','并行区块已关闭')
   s.cmd('admin add Summer','Changed admin status');sleep(.7)
   stats(a,'admin=true')
   if mode=='async':
    s.cmd("js Vars.state.getPlanet().campaignRules.legacyLaunchPads=true","true")
    s.cmd("js Vars.state.getPlanet().saveRules()","undefined")
   action(a,'/multi on',1)
   s.cmd('multi list','并行区块 1/')
   action(b,'/multi open erekir');s.cmd('multi list','并行区块 1/')
   s.cmd('multi open erekir','已开放 erekir')
   s.cmd('multi off','请指定集合区块')
   if mode=='modded':
    s.cmd('campsave','Campaign saved')
    action(b,'/multi join erekir',3)
    stats(b,'erekir 10','players=1','alive=true')
    action(b,'N',1.5);assert 'closed' not in b.cmd('atlas','CHECK ATLAS')
    action(b,'close');s.cmd('fixture fault erekir 10','INJECTED')
    s.expect('Sector recovered erekir 10',45);sleep(2)
    for p in [a,b]:stats(p,'serpulo 170','players=2','alive=true')
    action(b,'/multi join erekir',3);stats(b,'erekir 10','alive=true')
    s.cmd('multi off home','集合 serpulo');sleep(2)
    for p in [a,b]:stats(p,'serpulo 170','players=2','alive=true')
    print('PASS modded clients and evacuation',v,flush=True);return
   if mode in ('triple','async'):
    s.cmd('multi open serpulo frozenForest','请先在科技树解锁')
    s.cmd('js Vars.state.rules.defaultTeam.items().set(Items.copper,3500)','undefined')
    s.cmd('js Vars.state.rules.defaultTeam.items().set(Items.lead,1500)','undefined')
    for n in ['conveyor','junction','router']:s.cmd('research '+n,'已解锁')
    s.cmd('js Call.sectorCapture()','undefined');sleep(.6)
    s.cmd('multi open serpulo frozenForest','已开放 serpulo')
    c=peer('Autumn');c.expect('CHECK READY',65);s.expect('has connected.',30);sleep(2)
    action(b,'/multi join erekir',2.5)
    c.send('/multi join serpulo frozenForest');s.expect('Sector transfer Autumn -> serpulo 64');sleep(2.5)
    for p,loc in [(a,'serpulo 170'),(b,'erekir 10'),(c,'serpulo 64')]:
     stats(p,loc,'players=1','alive=true');photo(p,p.tag)
    def triple():
     s.cmd('multi list','并行区块 3/');return [int(s.expect(loc).split('tick ')[1].split()[0]) for loc in ['主区 serpulo','erekir 10 ·','serpulo 64 ·']]
    def threads():
     dump=sp.check_output(['jcmd',str(s.p.pid),'Thread.print'],encoding='utf8',errors='replace')
     names=[l.split('"')[1] for l in dump.splitlines() if l.startswith('"campaign-')]
     print('WORKERS',names,file=log,flush=True);return set(names)
    assert threads()=={'campaign-serpulo 64','campaign-erekir 10'}
    now=triple();sleep(1.5);after=triple()
    assert all(j>i+45 for i,j in zip(now,after)),(now,after)
    if mode=='async':
     if os.environ.get('MMCPS_TEST_PROCESS')=='1':
      s.cmd('campprocess status','新分区默认模式')
      assert 'PID' in s.expect('erekir 10 · local');assert 'PID' in s.expect('serpulo 64 · local')
      action(b,'/multi join serpulo 64',2.4)
      stats(b,'serpulo 64','players=2','alive=true');stats(c,'players=2')
      action(b,'/multi join erekir 10',2.4)
      stats(b,'erekir 10','players=1','alive=true');stats(c,'players=1')
     s.cmd("fixture delay 64","FIXTURE delay")
     before=triple();sleep(1.05);end=triple()
     assert end[0]>before[0]+32 and end[1]>before[1]+32 and end[2]==before[2],(before,end)
     print("DELAY",before,end,file=log,flush=True)
     sleep(1.8)
     assert triple()[2]>end[2]+12
     s.cmd("camproute 64 170","→")
     s.cmd("camproute 170 64","→")
     def copper(loc):return int(s.cmd("fixture stock "+loc,"STOCK ").split("STOCK ")[-1])
     for src,dest,n in [("170","64",123),("64","170",51)]:
      bal=copper(dest)
      s.cmd("fixture launch "+src+" "+str(n),"FIXTURE launch");sleep(1.4)
      assert copper(dest)==bal+n,(dest,bal,copper(dest))
     s.cmd("fixture launch 170 10000","FIXTURE launch");sleep(1.1)
     s.cmd("camproute status","在途物资 1")
     pending=s.expect("170 → 64")
     s.cmd("campsave","Campaign saved");s.cmd("camproute status","在途物资 1")
     assert pending==s.expect("170 → 64")
     for p in [a,b,c]:p.close()
     s.close();s=server();s.cmd("camproute status","在途物资 1")
     assert pending==s.expect("170 → 64")
     print("PASS async + freight",v,flush=True);return
    action(c,'/research mechanical-drill');s.expect('Research Autumn | mechanical-drill',6)
    action(a,'/multi join erekir',2.5)
    stats(b,'players=2');stats(a,'players=2')
    now=triple();sleep(1.3);after=triple()
    assert now[0]==after[0] and after[1]>now[1] and after[2]>now[2],(now,after)
    action(a,'/speed pause');t=triple();sleep(.95);assert triple()==t
    action(a,'/speed resume');action(b,'leave',1.8);stats(a,'players=1')
    action(b,'close',.45);b.send('join');s.expect('has connected.',25);sleep(2.5)
    stats(b,'serpulo 170','players=1')
    action(a,'/multi off serpulo frozenForest',4)
    for p in [a,b,c]:stats(p,'serpulo 64','players=3','active=0')
    assert not threads()
    for p in [a,b,c]:p.close()
    s.cmd('multi on','已开启');s.cmd('multi open erekir','已开放 erekir')
    s.cmd('campsave','Campaign saved');s.close();s=server()
    s.cmd('campstatus','冰冻森林');s.cmd('multi list','并行区块已关闭')
    s.cmd('multi on','已开启');s.cmd('multi open erekir','已开放 erekir')
    s.cmd('multi off erekir','集合 erekir')
    print('PASS',mode,v,file=log,flush=True);print('PASS',mode,v,flush=True);return
   if mode=='touch':
    action(b,'launcher');action(b,'act coop-multi');photo(b,'join');action(b,'button 前往',2.7)
   elif mode=='split':
    action(b,'N');action(b,'act atlas-planet-erekir')
    assert 'review=true' in b.cmd('atlas','CHECK ATLAS ')
    action(b,'act atlas-review')
    assert '仅自己前往' in b.cmd('menu','CHECK MENU ')
    action(b,'button 仅自己前往',2.8)
   else:action(b,'/multi join erekir',2.8)
   s.send('multi list');sleep(.45)
   stats(a,'serpulo','players=1')
   stats(b,'erekir 10','players=1')
   photo(a,'main');photo(b,'away')
   def ticks():
    s.send('multi list')
    main=s.expect('主区 serpulo')
    away=s.expect('ereki'+'r 10 · 始发地')
    return [int(x.split('tick ')[1].split()[0]) for x in (main,away)]
   startTicks=ticks();sleep(1.4);endTicks=ticks()
   assert all(j>i+20 for i,j in zip(startTicks,endTicks)),(startTicks,endTicks)
   action(b,'/multi off home');s.cmd('multi list','并行区块 2/')
   action(b,'/multi');assert '前往' in b.cmd('menu','CHECK MENU ');action(b,'close',.3)
   s.cmd('speed pause','已暂停');sleep(.9)
   for p in [a,b]:stats(p,'paused=true')
   t=ticks();sleep(.9);assert t==ticks()
   s.cmd('speed resume','全服速度 1×');sleep(.6)
   s.cmd('js Vars.state.rules.defaultTeam.items().set(Items.copper,75)','undefined')
   action(a,'/research conveyor');s.expect('Research Summer | conveyor')
   for p in [a,b]:assert 'belt=true' in p.cmd('status','CHECK STATUS ')
   action(b,'/tech');assert '关闭' in b.cmd('menu','CHECK MENU ');action(b,'close',.4)
   s.cmd('campsave','Campaign saved')
   action(a,'/multi off erekir',3.3)
   for p in [a,b]:stats(p,'erekir 10','players=2','active=0')
   s.cmd('multi list','并行区块已关闭')
   s.cmd('multi on','已开启');s.cmd('multi open serpulo','已开放 serpulo')
   action(a,'/joinsector serpulo',2.5)
   stats(a,'serpulo','players=1','admin=true','inventory=70')
   stats(b,'erekir 10','players=1')
   action(a,'/multi off home',2.5)
   for p in [a,b]:stats(p,'erekir 10','players=2','active=0')
   s.cmd('multi list','并行区块已关闭')
   for p in (a,b):p.close()
   s.close();s=server()
   s.cmd('campstatus','始发地')
   s.cmd('campaign serpulo','战役就绪');s.cmd('tech conveyor','已解锁')
   s.cmd('js "CASH "+Vars.state.rules.defaultTeam.items().get(Items.copper)','CASH 70')
   print('PASS',mode,v,file=log,flush=True);print('PASS',mode,v,flush=True)
  finally:
   for p in reversed(procs):
    try:p.close()
    except Exception:pass
if __name__=='__main__':run(*sys.argv[1:])
