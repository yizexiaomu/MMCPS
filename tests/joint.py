"""Three real sources, two clients, one order. Run with and without MMCPS_TEST_PROCESS=1."""
from war import check
from time import sleep
import os,re,sys

def joint(v,mode,s,a,b,teams,act,stats,read):
 yellow,red=(a,b) if 'sharded' in teams[0] else (b,a)
 home=teams[0].split('sector=')[1].split()[0]
 dest='groundZero'
 def send(cmd,part,side=0):
  line=s.cmd('fixture send '+str(side)+' '+cmd,'RESULT ')
  assert part in line,(cmd,part,line)
  return line
 def inspect(place,n,op='count',*extra):
  line=s.cmd('fixture '+op+' '+place+' 0','FIXTURE '+op+' ')
  assert 'units='+str(n)+' ' in line,(place,n,line)
  for value in extra:assert value in line,(value,line)
  return line
 def option(k,n):
  s.cmd('war exp '+k+' '+str(n),{'hold':'连续控制秒数','attacksize':'双队强攻每批上限','joint':'多区联合强攻'}[k]+' '+str(n))
 def progress():
  return s.cmd('fixture report','REPORT 0').split('REPORT 0')[1]
 s.cmd('war fronts 2','交火上限 2')
 s.cmd('war limit 4','区块上限 · 4')
 act(a,'warhud');act(a,'button 对战设置');act(a,'button 远征设置');act(a,'button 下一页')
 read(a,'menu','双队强攻每批上限','多区联合强攻')
 act(a,'button 双队强攻每批上限');act(a,'button 自定义数量')
 for key in ['6','5','确认']:act(a,'button '+key)
 s.cmd('war exp','双队强攻每批上限 65')
 act(a,'button 双队强攻每批上限');act(a,'button 不限数量')
 s.cmd('war exp','双队强攻每批上限 unlimited')
 act(a,'close');option('attacksize','inherit')
 option('hold',10)
 s.cmd('fixture fill','FIXTURE filled')
 send('launch '+dest+' shard copper=80','已着陆',1)
 for sector in ['frozenForest','biomassFacility']:
  s.cmd('fixture fill','FIXTURE filled')
  send('launch '+sector+' shard','已着陆')
 s.cmd('fixture fill','FIXTURE filled')
 inspect('first',24,'army:zenith:24')
 inspect('frozenForest',24,'army:zenith:24')
 inspect('biomassFacility',16,'army:zenith:16')
 inspect('biomassFacility',20,'army:eclipse:4')
 inspect('frozenForest',28,'army:flare:4')
 before=re.search(r'copper=\d+',inspect('first',24))[0]
 order='invade groundZero shard unit.zenith=24 from.frozenForest.zenith=24 from.biomassFacility.zenith=all from.biomassFacility.eclipse=2 copper=70'
 send(order,'上限 8')
 option('attacksize',65)
 send(order,'上限 65')
 option('attacksize','unlimited')
 for invalid in ['0','-1','999999999999999999','NaN']:
  s.cmd('war exp attacksize '+invalid,'/war exp attacksize')
 act(b,'/war exp attacksize 1')
 s.cmd('war exp','双队强攻每批上限 unlimited')
 option('joint','off')
 send(order,'多区联合强攻')
 option('joint','on')
 send('invade groundZero shard unit.zenith=1 from.'+home+'.zenith=1','不能重复')
 send('invade groundZero shard from.groundZero.zenith=1','己方核心')
 send('invade groundZero shard unit.zenith=2147483648','数量无效')
 send(order.replace('zenith=24 from.biomass','zenith=25 from.biomass'),'可调部队不足')
 inspect('first',24,'count',before)
 inspect('frozenForest',28)
 inspect('biomassFacility',20)
 inspect(dest,0)
 if os.environ.get('MMCPS_TEST_ROLLBACK')=='1':
  s.cmd('fixture failcommit frozenForest','FIXTURE failcommit')
  send(order,'操作失败')
  for i in range(4):s.expect('Sector recovered serpulo',60)
  sleep(3)
  inspect('first',24,'count',before)
  inspect('frozenForest',28)
  inspect('biomassFacility',20)
  inspect(dest,0)
  assert '暂无先遣队' in progress()
  assert any('Injected unit commit failure' in l for l in s.lines)
  print('PASS injected commit failure, all four worlds recovered with pre-debit armies',flush=True)
 launch=send(order,'先遣队已抵达')
 target=re.search(r'/war join (\d+)',launch)[1]
 assert '调兵 66' in launch and '出兵区块 3' in launch,launch
 inspect('first',0)
 inspect('frozenForest',4)
 inspect('biomassFacility',2)
 inspect(dest,66,'count','zenith=64','eclipse=2','flags=66','core=false')
 send('reinforce groundZero copper=1','核心建成前')
 option('attacksize',1)
 send('reinforce groundZero from.frozenForest.flare=all from.biomassFacility.eclipse=all','前线增援已抵达')
 send('reinforce groundZero from.frozenForest.flare=1','冷却剩余')
 inspect('frozenForest',0);inspect('biomassFacility',0)
 s.cmd('war pause on','暂停')
 sleep(.4)
 line=inspect(dest,72,'count','flags=72','flare=4','eclipse=4','zenith=64')
 cap=re.search('rulesCap=-?[0-9]+',line)[0]
 snap=progress()
 assert '暂无先遣队' not in snap
 s.cmd('campprocess restart serpulo '+target,'区块热切换完成')
 assert progress()==snap,(snap,progress())
 inspect(dest,72,'count','flags=72',cap)
 s.cmd('war save','PvP saved');s.cmd('war stop','war resume');s.cmd('war resume','PvP ready duel')
 inspect(dest,72,'count','flags=72',cap)
 assert progress()==snap
 for p in [a,b]:
  act(p,'close');p.send('join');s.expect('PvP join team=',25);sleep(1.6)
 send('join groundZero','黄队')
 s.cmd('war pause off','运行')
 sleep(2)
 stats(yellow,'alive=true','sector='+target)
 for i in range(30):
  if '暂无先遣队' in progress():break
  if i==3:inspect(dest,72,'occupy')
  sleep(1)
 inspect(dest,72,'count','core=true','copper=70','flags=72',cap)
 s.cmd('campprocess restart serpulo '+target,'区块热切换完成')
 sleep(1.8)
 inspect(dest,72,'count','core=true','flags=72',cap)
 stats(yellow,'alive=true','sector='+target)
 print('PASS 66 + 6 flight, three sources, T1/T3/T5, ownership, cooldown, flags, reload, survivors',flush=True)
if __name__=='__main__':check(sys.argv[1] if len(sys.argv)>1 else '160.8','duel',joint)
