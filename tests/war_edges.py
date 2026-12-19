"""Duel controls, empty/duplicate manifests, launch and relief accounting with two clients."""
from war import check
from time import sleep
import re
def edges(v,mode,s,a,b,teams,act,stats,read):
 def cmd(i,action,part):
  line=s.cmd(f'fixture send {i} {action}','RESULT ')
  assert part in line,(action,part,line)
  return line
 def count(place,i=0):
  line=s.cmd(f'fixture count {place} {i}','FIXTURE count ')
  return {k:int(v) for k,v in re.findall(r'(\w+)=(\d+)',line) if k in ('units','copper','lead','silicon','titanium')}
 def option(k,val):
  s.cmd(f'war exp {k} {val}',{'mode':'登陆方式','supply':'后方增援','joint':'多区联合强攻','troops':'携带部队','kits':'预制阵地','attacksize':'双队强攻每批上限'}[k]+' '+val)
 s.cmd('war fronts 2','交火上限 2')
 s.cmd('fixture fill','FIXTURE filled')
 cmd(1,'launch groundZero shard copper=30','已着陆')
 cmd(0,'join groundZero','只能进入己方')
 cmd(0,'army groundZero','己方核心')
 cmd(0,'scout groundZero',' · ')
 cmd(0,'scout groundZero','侦察冷却')
 s.cmd('fixture army:flare:19 first 0','units=19')
 start=count('first')
 base='invade groundZero shard '
 for spec,error in [('copper=1 copper=2','数量无效'),('dir=oops','数量无效'),('copper=-1','数量无效'),
    ('copper=2001','数量无效'),('copper=1.5','数量无效'),('lead=1=2','数量无效'),
    ('unit.flare=0','数量无效'),('unit.flare=all','上限 8'),('unit.flare=8 pilots=1','上限 8'),
    ('unit.flare=1 unit.flare=1','不能重复'),('pilots=3 copper=2000','物资不足')]:
  cmd(0,base+spec,error)
 cmd(0,'invade groundZero nucleus unit.flare=1','核心过小')
 option('mode','direct');cmd(0,base+'unit.flare=1','强攻已关闭')
 option('mode','auto');option('troops','off')
 cmd(0,base+'pilots=1','上限 0');cmd(0,base+'unit.flare=1','上限 0')
 s.cmd('war exp mode assault','强攻需要开启携带部队')
 option('troops','on');option('kits','off');cmd(0,base+'kit=guard unit.flare=2','预制阵地已关闭')
 option('kits','on')
 assert count('first')==start
 s.cmd('fixture block groundZero 1','belts=')
 option('attacksize','unlimited')
 cmd(0,'launch groundZero shard unit.flare=9','上限 8')
 option('attacksize','inherit')
 cmd(0,base+'unit.flare=8 copper=2000','先遣队已抵达')
 assert count('first')['units']==11 and count('first').get('copper',0)==start['copper']-3000
 assert count('groundZero')['units']==8
 cmd(0,base+'unit.flare=1','只能发往')
 for key in ('supply','joint','troops'):
  option(key,'off');cmd(0,'reinforce groundZero unit.flare=1','只能增援己方')
  option(key,'on')
 cmd(0,'reinforce groundZero unit.flare=9','上限 8')
 cmd(0,'reinforce groundZero unit.flare=8','前线增援已抵达')
 cmd(0,'reinforce groundZero unit.flare=1','冷却剩余')
 assert count('groundZero')['units']==16 and count('first')['units']==3
 s.cmd('fixture wipe groundZero 0','units=0');sleep(1.5)
 start['units']=3
 assert count('first')==start,(start,count('first'))
 cmd(0,base+'unit.flare=1','冷却剩余')
 assert count('groundZero',1)['copper']==30
 print('PASS rejection without debit, capacity, controls, first relief burst, exact escrow, retry',flush=True)
if __name__=='__main__':check('160.8','duel',edges)
