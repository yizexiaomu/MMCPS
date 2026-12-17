from play import *
def check(v='160.8',loops='5'):
 with tempfile.TemporaryDirectory(dir=base/'build',ignore_cleanup_errors=True) as tmp,(base/'build'/('cycles-'+v+'.log')).open('w',encoding='utf8') as log:
  mods=Path(tmp)/'config/mods';mods.mkdir(parents=True);shutil.copy2(servermod,mods)
  s=Process(tmp,log,'-Xmx2300m','-jar',stock/(v+'.jar'),'config port '+available_port()+',campaign')
  def jcmd(cmd):
   return sp.check_output(['jcmd',str(s.p.pid),cmd],encoding='utf8',errors='replace')
  def audit():
   sleep(.45)
   jcmd('GC.run')
   data=jcmd('Thread.print')
   names=sorted(l.split('"')[1] for l in data.splitlines() if l.startswith('"') and not l.startswith(('"GC ','"G1 ','"C1 ','"C2 ')))
   loaders=jcmd('VM.classloader_stats')
   print('AUDIT',names,file=log,flush=True)
   print('AUDIT',len(names),'threads',loaders.count('java.net.URLClassLoader'),'URL loaders',flush=True)
   return len(names),loaders.count('java.net.URLClassLoader')
  try:
   s.expect('战役就绪')
   first=audit()
   for _ in range(int(loops)):
    s.cmd('multi on','已开启');s.cmd('multi open erekir','已开放 erekir')
    sleep(.3);s.cmd('multi off home','集合 serpulo');last=audit()
   assert last[0]<=first[0]+4 and last[1]<=first[1]+1,(first,last)
   print('PASS cycles',v,loops,flush=True)
  finally:s.close()
if __name__=='__main__':check(*sys.argv[1:])
