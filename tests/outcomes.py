"""End-state symmetry, persistence and resumption of a match saved before adjudication."""
from fixture import *
def run(v):
 with tempfile.TemporaryDirectory(dir=base/'build',ignore_cleanup_errors=True) as tmp,(base/'build'/f'outcomes-{v}.log').open('w',encoding='utf8') as log:
  mods=Path(tmp)/'config/mods';mods.mkdir(parents=True);inject(mods,v)
  s=Process(tmp,log,'-Xmx2200m','-jar',stock/(v+'.jar'),'config port '+available_port())
  try:
   s.expect('Type campaign',45)
   for mode,command,expect in [('duel','simultaneous','平局'),('duel','destroy 0','红队'),('duel','destroy 1','黄队'),('siege','simultaneous','红队'),('siege','terminal','黄队')]:
    s.cmd('war start '+mode,'PvP ready '+mode)
    if command=='terminal':
     s.cmd('fixture destroy 1','FIXTURE destroyed');sleep(.5)
     assert '运行' in s.cmd('war status','PvP ')
    s.cmd('fixture '+command,'FIXTURE ');sleep(.65)
    def verify():
     line=s.cmd('war status','PvP ')
     print(v,mode,command,line,flush=True)
     assert expect in line and '暂停' in line and (('胜方' in line)==(expect!='平局')),line
    verify()
    s.cmd('war save','PvP saved');s.cmd('war stop','war resume');s.cmd('war resume','PvP ready');sleep(.4)
    verify();s.cmd('war stop','war resume')
    if mode=='duel' and command=='simultaneous':
     file=next((Path(tmp)/'config/campaign-pvp').rglob('match.properties'))
     raw=file.read_bytes()
     assert b'winner=2' in raw
     file.write_bytes(raw.replace(b'winner=2',b'winner=-1').replace(b'paused=true',b'paused=false'))
     s.cmd('war resume','PvP ready');sleep(.5);verify();s.cmd('war stop','war resume')
   assert not any('[E]' in line for line in s.lines)
  finally:s.close()
 print('PASS outcomes',v,flush=True)
if __name__=='__main__':
 for v in sys.argv[1:] or ['160.8']:run(v)
