"""Real peers. Shipment admission, secrecy, loss of target, cooldown, in-flight hot and cold restores."""
from war import check
from time import sleep,monotonic
import re,sys,os

def transit(v,mode,s,a,b,teams,act,stats,read):
 def cmd(side,cmd,expected=''):
  line=s.cmd('fixture send '+str(side)+' '+cmd,'RESULT ').split('RESULT ',1)[1]
  assert expected in line,(cmd,expected,line)
  return line
 def inspect(where,n,side=0,op='count',*parts):
  line=s.cmd(f'fixture {op} {where} {side}',f'FIXTURE {op} {where} ')
  for x in (f'units={n} ',*parts):assert x in line,(where,x,line)
  return line
 def inv(place,n,side=0):
  line=inspect(place,n,side)
  return tuple(int(re.search(k+r'=(\d+)',line)[1]) if k+'=' in line else 0 for k in ('copper','lead','flags'))
 def setopt(k,val):
  key={'points':'每批兵力点数','travel':'跨区运输秒数','warning':'进攻预警秒数','firstcd':'首波增援冷却',
       'hold':'连续控制秒数','attacksize':'双队强攻每批上限','interval':'增援间隔秒数'}[k]
  s.cmd(f'war exp {k} {val}',key+' '+str(val))
 def wait_for(side,text,limit=22):
  start=monotonic()
  while monotonic()-start<limit:
   line=cmd(side,'flights')
   if text in line:return line
   sleep(.25)
  raise AssertionError((text,line))
 def reconnect():
  for peer in (a,b):
   act(peer,'close');peer.send('join');s.expect('PvP join team=',35);sleep(1.45)
 s.cmd('war fronts 2','交火上限 2');s.cmd('war limit 4','区块上限 · 4')
 line=s.cmd('war exp','每批兵力点数 off')
 for key in ('首波增援冷却 off','跨区运输秒数 off','进攻预警秒数 off'):assert key in line,line
 for key,bad in [('travel','-1'),('travel','3601'),('warning','0'),('warning','NaN'),('points','2147483648'),('firstcd','60')]:
  s.cmd(f'war exp {key} {bad}','/war exp '+key)
 for unit,points in [('flare',1),('horizon',2),('zenith',4),('antumbra',12),('eclipse',32)]:
  s.cmd('war points '+unit,'兵力点数 '+str(points))
 for key,val in [('points','1'),('firstcd','on'),('travel','1'),('warning','1')]:
  act(b,'/war exp '+key+' '+val,.25)
 line=s.cmd('war exp','每批兵力点数 off')
 for key in ('首波增援冷却 off','跨区运输秒数 off','进攻预警秒数 off'):assert key in line,line
 setopt('hold',60);setopt('attacksize','unlimited');setopt('interval',30)
 s.cmd('fixture fill','FIXTURE filled')
 cmd(1,'launch groundZero shard copper=80','已着陆')
 cmd(0,'launch frozenForest shard copper=100','已着陆')
 s.cmd('fixture fill','FIXTURE filled')
 inspect('first',4,0,'army:zenith:4')
 inspect('frozenForest',2,0,'army:eclipse:2')
 inspect('first',2,1,'army:flare:2')
 before=inv('first',4)
 setopt('points',47)
 order='invade groundZero shard unit.zenith=all from.frozenForest.eclipse=1 copper=75'
 cmd(0,order,'兵力点数超限 48 / 47')
 setopt('points',48)
 cmd(0,order+' pilots=1','兵力点数超限 49 / 48')
 assert inv('first',4)==before
 assert inv('frozenForest',2)[2]==2
 setopt('travel',10);setopt('warning',4);setopt('firstcd','on')
 receipt=cmd(0,order,'运输在途')
 assert '兵力点数 48' in receipt and '出兵区块 2' in receipt and '调兵 5' in receipt,receipt
 target=re.search(r'→ #(\d+)',receipt)[1]
 s.cmd('war pause on','暂停')
 c,l,flags=inv('first',0);assert c<before[0] and l<before[1] and flags==0
 inspect('frozenForest',1);inspect('groundZero',0)
 cmd(1,'flights','暂无在途')
 cmd(0,'join groundZero','只能进入己方')
 s.cmd('war status','交火 2/2')
 s.cmd('war fronts 1','不能小于现有战场数')
 first=cmd(0,'flights','运输在途');sleep(1);assert first==cmd(0,'flights')
 s.cmd('campprocess restart serpulo '+target,'区块热切换完成')
 assert first==cmd(0,'flights')
 s.cmd('war save','PvP saved');s.cmd('war stop','war resume');s.cmd('war resume','PvP ready duel')
 reconnect()
 assert first==cmd(0,'flights')
 assert inv('first',0)==(c,l,0)
 inspect('groundZero',0)
 setopt('points',1);setopt('travel','off');setopt('warning','off');setopt('firstcd','off')
 s.cmd('war pause off','运行')
 cmd(0,order,'已有运输在途')
 cmd(1,'reinforce groundZero unit.flare=2','兵力点数超限')
 cmd(1,'reinforce groundZero unit.flare=1 copper=7','增援已抵达')
 alert=wait_for(1,'进攻预警')
 assert '调兵' not in alert and '→' not in alert and '兵力点数' not in alert and '预计抵达' in alert,alert
 inspect('groundZero',0)
 wait_for(0,'暂无在途')
 inspect('groundZero',5,0,'count','flags=5','zenith=4','eclipse=1','core=false')
 inspect('groundZero',1,1,'count','copper=87')
 cmd(0,'reinforce groundZero from.frozenForest.eclipse=1','冷却剩余')
 s.cmd('war pause on','暂停');sleep(.3)
 s.cmd('war save','PvP saved');s.cmd('war stop','war resume');s.cmd('war resume','PvP ready duel')
 reconnect()
 s.cmd('war pause off','运行')
 cmd(0,'reinforce groundZero from.frozenForest.eclipse=1','冷却剩余')
 inspect('groundZero',5,0,'count','flags=5','core=false')
 assert inv('first',0)==(c,l,0)
 print('PASS point costs, mixed sources, exact debit, warning privacy, reservation, cooldown, paused hot restart and two reloads',v,flush=True)
if __name__=='__main__':check(sys.argv[1] if len(sys.argv)>1 else '160.8','duel',transit)
