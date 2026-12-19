"""Campaign siege uses the same shipment and warning ledger with its usual role limits."""
from war import check
from time import sleep
def siege_orders(v,mode,s,a,b,teams,act,stats,read):
 def send(i,line,part):
  result=s.cmd(f'fixture send {i} {line}','RESULT ')
  assert part in result,(line,result)
 def checkunits(place,side,n,*extra):
  line=s.cmd(f'fixture count {place} {side}','FIXTURE count ')
  for phrase in (f'units={n} ',*extra):assert phrase in line,(phrase,line)
 s.cmd('war fronts 2','交火上限 2')
 s.cmd('war exp hold 60','连续控制秒数 60')
 s.cmd('war exp points 4','每批兵力点数 4')
 s.cmd('war exp travel 5','跨区运输秒数 5')
 s.cmd('war exp warning 5','进攻预警秒数 5')
 s.cmd('war exp firstcd on','首波增援冷却 on')
 s.cmd('fixture fill','FIXTURE filled')
 s.cmd('fixture army:flare:4 first 0','units=4')
 s.cmd('fixture army:flare:2 first 1','units=2')
 send(1,'invade frozenForest shard unit.flare=1','只能发往')
 send(0,'invade frozenForest shard unit.flare=4 pilots=1','兵力点数超限')
 send(0,'invade frozenForest shard unit.flare=3 pilots=1','运输在途')
 send(1,'flights','进攻预警')
 checkunits('frozenForest',0,0)
 send(1,'reinforce frozenForest unit.flare=1 copper=10','运输在途')
 for i in range(45):
  if '暂无在途运输' in s.cmd('war flights','[I]'):break
  sleep(.3)
 else:raise AssertionError('No delivery')
 checkunits('frozenForest',0,4,'core=false','alpha=1','flare=3')
 checkunits('frozenForest',1,1,'core=true','flare=1','copper=210')
 send(1,'reinforce frozenForest unit.flare=1','冷却剩余')
 send(0,'reinforce frozenForest unit.flare=1','只能增援己方')
 print('PASS siege dispatch, warning, pilot and point limits, red defense in transit',flush=True)
if __name__=='__main__':check('160.8','siege',siege_orders)
