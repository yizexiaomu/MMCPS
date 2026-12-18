"""Faults and partial writes only in a disposable campaign directory."""
from fixture import *
def run(v='160.8'):
 with tempfile.TemporaryDirectory(dir=base/'build',ignore_cleanup_errors=True) as tmp,(base/'build'/('recovery-'+v+'.log')).open('w',encoding='utf8') as log:
  root=Path(tmp)/'config';mods=root/'mods';mods.mkdir(parents=True);inject(mods,v)
  path=root/'campaign';port=available_port()
  def start():
   p=Process(tmp,log,'-Xmx2600m','-jar',stock/(v+'.jar'),'config port '+port+',campaign')
   p.expect('战役就绪',35)
   return p
  s=start()
  try:
   s.cmd('multi on','并行模式已开启');s.cmd('multi open erekir','已开放 erekir')
   s.cmd('js Vars.state.rules.defaultTeam.items().set(Items.copper,3500)','undefined')
   s.cmd('js Vars.state.rules.defaultTeam.items().set(Items.lead,1500)','undefined')
   for n in ['conveyor','junction','router']:s.cmd('research '+n,'已解锁')
   s.cmd('js Call.sectorCapture()','undefined');sleep(.7)
   s.cmd('multi open serpulo frozenForest','已开放 serpulo')
   s.cmd('campsave','Campaign saved')
   s.cmd('fixture rootfault','INJECTED root');s.expect('Primary sector recovered')
   s.cmd('multi list','并行区块 3/')
   sector=path/'erekir-10.msav'
   primary=next(p for p in path.glob('serpulo-*.msav') if 'backup' not in p.name and p.stem.split('-')[-1] in ('15','170'))
   unchanged=primary.stat().st_mtime_ns
   s.cmd('campperf save erekir 10','已保存分区')
   assert primary.stat().st_mtime_ns==unchanged
   before=sector.read_bytes()
   sector.write_bytes(b'injected damage')
   s.cmd('fixture fault erekir 10','INJECTED')
   s.expect('Recovered sector replica');s.expect('Sector recovered erekir 10')
   assert sector.read_bytes()==before
   s.cmd('multi list','并行区块 3/');s.expect('冰冻森林');s.cmd('campsave','Campaign saved')
   # Make the pre-commit recovery scan fail. An unpaid unlock or a second charge
   # on retry must never survive the failed transaction.
   ready=path/'.ready';ready.mkdir();(ready/'bad').write_text('test','utf8')
   cash='js "CASH "+Vars.state.rules.defaultTeam.items().get(Items.copper)'
   initial=s.cmd(cash,'CASH ').split('CASH ')[-1]
   s.cmd('research mechanical-drill','已取消本次投入')
   assert s.cmd(cash,'CASH ').split('CASH ')[-1]==initial
   (ready/'bad').unlink();ready.rmdir()
   s.cmd('fixture delayworld erekir 10','INJECTED')
   t=time.monotonic();s.cmd('research mechanical-drill','已解锁')
   assert time.monotonic()-t<2,'unrelated planet blocked research'
   paid=s.cmd(cash,'CASH ').split('CASH ')[-1]
   s.cmd('research mechanical-drill','没有重复扣料')
   assert int(paid)<int(initial) and paid==s.cmd(cash,'CASH ').split('CASH ')[-1]
   sleep(3.4)
   s.cmd('fixture hang erekir 10','INJECTED')
   s.expect('Sector recovered erekir 10',24)
   s.cmd('multi off home','集合 serpulo');s.close()
   # Interrupted install after publishing .ready. Replay must put back EXACTLY that file.
   replica=sector.read_bytes()
   ready=path/'.ready';ready.mkdir();shutil.copy2(sector,ready/sector.name)
   sector.write_bytes(b'torn write')
   s=start()
   assert sector.read_bytes()==replica and not ready.exists()
   s.cmd('multi on','并行模式已开启');s.cmd('multi open erekir','已开放 erekir')
   s.cmd('multi off home','集合 serpulo')
   s.cmd('war start siege','PvP ready siege');s.cmd('war save','PvP saved')
   s.cmd('fixture fault first','INJECTED');s.expect('Sector recovered serpulo')
   s.cmd('war status','交火');s.cmd('war inspect','mask=3');s.cmd('war stop','war resume')
   print('PASS recovery',v,flush=True)
  finally:s.close()
if __name__=='__main__':run(*sys.argv[1:])
