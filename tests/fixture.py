from play import *
import zipfile
def inject(mods,v,entry='Fixture'):
 with tempfile.TemporaryDirectory(dir=base/'build') as path:
  sp.run(['javac','-encoding','UTF-8','--release','8','-cp',os.pathsep.join(map(str,[stock/(v+'.jar'),servermod])),'-d',path,str(base/('tests/'+entry+'.java'))],check=True)
  with zipfile.ZipFile(servermod) as src,zipfile.ZipFile(mods/servermod.name,'w') as dst:
   for name in src.namelist():
    data=src.read(name)
    if name=='plugin.hjson':data=data.replace(b'coopcampaign.CampaignPlugin',('coopcampaign.'+entry).encode())
    dst.writestr(name,data)
   for p in Path(path).rglob('*.class'):dst.write(p,p.relative_to(path).as_posix())
