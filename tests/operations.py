"""Disposable worlds. Never use test plugins with real saves."""
from fixture import *
def run():
 v='160.8'
 with tempfile.TemporaryDirectory(dir=base/'build',ignore_cleanup_errors=True) as tmp,(base/'build/operations.log').open('w',encoding='utf8') as log:
  root=Path(tmp)/'config';mods=root/'mods';mods.mkdir(parents=True);inject(mods,v,'Scenario')
  def server():
   s=Process(tmp,log,'-Xmx3800m','-jar',stock/(v+'.jar'),'config port '+available_port()+',campaign')
   s.expect('战役就绪',45);return s
  s=server()
  def cmd(op,word):
   line=s.cmd(op,word);return line.split(word,1)[-1].strip()
  def scenario(op,loc,n=''):
   return cmd('scenario '+op+' '+str(loc)+' '+str(n),'SCENARIO '+op+' '+str(loc)+' ')
  def tick(loc):return int(scenario('stat',loc).split(':')[1])
  def save(loc):return cmd('campbackup save serpulo '+loc,'已备份 serpulo '+loc+' · ')
  try:
   if 'process' in sys.argv[1:]:cmd('campprocess mode process','独立进程')
   cmd('campmods','模组诊断');cmd('multi on','并行模式已开启')
   cmd('camplife pin serpulo 170','已常驻');sleep(1.5);t=tick('170');sleep(1.5)
   assert tick('170')-t>60
   cmd('camplife unpin serpulo 170','已取消常驻')
   cmd('camplife idle 0','idle 0');cmd('campbackup keep 3','keep 3')
   home='170';one=cmd('scenario open frozenForest','SCENARIO opened ').split()[0]
   cmd('scenario grace '+one,'GRACE PASS')
   scenario('setstock',one,3000);cmd('campsave','Campaign saved');sleep(1.5)
   loc='serpulo '+one
   cmd('camplife pin '+loc+' 30','已常驻 30')
   sleep(2);t=tick(one);sleep(2);d=tick(one)-t;assert 48<=d<=74,d
   cmd('speed pause','已暂停');sleep(.6);t=tick(one);sleep(.65);assert t==tick(one)
   cmd('speed resume','全服速度');sleep(.5)
   assert int(cmd('scenario budget','BUDGET '))<60
   cmd('camplife adaptive off','adaptive off');cmd('camplife sleep '+loc,'仅可休眠')
   cmd('campperf history '+loc,'JVM');cmd('campperf profile '+loc,'正在采样')
   if 'process' in sys.argv[1:]:
    s.expect('RUNNABLE',20)
    cmd('campprocess status','新分区默认模式');s.expect(loc+' · local · PID')
   print('PASS pinned ticking, clock, budget, history',flush=True)
   cmd('camplife unpin '+loc,'已取消常驻');sleep(1)
   scenario('setstock',one,2400);cmd('campsave','Campaign saved');sleep(1.3)
   before=save(one);assert len(before)==13,before
   ref=(root/'campaign'/('serpulo-'+one+'.msav')).read_bytes()
   scenario('setstock',one,1300);save(one)
   cmd('campbackup restore '+loc+' '+before,'confirm')
   assert int(scenario('money',one))==1300
   cmd('campbackup restore '+loc+' '+before+' confirm','已提交区块回档')
   s.expect('Sector recovered '+loc);sleep(.6)
   assert (root/'campaign'/('serpulo-'+one+'.msav')).read_bytes()==ref
   assert int(scenario('money',one))==2400
   # Planned reloads must not consume the automatic crash restart budget.
   for _ in range(3):
    generation=save(one)
    cmd('campbackup restore '+loc+' '+generation+' confirm','已提交区块回档')
    s.expect('Sector recovered '+loc,25)
    assert int(scenario('money',one))==2400
   cmd('campperf','区块性能')
   assert 'R 0' in s.expect(loc+' · ')
   print('PASS four consecutive rewinds without consuming crash budget',flush=True)
   # Only the worker can pay. Fail publication and compare both sides of the inventory handoff.
   scenario('setstock',home,0)
   missing=root/'campaign/.ready/invalid';missing.parent.mkdir();missing.write_bytes(b'injected')
   cmd('research conveyor','已取消本次投入')
   missing.unlink();missing.parent.rmdir()
   assert int(cmd('scenario preview '+one,'PREVIEW '))==int(scenario('money',one))==2400
   cmd('research conveyor','已解锁')
   assert int(cmd('scenario preview '+one,'PREVIEW '))==int(scenario('money',one))==2395
   cmd('research conveyor','没有重复扣料')
   assert int(scenario('money',one))==2395
   print('PASS worker research rollback and immediate preview after retry',flush=True)
   scenario('setstock',one,2400);sleep(1.5)
   dest=cmd('scenario unlock crateredBattleground','UNLOCK ')
   cmd('scenario failcharge '+one,'INJECTED after charge')
   cmd('camplaunch serpulo '+one+' '+dest+' copper=300','保存失败，取消开放')
   injected=root/'campaign/.ready/injected';assert injected.exists()
   injected.unlink();injected.parent.rmdir()
   assert int(scenario('money',one))==2400
   assert int(cmd('scenario preview '+one,'PREVIEW '))==2400
   assert not (root/'campaign'/('serpulo-'+dest+'.msav')).exists()
   print('PASS injected failure after debit, refund and destination not published',flush=True)
   cmd('camplaunch serpulo '+one+' '+dest+' copper=300','已开放 serpulo')
   # A shard costs 1,000 copper in this build, plus 300 carried to the target.
   assert int(scenario('money',one))==1100
   assert int(cmd('scenario preview '+one,'PREVIEW '))==1100
   assert int(scenario('money',dest))>=300
   cmd('camplaunch serpulo '+one+' '+dest,'区块已经开放')
   assert int(scenario('money',one))==1100
   print('PASS worker-to-worker launch, exact debit and no repeat charge',flush=True)
   cmd('camplife idle 5','idle 5');s.expect('Sector asleep '+loc,20)
   cmd('scenario cooldown '+one+' '+dest,'COOLDOWN PASS')
   print('PASS combat grace edge and no wake during transfer cooldown',flush=True)
   cmd('camplife idle 0','idle 0');cmd('camplife wake '+loc,'已开放 serpulo')
   assert int(scenario('money',one))==1100
   cmd('camplife pin '+loc+' 15','已常驻 15')
   sleep(3);cmd('campperf result','RUNNABLE')
   s.close();s=server();cmd('multi on','并行模式已开启')
   cmd('multi list',loc);sleep(1.1);t=tick(one);sleep(2);assert 20<=tick(one)-t<=40
   cmd('camplife unpin '+loc,'已取消常驻')
   print('PASS sleep, automatic restart of pinned sector, persisted rate',flush=True)
   cmd('multi off home','集合 serpulo')
   scenario('setstock',home,1540);saved=save(home)
   scenario('setstock',home,250)
   cmd('campbackup restore serpulo '+home+' '+saved+' confirm','已提交区块回档')
   assert int(scenario('money',home))==1540
   cmd('scenario history','HISTORY DUE');s.expect('History saved serpulo 170',10)
   cmd('campbackup interval 0','interval 0')
   for _ in range(4):save(home)
   folder=root/'campaign/.history/serpulo-170.msav'
   assert len(list(folder.iterdir()))==3
   older=sorted(folder.iterdir())[0];(older/'world.msav').write_bytes(b'bad')
   cmd('campbackup restore serpulo 170 '+older.name+' confirm','操作失败')
   assert int(scenario('money',home))==1540
   print('PASS primary rollback, retention and corruption rejection',flush=True)
  finally:s.close()
if __name__=='__main__':run()
