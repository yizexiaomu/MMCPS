"""Play every mapped tech-tree preset from a clean save with in-game battle assistance."""
from fixture import *
import json
def run(planet='serpulo',resume=None):
 v='160.8';jar=desktop(v);port=available_port()
 root=base/'build'/('journey-'+planet)
 root.mkdir(exist_ok=True)
 check=root/(resume or time.strftime('%m%d-%H%M%S'));check.mkdir(exist_ok=True)
 print(check,flush=True)
 sp.run(['javac','-encoding','UTF-8','-cp',str(jar),'-d',str(check),str(base/'tests/CheckClient.java')],check=True)
 with (check/'session.log').open('a',encoding='utf8') as log:
  mods=check/'config/mods';mods.mkdir(parents=True,exist_ok=True);inject(mods,v,'Journey')
  profile=check/'player';md=profile/'mods';md.mkdir(parents=True,exist_ok=True);shutil.copy2(base/'build'/artifact(v),md)
  def server():
   return Process(check,log,'-Xmx3g','-XX:ActiveProcessorCount=5','-jar',stock/(v+'.jar'),'config port '+port+',campaign '+planet)
  s=server();a=None
  def result(timeout=50):
   end=time.monotonic()+timeout
   while time.monotonic()<end:
    try:line=s.q.get(timeout=.3)
    except queue.Empty:
     if s.p.poll()!=None:break
     continue
    if 'JOURNEY ERROR' in line or 'Exception' in line or 'Error:' in line or '[E]' in line:raise AssertionError(line)
    if 'JOURNEY ' in line or 'VICTORY ' in line:
     print(line,flush=True);return line
   raise AssertionError(s.lines[-6:])
  def sync(loc):
   end=time.monotonic()+45
   while time.monotonic()<end:
    sleep(.55);line=a.cmd('stats','CHECK STATS ')
    if planet+' '+loc+' ' in line and 'players=1' in line and 'alive=true' in line:return
   raise AssertionError(line)
  def audit(line):
   held,total,tech=map(int,re.search(r'held=(\d+)/(\d+) tech=(\d+)',line).groups())
   assert held==total and total>10,line
   return held,tech
  try:
   digest=hashlib.sha256(servermod.read_bytes()).hexdigest()
   print('TEST',v,digest,file=log,flush=True)
   s.expect('战役就绪',45)
   a=Process(check,log,'-Xmx1300m','-Dmindustry.data.dir='+str(profile),'-Dtest.fps=24','-Dtest.width=640','-Dtest.height=400','-cp',os.pathsep.join((str(check),str(jar))),'CheckClient',port,'Explorer',profile=profile,tag='PC')
   a.expect('CHECK READY',70);s.expect('has connected.',45);sleep(1.7)
   start=time.monotonic();s.cmd('speed 8','全服速度 8')
   won=[];launches=[]
   for _ in range(50):
    s.send('journey start');line=result()
    if 'JOURNEY BEGIN ' in line:
     name=line.split('BEGIN ')[1].split()[0]
     for k in range(13):
      try:line=result(10)
      except AssertionError as e:
       if not isinstance(e.args[0],list):raise
       s.send('journey status');line=result(8)
      if 'VICTORY ' in line:
       assert line.split('VICTORY ')[-1].split()[0]==name,line
       won.append(name);break
     else:raise AssertionError('no victory '+name)
    elif 'JOURNEY ALREADY ' not in line:raise AssertionError(line)
    sleep(.5)
    s.send('journey go');line=result(180)
    if 'JOURNEY AUDIT' in line:
     held,tech=audit(line);break
    assert 'JOURNEY LAUNCH' in line,line
    loc=line.split('id=')[1].split()[0];launches.append(line);sync(loc)
   else:raise AssertionError('route loop')
   if not resume:
    assert len(set(won))==len(won)==held and len(launches)==held-1,won
    assert ('planetaryTerminal' if planet=='serpulo' else 'origin') in won
   s.cmd('campsave','Campaign saved');a.close();s.close()
   s=server();s.expect('战役就绪',45);s.send('journey audit');assert audit(result())==(held,tech)
   data=dict(planet=planet,sha256=digest,seconds=round(time.monotonic()-start,2),held=held,tech=tech,victories=won,launches=launches,restart=True)
   (check/'pass.json').write_text(json.dumps(data,indent=2,ensure_ascii=False),encoding='utf8')
   print('PASS',planet,len(won),tech,flush=True)
  finally:
   if a:a.close()
   s.close()
if __name__=='__main__':run(*sys.argv[1:])
