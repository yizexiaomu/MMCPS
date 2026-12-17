"""Run the real game's SDL client, isolated from the personal data directory."""
from matrix import *
from time import sleep
sys.path.insert(0,str(base))
from versions import artifact
stock=base/'jars' if (base/'jars').exists() else base.parent/'universal/jars'
official=base/'desktops' if (base/'desktops').exists() else base.parent/'client-universal/desktops'
def desktop(v):
 f=official/(v+'.jar')
 if f.exists():return f
 return {'160.8':base.parent/'universal/desktop160.8.jar','160.5':base.parent/'v160/Mindustry.jar'}[v]
servermod=base/'build/CoopCampaign-Parallel-140-160.8.jar'
def suite(v,kind='full'):
 clientmod=base/'build'/artifact(v)
 jar=desktop(v)
 check=base/'build'/(kind+'-'+v)
 check.mkdir(exist_ok=True)
 sp.run(['javac','-J-Duser.language=en','-encoding','UTF-8','-cp',str(jar),'-d',str(check),str(base/'tests/CheckClient.java')],check=True)
 port=available_port()
 with tempfile.TemporaryDirectory(dir=base/'build',prefix='test-'+v+'-',ignore_cleanup_errors=True) as tmp,(check/'session.log').open('w',encoding='utf8') as log:
  print('TEST',v,kind,hashlib.sha256(clientmod.read_bytes()).hexdigest(),file=log)
  mods=Path(tmp)/'config/mods';mods.mkdir(parents=True)
  server=stock/(v+'.jar')
  moremods=Path(os.environ.get('TECHCLICK_TEST_MODS',str(Path(os.environ.get('APPDATA','.'))/'Mindustry/mods')))
  sf=moremods/'饱和火力3.3.3.2适配157.4.zip'
  if kind=='tiberia':shutil.copy2(sf,mods)
  if kind in ('legacy','tiberia'):
   server=base/'Mindustry-Campaign-157.4-v4.jar'
   if not server.exists():server=base.parents[1]/'outputs'/server.name
  elif kind!='vanilla':shutil.copy2(servermod,mods)
  procs=[]
  def start(tag,*args,profile=None):
   p=Process(tmp,log,*args,tag=tag,profile=profile);procs.append(p);return p
  def peer(tag,modded):
   profile=Path(tmp)/('desktop-'+tag);md=profile/'mods';md.mkdir(parents=True)
   if modded:shutil.copy2(clientmod,md)
   if kind=='tiberia':shutil.copy2(sf,md)
   if kind in ('tc','tiberia') and modded:
    for name in ['TimeControl-7.zip','MI2-Utilities-Java.1.12.0-157.1.zip']:
     shutil.copy2(moremods/name,md)
   return start(tag,'-Xmx2g','-Duser.language=zh','-Duser.country=CN','-Dmindustry.data.dir='+str(profile),'-cp',os.pathsep.join([str(check),str(jar)]),'CheckClient',port,tag,profile=profile)
  def get(p,cmd,*fields):
   line=p.cmd(cmd,'CHECK '+cmd.upper()+' ')
   for f in fields:assert f in line,(cmd,f,line)
   return line
  def status(p,*args):return get(p,'status',*args)
  def act(p,cmd,*fields):
   p.send(cmd);sleep(.78)
   return get(p,'atlas',*fields)
  def menu(p,cmd,field):
   p.send(cmd);sleep(.78);return get(p,'menu',field)
  def photo(p,name):
   if v in ['160.8','140','157.4'] or kind not in ['full','mixed']:
    p.cmd('shot '+name,'CHECK SCREEN '+name)
    shutil.copy2(Path(tmp)/(name+'.png'),check)
  def sample():
   s.send('js "SERVER_TIME "+Time.time+" "+java.lang.System.currentTimeMillis()+" "+Vars.state.tick')
   a.send('clock')
   line=[s.expect('SERVER_TIME ').split('SERVER_TIME ')[1],a.expect('CHECK CLOCK ').split('CHECK CLOCK ')[1]]
   if dual:line.append(b.cmd('clock','CHECK CLOCK ').split('CHECK CLOCK ')[1])
   return [[float(x) for x in l.split()[:3]] for l in line]
  def measure(rate):
   one=sample();sleep(1.4);two=sample()
   for tag,i,j in zip(['host','a','b'],one,two):
    speed=(j[0]-i[0])*1000/(j[1]-i[1])/60
    tick=(j[2]-i[2])*1000/(j[1]-i[1])/60
    print('RATE',tag,rate,round(speed,3),round(tick,3),file=log,flush=True)
    if rate:assert .70*rate<speed<1.30*rate and .70*rate<tick<1.30*rate,(tag,rate,speed,tick)
    else:assert speed==tick==0,(tag,speed,tick)
  dual=kind not in ['mixed','legacy']
  try:
   if kind=='vanilla':
    s=start('S','-jar',server,'config port '+port+',host')
    s.expect('Opened a server on port',40)
    a=peer('Dawn',True);a.expect('CHECK READY',60);s.expect('has connected.',35);sleep(2)
    get(a,'vanilla','game=true campaign=false map=mindustry.ui.dialogs.PlanetDialog tree=mindustry.ui.dialogs.ResearchDialog panel=false')
    print('PASS',v,kind,file=log,flush=True);print('PASS',v,kind,flush=True);return
   s=start('S','-jar',server,'config port '+port+',campaign')
   s.expect('战役就绪')
   a=peer('Dawn',True);b=peer('Dusk',dual)
   for p in [a,b]:p.expect('CHECK READY',60)
   for _ in range(2):s.expect('has connected.',35)
   sleep(2)
   status(a,'serpulo ','belt=false','bar=5.0 visible=true','disabled=true','map=cooptech')
   status(b,'serpulo ','belt=false',('map=cooptech' if dual else 'bar=none'))
   s.cmd('speed','同步插件 '+('2/2' if dual else '1/2'))
   act(a,'N','review=false','仅可查看','队伍所在区块','center=atlas-globe')
   photo(a,'viewer')
   act(a,'globe','队伍所在区块')
   if kind=='tiberia':
    act(a,'act atlas-planet-饱和火力-泰伯利亚','review=false','行星发射终端')
    photo(a,'tiberia-locked')
   act(a,'act atlas-planet-erekir','review=false','可着陆')
   act(a,'N','closed')
   sleep(.25)
   if dual:
    act(b,'/planetmap','review=false','队伍所在区块')
    b.send('close');sleep(.4)
   else:
    menu(b,'/planetmap' if kind!='legacy' else '/sectors','塞普罗' if kind!='legacy' else '零号地区')
    b.send('close');sleep(.4)
   s.cmd('js Vars.state.rules.defaultTeam.items().set(Items.copper,75)','undefined')
   a.send('J');sleep(.9)
   status(a,'tree=true')
   a.send('pan conveyor');sleep(.5)
   photo(a,'tree')
   if kind=='policy':
    s.cmd('techperm view','科研策略已设为 view')
    assert '确认投入' not in menu(a,'click conveyor','科技树首页')
    a.send('close');sleep(.6)
    status(a,'tree=true','belt=false')
    s.cmd('techperm all','科研策略已设为 all')
    s.cmd('speedperm all','调速权限已设为 all');sleep(.6)
    status(a,'disabled=false');status(b,'disabled=false')
    b.send('speed 3');s.expect('全服速度 0.5× · Dusk');sleep(.5)
    measure(.5)
    b.send('reset');s.expect('全服速度 1× · Dusk');sleep(.4)
    s.cmd('speedperm admin','调速权限已设为 admin');sleep(.5)
    status(a,'disabled=true');status(b,'disabled=true')
   if kind=='wallet':
    a.send('seedview');get(a,'wallet','local=false items=75 invested=0')
   menu(a,'click conveyor','确认投入')
   if kind=='wallet':get(a,'wallet','local=false items=75 invested=0')
   photo(a,'confirm')
   a.send('button 确认投入')
   s.expect('Research Dawn | conveyor | used 5')
   sleep(.7)
   for p in [a,b]:status(p,'belt=true')
   if kind=='wallet':get(a,'wallet','local=false items=75 invested=0')
   a.send('close');sleep(.4);a.send('close');sleep(.6)
   s.cmd('admin add Dawn','Changed admin status')
   sleep(.75)
   status(a,'disabled=false')
   if dual:
    a.send('speed 7');s.expect('全服速度 1.5× · Dawn');sleep(.65)
    for p in [a,b]:status(p,'bar=7.0')
    measure(1.5)
   a.send('pause');s.expect('全服速度 已暂停');sleep(.7)
   for p in [a,b]:status(p,'paused=true')
   photo(a,'pause')
   measure(0)
   a.send('pause');s.expect('全服速度 '+('1.5' if dual else '1')+'×');sleep(.65)
   for p in [a,b]:status(p,'paused=false')
   if dual:
    a.send('reset');s.expect('全服速度 1× · Dawn');sleep(.5)
   if kind=='rates':
    for i,r in enumerate('0.0625 0.125 0.25 0.5 0.75 1 1.25 1.5 1.75 2 2.5 3 3.5 4 5 6 7 8 10 12 16'.split()):
     a.send('speed '+str(i));s.expect('全服速度 '+r+'× · Dawn');sleep(.35)
     for p in [a,b]:status(p,'bar='+str(i)+'.0 ')
     if i in (0,20):measure(float(r))
    a.send('reset');s.expect('全服速度 1× · Dawn');sleep(.65)
   act(a,'map','管理员','队伍所在区块')
   if kind=='tiberia':
    act(a,'act atlas-planet-饱和火力-泰伯利亚','管理员','review=false','行星发射终端')
   act(a,'act atlas-planet-erekir','review=true','可着陆')
   photo(a,'admin')
   menu(a,'act atlas-review','确认全员切换')
   s.cmd('admin remove Dawn','Changed admin status')
   a.send('button 确认全员切换');sleep(.75)
   for p in [a,b]:status(p,'serpulo ')
   s.cmd('admin add Dawn','Changed admin status')
   act(a,'N','管理员')
   act(a,'act atlas-planet-erekir','review=true','可着陆')
   menu(a,'act atlas-review','确认全员切换')
   a.send('button 确认全员切换');sleep(2.6)
   for p in [a,b]:status(p,'erekir 10')
   act(a,'N','管理员','队伍所在区块')
   a.send('close');sleep(.45)
   a.send('J');sleep(.65);status(a,'tree=true','root=core-bastion')
   a.send('close');sleep(.5)
   a.send('leave');sleep(.95)
   status(a,'menu','visible=false','map=mindustry.ui.dialogs.PlanetDialog')
   a.send('close');sleep(.4);a.send('join');s.expect('has connected.',22);sleep(1.6)
   status(a,'erekir 10','visible=true','map=cooptech')
   act(a,'N','队伍所在区块')
   a.send('close');sleep(.3)
   if kind=='tiberia':
    s.cmd('js SectorPresets.planetaryTerminal.sector.info.wasCaptured=true','true')
    s.send('campaign tiberia');sleep(4)
    for p in [a,b]:status(p,'饱和火力-泰伯利亚 1')
    act(a,'N','管理员','队伍所在区块');photo(a,'tiberia')
    a.send('close');sleep(.55);a.send('J');sleep(.8)
    status(a,'tree=true','root=饱和火力-前哨基地')
   print('PASS',v,kind,file=log,flush=True)
   print('PASS',v,kind,flush=True)
  finally:
   for p in reversed(procs):
    try:p.close()
    except Exception:pass
if __name__=='__main__':suite(sys.argv[1],sys.argv[2] if len(sys.argv)>2 else 'full')
