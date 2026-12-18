from matrix import *
stock=base/'jars' if (base/'jars').exists() else base.parent/'universal/jars'
plugin=base/'build/MMCPS-Server-140-160.8.jar'
def smoke(v):
 with tempfile.TemporaryDirectory(dir=base/'build',ignore_cleanup_errors=True) as d,(base/'build'/('smoke-'+v+'.log')).open('w',encoding='utf8') as log:
  mods=Path(d)/'config/mods';mods.mkdir(parents=True);shutil.copy2(plugin,mods)
  print('TEST',v,hashlib.sha256(plugin.read_bytes()).hexdigest(),file=log,flush=True)
  s=Process(d,log,'-Xmx1800m','-jar',stock/(v+'.jar'),'config port '+available_port()+',campaign')
  try:
   s.expect('战役就绪')
   process=os.environ.get('MMCPS_TEST_PROCESS')=='1'
   if process:s.cmd('campprocess mode process','独立进程')
   s.cmd('multi on','并行模式已开启')
   s.send('multi open erekir')
   for _ in range(260):
    if any('已开放 erekir' in l or '操作失败' in l or 'Exception' in l or 'Error:' in l for l in s.lines):break
    time.sleep(.05)
   time.sleep(.7)
   s.send('multi list');time.sleep(.5)
   assert any('已开放 erekir' in l for l in s.lines)
   if process:s.cmd('campperf','PID ')
   s.cmd('multi off erekir','集合 erekir')
   s.cmd('campstatus','始发地')
   s.cmd('campaign serpulo','战役就绪')
   s.cmd('multi on','并行模式已开启')
   s.cmd('multi open erekir','已开放 erekir')
   s.cmd('multi off home','集合 serpulo')
   print('PASS',v,file=log,flush=True)
   print('PASS','process' if process else 'thread',v,flush=True)
  finally:s.close()
if __name__=='__main__':
 cases=sorted((p.stem for p in stock.glob('*.jar')),key=float) if 'all' in sys.argv[1:] else sys.argv[1:] or ['160.8']
 with cf.ThreadPoolExecutor(5) as pool:list(pool.map(smoke,cases))
