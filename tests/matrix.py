from pathlib import Path
import os,sys,threading,re,queue,shutil,subprocess as sp,tempfile,time,traceback,hashlib
import concurrent.futures as cf
from ports import available_port
base=Path(__file__).resolve().parents[1]
plugin=base/'build/CoopCampaign-Parallel-140-160.8.jar'
java=os.environ.get('CAMPAIGN_JAVA','java')
lock=threading.Lock()
busy=set()
class Process:
 def __init__(self,dir,log,*args,tag='S',profile=None):
  self.tag=tag;self.log=log;self.q=queue.Queue();self.lines=[]
  self.p=sp.Popen([java,'-XX:ActiveProcessorCount=2','-Xms32m','-Xmx520m','-Dfile.encoding=UTF-8','-Duser.language=en',*map(str,args)],cwd=dir,env=({**os.environ, 'MINDUSTRY_DATA_DIR':str(profile),'APPDATA':str(profile)} if profile else os.environ),stdin=sp.PIPE,stdout=sp.PIPE,stderr=sp.STDOUT,encoding='utf8',errors='replace')
  def read():
   for line in self.p.stdout:
    line=re.sub(r'\x1b\[[\d;]*m','',line.rstrip())
    print(self.tag,line,file=log,flush=True)
    self.q.put(line);self.lines.append(line)
  self.t=threading.Thread(target=read,daemon=True);self.t.start()
 def send(self,line):
  print(self.tag,'>',line,file=self.log,flush=True)
  self.p.stdin.write(line+'\n');self.p.stdin.flush()
 def expect(self,part,wait=25):
  end=time.monotonic()+wait
  while time.monotonic()<end:
   try:
    line=self.q.get(timeout=.25)
    if part in line:return line
    if 'CHECK FAILED' in line or 'Exception in thread' in line or re.search(r'(NoSuch|IllegalAccess|AbstractMethod|IncompatibleClassChange|NoClassDefFound|Verify)Error|战役加载失败|未能启动监听',line):raise AssertionError(line)
   except queue.Empty:
    if self.p.poll()!=None:break
  raise AssertionError(self.tag+' missing '+part+' '+str(self.p.poll())+' '+str(self.lines[-2:]))
 def cmd(self,s,expect):
  self.send(s);return self.expect(expect)
 def close(self):
  try:
   if self.p.poll()==None:
    self.send('exit' if self.tag=='S' else 'quit')
    self.p.wait(30)
  finally:
   if self.p.poll()==None:self.p.kill();self.p.wait()
   self.t.join(timeout=2)
