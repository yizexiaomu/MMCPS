"""Two real peers. Exercise fenced transfer, pause, restart, blocked pads and defender rights."""
from war import check
from time import sleep
import sys,re,os

def run(v,mode,s,a,b,teams,act,stats,read):
 yellow,red=(a,b) if 'sharded' in teams[0] else (b,a)
 src=teams[0].split('sector=')[1].split()[0]
 dest='groundZero' if mode=='duel' else 'frozenForest'
 def send(i,line,part):
  result=s.cmd('fixture send '+str(i)+' '+line,'RESULT ')
  assert part in result,(part,result)
  return result
 def count(place,side,*checks,op='count'):
  line=s.cmd('fixture '+op+' '+place+' '+str(side),'FIXTURE '+op+' ')
  for t in checks:assert t in line,(t,line)
  return line
 def report():
  s.send('fixture report');return s.expect('REPORT 0')
 act(a,'warhud');act(a,'button 对战设置');act(a,'button 远征设置');read(a,'menu','连续控制秒数','后方增援')
 act(a,'button 连续控制秒数');act(a,'button 10');s.cmd('war exp','连续控制秒数 10');act(a,'close')
 act(b,'/war exp hold 5');s.cmd('war exp','连续控制秒数 10')
 s.cmd('war fronts 2','交火上限 2')
 s.cmd('fixture fill','FIXTURE filled')
 stock=re.search(r'copper=\d+',count('first',0,'units=4',op='forces')).group(0)
 if mode=='duel':
  send(1,'launch '+dest+' shard copper=80','已着陆')
  count(dest,1,'core=true',op='block')
  old=count(dest,1,'core=true').split('belts=')[1].split()[0];assert int(old)>100
  send(0,'launch '+dest+' shard','没有安全')
  assert 'belts='+old+' ' in count(dest,1)
  count('first',0,stock,'units=4')
  count(dest,1,'core=true',op='clear')
 else:
  send(1,'invade '+dest+' shard pilots=2','只能发往')
  send(1,'reinforce '+dest+' copper=1','只能增援')
 send(0,'invade '+dest+' shard unit.flare=9','上限')
 count('first',0,stock,'units=4')
 send(0,'scout '+dest,' · ')
 send(0,'invade '+dest+' shard unit.flare=2 pilots=1 copper=75 kit=guard','先遣队已抵达')
 count('first',0,'units=2')
 count(dest,0,'core=false','units=3')
 send(0,'invade '+dest+' shard pilots=1','只能发往')
 send(0,'join '+dest,'黄队');sleep(2.3)
 stats(yellow,'alive=true','team=sharded')
 s.cmd('war pause on','暂停');sleep(.4)
 snap=report();sleep(.7)
 assert snap.split('REPORT 0')[1]==report().split('REPORT 0')[1]
 if os.environ.get('MMCPS_TEST_PROCESS')=='1':
  s.cmd('campprocess restart serpulo '+dest,'区块热切换完成')
  sleep(1.5)
  assert snap.split('REPORT 0')[1]==report().split('REPORT 0')[1]
  count(dest,0,'core=false','units=3')
 s.cmd('war save','PvP saved');s.cmd('war stop','war resume');s.cmd('war resume','PvP ready '+mode)
 s.cmd('war pause off','运行')
 count(dest,0,'core=false','units=3')
 for p in [a,b]:
  act(p,'close');p.send('join');s.expect('PvP join team=',25);sleep(1.2)
 for j in range(28):
  progress=report()
  if '暂无先遣队' in progress:break
  if j==2 and '控制 0/' in progress:count(dest,0,'units=3',op='occupy')
  sleep(1)
 count(dest,0,'core=true','copper=75','units=2')
 # Landing sends a new world before the client has respawned. Poll the actual player state.
 for _ in range(24):
  snapshot=stats(yellow)
  if 'alive=true' in snapshot and 'unit=-1 ' not in snapshot:break
  sleep(.25)
 else:raise AssertionError('No pilot after landing')
 if mode=='siege':
  count('first',1,'units=4',op='forces')
  send(1,'reinforce '+dest+' unit.flare=1 copper=28','增援已抵达')
  count(dest,1,'units=1','hp=63.0')
  count('first',1,'units=3')
  send(1,'reinforce '+dest+' copper=28','冷却剩余')
  count(dest,1,'copper=228')
 else:
  count('first',1,'units=4',op='forces')
  send(1,'reinforce '+dest+' unit.flare=1 copper=28','增援已抵达')
  count(dest,1,'units=1','hp=63.0')
  count('first',1,'units=3')
  send(1,'reinforce '+dest+' copper=28','冷却剩余')
  count(dest,1,'copper=108')
 s.cmd('war save','PvP saved')
if __name__=='__main__':check(sys.argv[1],sys.argv[2],run)
