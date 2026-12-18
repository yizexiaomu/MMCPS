"""Stock headless terrain tests. Temporary plugin and save files only."""
from fixture import *
def run(v,count):
 with tempfile.TemporaryDirectory(dir=base/'build',ignore_cleanup_errors=True) as tmp,(base/'build'/('terrain-'+v+'.log')).open('w',encoding='utf8') as log:
  mods=Path(tmp)/'config/mods';mods.mkdir(parents=True);inject(mods,v,'TerrainCheck')
  print('TEST',v,hashlib.sha256(servermod.read_bytes()).hexdigest(),file=log)
  s=Process(tmp,log,'-Xmx2200m','-jar',stock/(v+'.jar'),'config port '+available_port())
  try:
   s.expect('TERRAIN READY',35);s.send('terrain '+str(count))
   result=s.expect('TERRAIN PASS',max(90,count*3))
   assert sum('SYNTHETIC OK' in l for l in s.lines)==12
   assert not any('[E]' in l for l in s.lines)
   print(v,result,flush=True)
  finally:s.close()
if __name__=='__main__':run(sys.argv[1],int(sys.argv[2]) if len(sys.argv)>2 else 20)
