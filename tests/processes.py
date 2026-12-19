"""Stock server integration. Only terminate the child of this test's disposable coordinator."""
from play import *
import signal

def run(v):
 with tempfile.TemporaryDirectory(dir=base/'build',prefix='worker-',ignore_cleanup_errors=True) as tmp,(base/'build'/('process-'+v+'.log')).open('w',encoding='utf8') as log:
  root=Path(tmp)/'config';mods=root/'mods';mods.mkdir(parents=True);shutil.copy2(servermod,mods)
  def start():
   s=Process(tmp,log,'-Xmx1800m','-jar',stock/(v+'.jar'),'config port '+available_port())
   s.expect('MMCPS 0.1.4-dev2',45);return s
  s=start()
  def pid(loc):
   s.cmd('campprocess status','新分区默认模式')
   line=s.expect(loc+' · local · PID ')
   return int(re.search(r'PID (\d+)',line)[1])
  def kill(loc):
   child=pid(loc)
   assert child>1 and child!=s.p.pid
   # Verify that it is this test's child JVM before injecting the crash.
   jcmd=Path(os.environ['JAVA_HOME'])/'bin'/'jcmd'
   running=sp.check_output([jcmd,str(child),'VM.command_line'],encoding='utf8',errors='replace')
   assert 'coopcampaign.WorkerMain --stdio' in running and Path(tmp).name in running,running
   os.kill(child,signal.SIGTERM)
   s.expect('Sector recovered '+loc,50)
   assert child!=pid(loc)
  try:
   s.cmd('campprocess status','thread')
   for bad in ['heap 255','heap 8193','node unknown','mode invalid','heap NaN']:
    s.cmd('campprocess '+bad,'campprocess status |')
   s.cmd('campprocess heap 512','-Xmx512m')
   s.cmd('campprocess mode process','独立进程')
   s.cmd('campaign','战役就绪')
   s.cmd('multi on','并行模式已开启')
   s.cmd('multi open erekir','已开放 erekir')
   loc='erekir 10'
   s.cmd('campperf','PID ')
   s.cmd('campprocess restart serpulo 170','只能选择')
   s.cmd('campprocess migrate '+loc+' process unknown','campprocess status |')
   p=pid(loc)
   s.cmd('camplife pin '+loc+' 30','已常驻')
   sleep(2)
   def tick():
    s.cmd('multi list','并行区块 2/')
    return int(s.expect(loc+' · ').split('tick ')[1].split()[0])
   t=tick();sleep(1.5);assert tick()>t+20
   s.cmd('campsave','Campaign saved')
   s.cmd('campprocess restart '+loc,'区块热切换完成')
   assert pid(loc)!=p and tick()>=t
   s.cmd('campprocess migrate '+loc+' thread','区块热切换完成')
   s.cmd('campprocess status','新分区默认模式');s.expect(loc+' · 多线程')
   s.cmd('campprocess migrate '+loc+' process','区块热切换完成')
   s.cmd('campprocess mode thread','多线程')
   kill(loc)
   s.cmd('campperf','R 1')
   s.cmd('camplife unpin '+loc,'已取消常驻')
   s.cmd('multi off home','集合 serpulo')
   print('PASS',v,'JVM, clock, handoff, migration, real child exit, restart policy',flush=True)
   s.cmd('campprocess mode process','独立进程')
   s.close();s=start()
   s.cmd('campprocess status','process · local · -Xmx512m')
   for mode in ('duel','siege'):
    ready=s.cmd('war start '+mode,'PvP ready '+mode)
    loc='serpulo '+re.search(r'first=(\d+)',ready)[1]
    s.cmd('war pause on','暂停')
    before=s.cmd('war inspect','mask=3').split('mask=3')[1]
    s.cmd('war save','PvP saved')
    s.cmd('campprocess restart '+loc,'区块热切换完成')
    assert before==s.cmd('war inspect','mask=3').split('mask=3')[1]
    kill(loc)
    assert before==s.cmd('war inspect','mask=3').split('mask=3')[1]
    s.cmd('war stop','war resume')
    s.cmd('war resume','PvP ready '+mode)
    s.cmd('war status','暂停')
    s.cmd('war inspect','mask=3')
    s.cmd('war stop','war resume')
    print('PASS',v,mode,'restart, crash and saved match',flush=True)
  except BaseException:
   for path in root.glob('campaign-workers/*/worker.log'):
    print(path,path.read_text('utf-8',errors='replace')[-2200:],flush=True)
   print('\n'.join(s.lines[-38:]),flush=True)
   raise
  finally:s.close()
if __name__=='__main__':
 for v in sys.argv[1:] or ['160.8']:run(v)
