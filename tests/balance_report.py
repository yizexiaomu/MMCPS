"""Check all scenarios, compare matched teams and assemble a public CSV without server logs."""
from balance import cases,late,budget,rematch,base,stock,Process,available_port
from collections import Counter
import csv,re,tempfile

def costs():
 with tempfile.TemporaryDirectory(dir=base/'build',ignore_cleanup_errors=True) as tmp,(base/'build/budget.log').open('w',encoding='utf8') as log:
  s=Process(tmp,log,'-Xmx1600m','-jar',stock/'160.8.jar','config port '+available_port())
  try:
   s.expect('Server loaded',35)
   for u,si in [('zenith',185),('antumbra',1035),('eclipse',2035),('reign',2030),('toxopid',2028)]:
    line=s.cmd('js var t=UnitTypes.'+u+'; "RECIPE '+u+' "+java.util.Arrays.toString(t.getTotalRequirements())','RECIPE')
    assert int(re.search(r'silicon: (\d+)',line)[1])==si
    print(line.split('RECIPE ')[1])
  finally:s.close()

def audit(folder):
 rows=[]
 for name,make in [('combat',cases),('late',late),('budget',budget),('rematch',rematch)]:
  with (folder/('balance-'+name+'.csv')).open(encoding='utf8') as f:
   records=[dict(series=name,**r) for r in csv.DictReader(f)]
  assert Counter((r['layout'],r['army'],r['move'],int(r['seed']),r['team']) for r in records)==Counter(
   (*case,seed,team) for case in make() for seed in range(1,65 if name=='rematch' else 4) for team in ('red','yellow'))
  assert all(r['fallen'] in ('0','1') and 0<int(r['ticks'])<=1800 and 0<=int(r['alive'])<=int(r['sent']) for r in records)
  rows.extend(records)
 print('trials',len(rows))
 for team in ['yellow','red']:
  group=[r for r in rows if r['team']==team]
  print(team,sum(int(r['fallen']) for r in group),'/',len(group))
 pairs={}
 for r in rows:
  k=tuple(r[key] for key in ('series','layout','army','move','seed'))
  pairs.setdefault(k,[]).append(r['fallen'])
 print('different outcomes',sum(a!=b for a,b in pairs.values()),'/',len(pairs))
 with (folder/'balance-dev2.csv').open('w',encoding='utf8',newline='') as file:
  writer=csv.DictWriter(file,fieldnames=list(rows[0]),lineterminator='\n');writer.writeheader();writer.writerows(rows)
if __name__=='__main__':
 costs()
 audit(base/'build')
