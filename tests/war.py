from fixture import inject as fromfixture
from play import *
def check(v='160.8',mode='duel',scenario=None):
 d=base/'build'/(((scenario.__name__+'-' if scenario.__name__!='run' else 'exp-') if scenario else 'pvp-')+mode+'-'+v);d.mkdir(exist_ok=True)
 jar=desktop(v);mod=base/'build'/artifact(v)
 sp.run(['javac','-J-Duser.language=en','-encoding','UTF-8','-cp',str(jar),'-d',str(d),str(base/'tests/CheckClient.java')],check=True)
 port=available_port()
 with tempfile.TemporaryDirectory(dir=base/'build',ignore_cleanup_errors=True) as tmp,(d/'session.log').open('w',encoding='utf8') as log:
  procs=[]
  print('TEST',v,mode,*[hashlib.sha256(f.read_bytes()).hexdigest() for f in (servermod,mod)],file=log)
  mods=Path(tmp)/'config/mods';mods.mkdir(parents=True);fromfixture(mods,v)
  def start(tag,*args,profile=None):
   obj=Process(tmp,log,*args,tag=tag,profile=profile);procs.append(obj);return obj
  def host():
   s=start('S','-Xmx2200m','-jar',stock/(v+'.jar'),'config port '+port+',campaign');s.expect('战役就绪',35);return s
  def peer(tag,installed=True,touch=False):
   profile=Path(tmp)/('client-'+tag);md=profile/'mods';md.mkdir(parents=True)
   if installed:shutil.copy2(mod,md)
   return start(tag,'-Xmx1600m','-Duser.language=zh','-Duser.country=CN','-Dmindustry.data.dir='+str(profile),'-Dtest.touch='+str(touch).lower(),'-Dtest.width='+('730' if touch else '1280'),'-Dtest.height='+('490' if touch else '800'),'-cp',os.pathsep.join((str(d),str(jar))),'CheckClient',port,tag,profile=profile)
  def act(p,cmd,delay=.65):
   p.send(cmd);sleep(delay)
  def photo(p,n):
   p.cmd('shot '+n,'CHECK SCREEN '+n);shutil.copy2(Path(tmp)/(n+'.png'),d)
  def check(p,cmd,*expect):
   line=p.cmd(cmd,'CHECK '+cmd.upper()+' ')
   for key in expect:assert key in line,(key,line)
   return line
  def panel(p,*expect):return check(p,'panel',*expect)
  def click(p,name,delay=.65):act(p,'act parallel-'+name,delay)
  def view(p):
   act(p,'map');act(p,'act atlas-parallel')
  def stats(p,*expect):return check(p,'stats',*expect)
  try:
   s=host();s.testdir=Path(tmp)
   if os.environ.get('MMCPS_TEST_PROCESS')=='1':s.cmd('campprocess mode process','独立进程')
   if scenario:
    s.cmd('war tech all','下局生效');s.cmd('war deftech all','下局生效')
   a=peer('Summer',mode!='bare',mode=='touch');b=peer('Winter',scenario is not None and scenario.__name__=='atlas',scenario is not None and scenario.__name__=='atlas')
   for p in (a,b):p.expect('CHECK READY',60)
   for i in range(2):s.expect('has connected.',30)
   sleep(2)
   main=stats(a,'serpulo','players=2').split('serpulo ')[1].split()[0]
   s.cmd('admin add Summer','Changed admin status');sleep(.7)
   stats(a,'admin=true')
   def war(p,*args):return check(p,'warstats',*args)
   act(a,"/war");check(a,"menu","双队开局","原版攻防","对战设置")
   act(a,"button 对战设置");act(a,"button 交火上限");act(a,"button 1");s.cmd("war settings","交火上限 1")
   act(a,"button 返回");act(a,"button "+("双队开局" if mode=="duel" else "原版攻防"));act(a,"button 确认")
   s.expect("PvP join team=",25);s.expect("PvP join team=",25);sleep(3)
   s.cmd("war inspect","mask=")
   teams=[war(p,mode,"players=2","alive=true","paused=false") for p in (a,b)]
   assert {'sharded','crux'}=={x.split('team=')[1].split()[0] for x in teams}
   if scenario:
    scenario(v,mode,s,a,b,teams,act,war,check)
    if (Path(tmp)/"warAtlas.png").exists():shutil.copy2(Path(tmp)/"warAtlas.png",d)
    assert not any("[E]" in l and "Injected sector failure" not in l and
        not (scenario.__name__=='interrupt' and 'IllegalStateException: Sector serpulo ' in l and l.endswith(' / war-receive')) and
        not (scenario.__name__=='joint' and os.environ.get('MMCPS_TEST_ROLLBACK')=='1' and
             'IllegalStateException: Sector serpulo ' in l and l.endswith(' / war-commit')) for l in s.lines)
    print("PASS",scenario.__name__,mode,v,flush=True)
    return
   act(a,'warhud');check(a,'menu','对战设置','队伍科技');act(a,'button 队伍科技');check(a,'menu','传送带')
   act(a,'button 传送带');act(a,'button 确认投入',1.4);act(a,'close')
   war(a,'conveyor=true');war(b,'conveyor=false')
   act(b,'/war');assert "对战设置" not in check(b,"menu","队伍科技")
   act(b,'close');act(b,'/war fronts 7');s.cmd('war settings','交火上限 1')
   act(a,'/war pause');war(b,'paused=true');act(a,'/war pause');war(b,'paused=false')
   if mode=='duel':
    price=s.cmd("war price shard","发射消耗")
    assert "copper=" in price and "lead=" in price,price
    act(a,"/war launch groundZero");sleep(.3)
    assert "not loaded" in s.cmd("war inspect "+main,"not loaded")
    s.cmd("fixture fill","FIXTURE filled")
    act(a,"/war launch groundZero shard copper=96",3.0)
    s.cmd("war status","交火 1/1")
    assert ("黄队" if "sharded" in teams[0] else "红队") in s.expect("#"+main+" ",6)
    act(b,"/war launch groundZero");sleep(.5)
    s.cmd("war status","交火 1/1")
    act(a,"/war join groundZero",3.2);s.cmd("war inspect "+main,"mask=");war(a,"sector="+main,"players=1","copper=96","alive=true");war(b,"players=1")
    s.cmd("war aid 250","进攻补给 250");s.cmd("war fronts 2","交火上限 2");act(b,"/war launch groundZero",2.2)
    s.cmd("war status","交火 2/2");act(b,"/war join groundZero",2.5)
    sleep(1.4);s.cmd("war inspect "+main,"mask=");war(a,"players=2","conveyor=true","alive=true");war(b,"players=2","conveyor=false","alive=true","copper=250")
   s.cmd("war save","PvP saved");s.cmd("war stop","war resume")
   s.cmd("war resume","PvP ready "+mode)
   for p in [a,b]:
    act(p,"close");p.send("join");s.expect("PvP join team=",25);sleep(2)
   sleep(1.4);s.cmd("war inspect "+main,"mask=");war(a,"players=2","conveyor=true","alive=true");war(b,"players=2","conveyor=false","alive=true")
   s.cmd("fixture destroy 0","FIXTURE destroyed");sleep(1)
   line=s.cmd("war status","胜方")
   assert "红队" in line and "暂停" in line,line
   for p in [a,b]:p.close()
   s.cmd("war stop","war resume");s.cmd("campaign","战役就绪")
   assert not any("[E]" in l for l in s.lines)
   print("PASS PvP",mode,v,flush=True)
  finally:
   for p in reversed(procs):
    try:p.close()
    except Exception:pass
if __name__=="__main__":check(*sys.argv[1:])
