"""Activate all dev3 controls through the admin globe and verify stock-player warnings and reports."""
from war import check
from time import sleep
def controls(v,mode,s,a,b,teams,act,stats,read):
 def press(name):
  read(a,'menu',name)
  act(a,'button '+name,.55)
 def cmd(side,raw,want):
  line=s.cmd('fixture send '+str(side)+' '+raw,'RESULT ')
  assert want in line,(raw,want,line)
  return line
 side=0 if 'sharded' in teams[0] else 1
 act(a,'N',1.2);read(a,'atlas','管理员')
 act(a,'act atlas-war-settings')
 press('远征设置');press('下一页')
 read(a,'menu','每批兵力点数','首波增援冷却','跨区运输秒数','进攻预警秒数')
 press('每批兵力点数');press('自定义数量')
 for value in ('3','2','确认'):press(value)
 press('首波增援冷却');press('开启')
 press('跨区运输秒数');press('10')
 press('进攻预警秒数');press('15')
 line=s.cmd('war exp','每批兵力点数 32')
 for value in ('首波增援冷却 on','跨区运输秒数 10','进攻预警秒数 15'):assert value in line,line
 act(a,'close');act(a,'act atlas-close')
 act(a,'/lang en');act(a,'/war')
 read(a,'menu','Shipments and warnings','Unit point costs')
 press('Match settings');press('Expedition settings');press('Next')
 read(a,'menu','Points per shipment','Initial reinforcement cooldown · On','Transit time','Attack warning')
 act(a,'close')
 s.cmd('war exp travel off','跨区运输秒数 off')
 s.cmd('war fronts 2','交火上限 2');s.cmd('fixture fill','FIXTURE filled')
 cmd(1-side,'launch groundZero shard','已着陆')
 s.cmd('fixture army:eclipse:1 first '+str(side),'units=1')
 cmd(side,'invade groundZero shard unit.eclipse=1','预计抵达 15s')
 sleep(.7)
 warn=read(b,'messages','进攻预警','预计抵达 15s')
 assert '调兵 1' not in warn and '兵力点数 32' not in warn,warn
 act(b,'/war');read(b,'menu','运输与预警','兵力点数表')
 assert '对战设置' not in read(b,'menu')
 act(b,'close')
 act(a,'/war flights');read(a,'messages','In transit','Unit points 32')
 act(b,'/war flights');read(b,'messages','进攻预警')
 print('PASS admin globe and keypad, four controls, English menu, stock defender warning and private report',flush=True)
if __name__=='__main__':check('160.8','duel',controls)
