"""Fixed lane skirmishes, separate from the end-to-end transfer tests. Stock 160.8."""
from fixture import *
import csv,fixture
def run():
 if len(sys.argv)>2:fixture.servermod=Path(sys.argv[2]).resolve()
 records=[]
 with tempfile.TemporaryDirectory(dir=base/'build',ignore_cleanup_errors=True) as tmp,(base/'build/assault-trial.log').open('w',encoding='utf8') as log:
  mods=Path(tmp)/'config/mods';mods.mkdir(parents=True);inject(mods,'160.8','AssaultTrial')
  s=Process(tmp,log,'-Xmx2500m','-jar',stock/'160.8.jar','config port '+available_port())
  try:
   s.expect('Type campaign',45)
   s.cmd('war exp','每批兵力上限')
   for seed in range(1,int(sys.argv[1] if len(sys.argv)>1 else 3)+1):
    for layout,kind,num in [('light','flare',8),('light','zenith',8)]+[('deep','zenith',n) for n in [8,24,32,48,64,96]]+[('deep','eclipse',8)]:
     s.send(f'trial {kind} {num} {seed} {layout}')
     line=s.expect('TRIAL ',70)
     print(line,flush=True)
     assert 'survivors=' in line and 'ticks=0' not in line
     row=dict(re.findall(r'(\w+)=(\w+)',line))
     assert int(row['n'])==num and int(row['seed'])==seed and row['core'] in ('true','false')
     records.append(dict(layout=layout,unit=kind,**row))
   assert not any('[E]' in l for l in s.lines)
  finally:s.close()
 with (base/'build/assault-combat.csv').open('w',encoding='utf8',newline='') as file:
  writer=csv.DictWriter(file,fieldnames=list(records[0]));writer.writeheader();writer.writerows(records)
 for layout,unit,n in dict.fromkeys((r['layout'],r['unit'],r['n']) for r in records):
  batch=[r for r in records if (r['layout'],r['unit'],r['n'])==(layout,unit,n)]
  print('RESULT',layout,unit,n,'destroyed',sum(r['core']=='false' for r in batch),'of',len(batch))
if __name__=='__main__':run()
