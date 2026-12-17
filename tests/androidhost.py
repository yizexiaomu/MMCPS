"""Isolated 160.8 server + desktop peer. Join from the test Android device using the printed port."""
from play import *
v='160.8'
folder=base/'build'/'android-run'
folder.mkdir(exist_ok=True)
jar=desktop(v)
sp.run(['javac','-encoding','UTF-8','-cp',str(jar),'-d',str(folder),str(base/'tests/CheckClient.java')],check=True)
port=available_port()
print('PORT',port,flush=True)
with tempfile.TemporaryDirectory(dir=base/'build',ignore_cleanup_errors=True) as tmp,(folder/'session.log').open('w',encoding='utf8') as log:
 profile=Path(tmp)/'test'
 mod=base/'build'/artifact(v)
 for d,f in [(Path(tmp)/'config/mods',servermod),(profile/'mods',mod)]:
  d.mkdir(parents=True);shutil.copy2(f,d)
  print('TEST',f.name,hashlib.sha256(f.read_bytes()).hexdigest(),file=log)
 if '--pads' in sys.argv:
  from fixture import inject
  inject(Path(tmp)/'config/mods',v,'Scenario')
 s=Process(tmp,log,'-Xmx2200m','-jar',stock/(v+'.jar'),'config port '+port+',campaign')
 a=None
 try:
  s.expect('战役就绪')
  if '--fdroid' in sys.argv:s.cmd('config allowCustomClients true','allowCustomClients set to true')
  if '--pads' in sys.argv:
   s.cmd('scenario calm groundZero','SCENARIO calm')
   s.cmd('multi on','并行模式已开启')
   for name in ['frozenForest','crateredBattleground']:s.cmd('scenario open '+name,'SCENARIO opened')
   s.cmd('scenario factory 170 0 2','SCENARIO factory')
   s.cmd('scenario factory 64 4 0','SCENARIO factory')
   s.cmd('scenario water 170 3000','SCENARIO water')
   s.cmd('camproute 219 64','→')
  s.cmd('js Vars.state.rules.defaultTeam.items().set(Items.copper,75)','undefined')
  a=Process(tmp,log,'-Xmx1400m','-Duser.language=zh','-Duser.country=CN','-Dmindustry.data.dir='+str(profile),'-cp',os.pathsep.join((str(folder),str(jar))),'CheckClient',port,'Desktop',profile=profile,tag='PC')
  a.expect('CHECK READY',60);s.expect('has connected.',30)
  print('Ready',port,flush=True)
  ctl=folder/'commands.txt';ctl.write_text('',encoding='utf8')
  count=0
  for _ in range(7200):
   lines=ctl.read_text(encoding='utf-8-sig').splitlines()
   for cmd in lines[count:]:
    if cmd=='exit':sys.exit()
    if cmd.startswith('PC '):a.send(cmd[3:])
    elif cmd:s.send(cmd)
   count=len(lines)
   sleep(.2)
 finally:
  if a:a.close()
  s.close()
