"""Isolated stock-engine skirmishes. Run with 'smoke' or the number of seeds."""
from fixture import *
import csv, concurrent.futures as cf
def cases():
 for a in ('flare:12','zenith:24','dagger:48','mace:24','fortress:16','scepter:8','reign:4','toxopid:4','eclipse:1'):
  yield 'bare',a,'front'
 for layout in ('aa','salvo','heavy','ring','ringpatrol','cut','empty','bunker'):
  for army in ('flare:48','zenith:24','zenith:64','eclipse:4','fortress:16','reign:4'):
   yield layout,army,'front'
 for layout in ('heavy','ring','ringpatrol'):
  for army in ('zenith:24','zenith:64','eclipse:4'):
   for move in ('side','rear','split','waves'):
    yield layout,army,move
 for army in ('horizon:48','antumbra:8','antumbra:16','eclipse:1','eclipse:2','eclipse:8','zenith:96','dagger:96','mace:48','scepter:8','toxopid:4','reign:2+zenith:24','zenith:24+eclipse:2'):
  yield 'heavy',army,'front'
def late():
 for layout in ('spectre','spectreCold','mixed','burst','ration'):
  for army in ('zenith:24','zenith:64','zenith:96','antumbra:8','eclipse:1','eclipse:4','eclipse:8','reign:4','toxopid:4'):
   yield layout,army,'front'
  for move in ('rear','split','waves'):yield layout,'eclipse:4',move
def budget():
 # Same silicon input per wave, not equal total cost. 11 * 185 = 2035.
 for layout in ('aa','salvo','heavy','ring','ringpatrol','bunker','spectre','spectreCold','mixed','burst'):
  for army in ('zenith:44','zenith:88','eclipse:4','eclipse:8'):
   yield layout,army,'front'
def rematch():
 yield 'ring','fortress:16','front'
def run():
 smoke='smoke' in sys.argv
 series=next((name for name in ('rematch','budget','late') if name in sys.argv),'combat')
 jobs=list({'combat':cases,'budget':budget,'late':late,'rematch':rematch}[series]())
 if smoke:jobs=jobs[:9]+[('heavy','zenith:64','split'),('ringpatrol','eclipse:4','waves')]
 seeds=1 if smoke else int(sys.argv[1] if len(sys.argv)>1 else 3)
 tasks=[(*case,seed,team) for seed in range(1,seeds+1) for case in jobs for team in (('yellow',) if smoke else ('yellow','red'))]
 workers=3 if smoke else 5
 name='balance-smoke' if smoke else 'balance-'+series
 with tempfile.TemporaryDirectory(dir=base/'build') as source:
  inject(Path(source),'160.8','BalanceArena')
  def work(i):
   records=[]
   with tempfile.TemporaryDirectory(dir=base/'build',ignore_cleanup_errors=True) as tmp,(base/'build'/f'{name}-{i}.log').open('w',encoding='utf8') as log:
    shutil.copytree(source,Path(tmp)/'config/mods')
    s=Process(tmp,log,'-Xmx2200m','-XX:ActiveProcessorCount=4','-jar',stock/'160.8.jar','config port '+available_port())
    try:
     s.expect('Type campaign',45)
     for layout,army,move,seed,team in tasks[i::workers]:
      s.send(f'arena {layout} {army} {move} {seed} {team}')
      line=s.expect('ARENA ',100)
      row={k:int(v) for k,v in re.findall(r'(\w+)=(\d+)',line)}
      assert row.get('fallen') in (0,1) and row['ticks']>0 and row['sent']>0,(layout,army,move,line)
      planned=sum(int(a.split(':')[1]) for a in army.split('+'))
      assert row['sent']==planned or move=='waves' and row['fallen']
      records.append(dict(layout=layout,army=army,move=move,seed=seed,team=team,**row))
      if smoke:print(records[-1],flush=True)
      elif len(records)%20==0:print('worker',i,len(records),flush=True)
     assert not any('[E]' in l for l in s.lines)
    finally:s.close()
   return records
  with cf.ThreadPoolExecutor(workers) as pool:records=sum(pool.map(work,range(workers)),[])
  assert len(records)==len(tasks)
  records.sort(key=lambda r:(r['layout'],r['army'],r['move'],r['seed'],r['team']))
  with (base/'build'/(name+'.csv')).open('w',encoding='utf8',newline='') as file:
   writer=csv.DictWriter(file,fieldnames=list(records[0]),lineterminator='\n');writer.writeheader();writer.writerows(records)
  print('COMPLETE',len(records))
if __name__=='__main__':run()
