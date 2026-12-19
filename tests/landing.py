"""Run deterministic site and settlement boundary checks on disposable worlds."""
from fixture import *
def run(v):
 with tempfile.TemporaryDirectory(dir=base/'build',ignore_cleanup_errors=True) as tmp,(base/'build'/f'sites-{v}.log').open('w',encoding='utf8') as log:
  mods=Path(tmp)/'config/mods';mods.mkdir(parents=True);inject(mods,v,'LandingTrial')
  s=Process(tmp,log,'-Xmx1800m','-jar',stock/(v+'.jar'),'config port '+available_port())
  try:
   s.expect('Type campaign',45)
   line=s.cmd('landingtest','SITES ')
   print(v,line,flush=True)
   assert 'misses=0 segmentSafe=true interceptAA=false tractorSafe=true lateShrink=false resurrect=false controls=passed' in line
   assert not any('[E]' in line for line in s.lines)
  finally:s.close()
if __name__=='__main__':
 for v in sys.argv[1:] or ['160.8']:run(v)
