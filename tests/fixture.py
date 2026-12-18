from play import *
import zipfile
def inject(mods,v,entry='Fixture'):
 with tempfile.TemporaryDirectory(dir=base/'build') as path:
  sources=[str(base/('tests/'+entry+'.java'))]
  # A special test-only worker entry point lets Scenario drive a child without adding
  # reflection, arbitrary commands or test hooks to the production wire protocol.
  if (entry=='Scenario' and ('process' in sys.argv[1:] or os.environ.get('MMCPS_TEST_PROCESS')=='1')) or (entry=='Fixture' and os.environ.get('MMCPS_TEST_PROCESS')=='1'):
   worker=Path(path)/'WorkerMain.java'
   text=(base/'src/coopcampaign/WorkerMain.java').read_text('utf8')
   assert 'result=lane.apply(request);' in text
   body='result=op.equals("test-local")?Scenario.local((String)request[1]):lane.apply(request);' if entry=='Scenario' else """
                if(op.equals("test-army"))result=Fixture.army((String)request[1],(Integer)request[2]);
                else if(op.equals("test-destroy")){Fixture.destroy((Integer)request[1]);result=null;}
                else if(op.equals("test-launch")){Fixture.launch((Integer)request[1]);result=null;}
                else result=lane.apply(request);
   """
   worker.write_text(text.replace('result=lane.apply(request);',body),'utf8')
   sources.append(str(worker))
  sp.run(['javac','-encoding','UTF-8','--release','8','-cp',os.pathsep.join(map(str,[stock/(v+'.jar'),servermod])),'-d',path,*sources],check=True)
  with zipfile.ZipFile(servermod) as src,zipfile.ZipFile(mods/servermod.name,'w') as dst:
   for name in src.namelist():
    if (Path(path)/name).is_file():continue
    data=src.read(name)
    if name=='plugin.hjson':data=data.replace(b'coopcampaign.CampaignPlugin',('coopcampaign.'+entry).encode())
    dst.writestr(name,data)
   for p in Path(path).rglob('*.class'):dst.write(p,p.relative_to(path).as_posix())
