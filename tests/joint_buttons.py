"""End-to-end duel attack via vanilla menus, without issuing an attack from the fixture."""
from war import check
from time import sleep
import sys

def buttons(v,mode,s,a,b,teams,act,stats,read):
 attacker=b # Stock client, no admin or helper.
 side=0 if 'sharded' in teams[1] else 1
 def send(i,cmd):
  assert '已着陆' in s.cmd('fixture send '+str(i)+' '+cmd,'RESULT ')
 def inspect(loc,count,op='count'):
  line=s.cmd(f'fixture {op} {loc} {side}',f'FIXTURE {op} ')
  assert f'units={count} ' in line,line
  return line
 def button(name):
  read(attacker,'menu',name)
  act(attacker,'button '+name,.48)
 s.cmd('war fronts 2','交火上限 2')
 s.cmd('war exp hold 60','连续控制秒数 60')
 s.cmd('war exp attacksize unlimited','双队强攻每批上限 unlimited')
 s.cmd('fixture fill','FIXTURE filled')
 send(1-side,'launch groundZero shard')
 send(side,'launch frozenForest shard')
 s.cmd('fixture fill','FIXTURE filled')
 inspect('first',1,'army:flare:1')
 inspect('first',2,'army:horizon:1')
 inspect('first',3,'army:zenith:1')
 inspect('frozenForest',1,'army:antumbra:1')
 inspect('frozenForest',65,'army:eclipse:64')
 act(attacker,'/war')
 button('发射核心')
 for _ in range(48):
  labels=read(attacker,'menu')
  if '#170 ' in labels:break
  button('下一页')
 button('#170');button('shard');button('按服规登陆');button('强攻')
 button('携带部队')
 for unit in ['flare','horizon','zenith']:
  button(unit+' ×');button('全部出动')
 button('选择其他区块');button('#64 ')
 for unit in ['antumbra','eclipse']:
  button(unit+' ×');button('全部出动')
 button('返回');button('发射核心');button('确认')
 sleep(1.2)
 inspect('first',0);inspect('frozenForest',0)
 line=inspect('groundZero',68)
 for token in ['flare=1','horizon=1','zenith=1','antumbra=1','eclipse=64','flags=68']:
  assert token in line,line
 act(attacker,'close');act(attacker,'/war join 170',2)
 stats(attacker,'sector=170','alive=true')
 act(attacker,'/lang en');act(attacker,'/war')
 read(attacker,'menu','Frontline reinforcements')
 button('Frontline reinforcements');read(attacker,'menu','Joint assault')
 print('PASS stock player, UI launch, 5 tiers, 64 T5, EN frontline panel',flush=True)
 # Cross both serialization page boundaries and keep a live player at the target.
 act(attacker,'close')
 inspect('frozenForest',1025,'army:flare:1025')
 receipt=s.cmd(f'fixture send {side} reinforce groundZero from.frozenForest.flare=all','RESULT ')
 assert '前线增援已抵达' in receipt and '调兵 1025' in receipt,receipt
 s.cmd('war pause on','暂停')
 sleep(.4)
 inspect('frozenForest',0)
 for phase in range(2):
  if phase:
   s.cmd('campprocess restart serpulo 170','区块热切换完成');sleep(1.6)
  line=inspect('groundZero',1093)
  assert 'flags=1093 ' in line and 'flare=1026' in line,line
 print('PASS 1,025 more troops from a remote base, 1,093 live units and flags across hot restart',flush=True)

if __name__=='__main__':check(sys.argv[1] if len(sys.argv)>1 else '160.8','duel',buttons)
