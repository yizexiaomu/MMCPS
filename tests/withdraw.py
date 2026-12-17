"""A lost advance party spends its hired aircraft and troops once, then releases the front."""
from war import check
import sys,re
from time import sleep

def withdraw(v,mode,s,a,b,teams,act,stats,read):
 yellow,red=(a,b) if 'sharded' in teams[0] else (b,a)
 def command(side,cmd,expect):
  result=s.cmd('fixture send '+str(side)+' '+cmd,'RESULT ')
  assert expect in result,(expect,result)
  return result
 def first():
  line=s.cmd('fixture count first 0','FIXTURE count first')
  return tuple(int(re.search(k+r'=(\d+)',line).group(1)) for k in ['copper','lead','units','silicon'])
 s.cmd('war fronts 2','交火上限 2');s.cmd('fixture fill','FIXTURE filled')
 s.cmd('fixture forces first 0','units=4');c,l,n,si=first()
 command(1,'launch groundZero shard copper=80','已着陆')
 s.cmd('fixture block groundZero 1','belts=')
 command(0,'invade groundZero shard pilots=2 unit.flare=1 copper=75 kit=outpost','先遣队已抵达')
 command(0,'join groundZero','黄队');sleep(2)
 stats(yellow,'alive=true')
 act(yellow,'/war');read(yellow,'menu','缩为仅核心','远征进度');act(yellow,'close')
 command(0,'shrink','阵地材料已退回')
 command(0,'shrink','已经是最小')
 s.cmd('fixture wipe groundZero 0','units=0');sleep(2.2)
 assert first()==(c-200,l-100,n-1,si),first()
 s.cmd('war status','交火 1/2')
 command(0,'invade groundZero shard pilots=1','冷却剩余')
 s.cmd('war save','PvP saved');s.cmd('war stop','war resume');s.cmd('war resume','PvP ready duel')
 for peer in [a,b]:
  act(peer,'close');peer.send('join');s.expect('PvP join team=',25);sleep(1.3)
 assert first()==(c-200,l-100,n-1,si),first()
 command(0,'invade groundZero shard pilots=1','冷却剩余')
 print('PASS withdrawal, casualty and refund ledger',v,flush=True)
if __name__=='__main__':check(sys.argv[1],'duel',withdraw)
