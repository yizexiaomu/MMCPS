"""Test independent content IDs, dependency order and repeated initialization.
Optional third-party archives are supplied locally, never bundled or published."""
from play import *
import zipfile
def populate(folder,v):
 with zipfile.ZipFile(folder/'data.zip','w') as z:
  z.writestr('mod.json','{"name":"sample-data","version":"1","minGameVersion":"140"}')
  z.writestr('content/items/testore.json','{"color":"ffcc00","cost":1}')
  z.writestr('content/blocks/samplewall.json','{"type":"Wall","size":1,"health":155,"requirements":["testore/1"],"category":"defense"}')
 with zipfile.ZipFile(folder/'lang.zip','w') as z:
  z.writestr('mod.json','{"name":"sample-script","version":"1","minGameVersion":"140","dependencies":["sample-data"]}')
  z.writestr('scripts/main.js','new Item("testjs"); Events.on(ServerLoadEvent, e=>Log.info("SCRIPT_READY"));')
 with tempfile.TemporaryDirectory(dir=base/'build') as build:
  p=Path(build)/'Sample.java'
  p.write_text("""package sample;
import mindustry.mod.Mod;
import mindustry.type.Item;
import arc.util.Log;
public class Sample extends Mod{
 public void loadContent(){new Item("testjava");}
 public void init(){Log.info("JAVA_READY");}
}""",encoding='utf8')
  sp.run(['javac','-proc:none','--release','8','-cp',str(stock/(v+'.jar')),'-d',build,str(p)],check=True)
  with zipfile.ZipFile(folder/'java.jar','w') as z:
   z.writestr('mod.json','{"name":"sample-java","main":"sample.Sample","version":"1","minGameVersion":"140","java":true}')
   z.write(p.parent/'sample/Sample.class','sample/Sample.class')
def run(v='160.8',*archives):
 name='external-'+hashlib.sha256(str(archives).encode()).hexdigest()[:8] if archives else 'synthetic'
 with tempfile.TemporaryDirectory(dir=base/'build',ignore_cleanup_errors=True) as tmp,(base/'build'/('mods-'+name+'-'+v+'.log')).open('w',encoding='utf8') as log:
  mods=Path(tmp)/'config/mods';mods.mkdir(parents=True);shutil.copy2(servermod,mods)
  if archives:
   for a in archives:shutil.copy2(a,mods)
  else:populate(mods,v)
  s=Process(tmp,log,'-Xmx4500m','-jar',stock/(v+'.jar'),'config port '+available_port()+',campaign')
  try:
   s.expect('战役就绪',45)
   process=os.environ.get('MMCPS_TEST_PROCESS')=='1'
   if process:s.cmd('campprocess mode process','独立进程')
   s.cmd('js Vars.content.planets().toString()','serpulo')
   s.cmd('js Vars.state.rules.tags.get("coop-atlas-planets")','serpulo')
   if not archives:
    for n in ['sample-data-testore','sample-script-testjs','sample-java-testjava']:s.cmd('js Vars.content.item("'+n+'").name',n)
   if archives and any("3.4.6.6" in str(f) for f in archives):
    s.cmd('multi on','并行模式已开启')
    s.cmd('multi open 泰伯利亚','请先在科技树解锁该区块')
    s.cmd('js Vars.content.planets().peek().getStartSector().preset.unlock()','undefined')
    s.cmd('multi open 泰伯利亚','已开放 饱和火力-泰伯利亚')
    s.cmd('campperf save 泰伯利亚 1','已保存分区')
    s.cmd('multi off home','集合 serpulo')
   for _ in range(2):
    s.cmd('multi on','并行模式已开启');s.cmd('multi open erekir','已开放 erekir')
    if process:
     s.cmd('campprocess status','新分区默认模式');s.expect('erekir 10 · local · PID')
     if not archives:
      child=next((Path(tmp)/'config/campaign-workers').glob('erekir-*/worker.log')).read_text('utf8',errors='replace')
      assert 'JAVA_READY' in child and 'SCRIPT_READY' in child,child
    s.cmd('campperf save erekir 10','已保存分区');s.cmd('multi off home','集合 serpulo')
   s.cmd('war start siege','PvP ready siege')
   s.cmd('war stop','war resume')
   if not archives:
    for k in ['JAVA_READY','SCRIPT_READY']:assert sum(k in l for l in s.lines)>=(1 if process else 4),k
   assert not any('[E]' in l for l in s.lines),[l for l in s.lines if '[E]' in l][:5]
   print('PASS',name,v,flush=True)
  finally:s.close()
if __name__=='__main__':run(*sys.argv[1:])
