"""Compare JVM field and method descriptors against each real server archive, including inherited members."""
from pathlib import Path
import functools,struct,zipfile,sys,re
from collections import defaultdict
base=Path(__file__).resolve().parents[1]
engines=base/'jars' if (base/'jars').exists() else base.parent/'universal/jars'
def cls(raw,refs=False):
 pos=8
 def u2():
  nonlocal pos
  n=int.from_bytes(raw[pos:pos+2],'big');pos+=2;return n
 cp=[None]*u2();i=1
 while i<len(cp):
  k=raw[pos];pos+=1
  if k==1:
   n=u2();cp[i]=raw[pos:pos+n].decode('utf8','replace');pos+=n
  elif k in (3,4):pos+=4
  elif k in (5,6):pos+=8;i+=1
  elif k in (7,8,16,19,20):cp[i]=(k,u2())
  elif k in (9,10,11,12,17,18):cp[i]=(k,u2(),u2())
  elif k==15:pos+=3
  else:raise ValueError(k)
  i+=1
 def cname(n):return cp[cp[n][1]] if n else None
 if refs:
  res=set()
  for entry in cp:
   if not isinstance(entry,tuple):continue
   if entry[0] in (9,10,11):
    owner=cname(entry[1]);_,n,t=cp[entry[2]]
    if owner.startswith(('arc/','mindustry/')):res.add((owner,cp[n],cp[t]))
   elif entry[0]==7 and cp[entry[1]].startswith(('arc/','mindustry/')):res.add((cp[entry[1]],'',''))
  return res
 pos+=4
 supers=[cname(u2())]+[cname(u2()) for _ in range(u2())]
 members=set()
 for _ in range(2):
  for i in range(u2()):
   flags=u2();n=cp[u2()];t=cp[u2()]
   if flags&1:members.add((n,t))
   for j in range(u2()):
    pos+=2;length=int.from_bytes(raw[pos:pos+4],'big');pos+=4+length
 return supers,members
def scan(v,refs):
 with zipfile.ZipFile(engines/(v+'.jar')) as jar:
  @functools.lru_cache(None)
  def names(key):
   if key==None or key.startswith('java/'):return set()
   if key+'.class' not in jar.NameToInfo:return set()
   supers,members=cls(jar.read(key+'.class'));members.add(('',''))
   for p in supers:members.update(names(p))
   return members
  return tuple(sorted((o,n,t) for o,n,t in refs if (n,t) not in names(o)))
if __name__=='__main__':
 sys.path.insert(0,str(base))
 from versions import bands,artifact
 refdata=None
 for floor,end in bands:
  with zipfile.ZipFile(base/'build'/artifact(floor)) as z:
   assert f'minGameVersion: {floor}\n' in z.read('mod.hjson').decode()
   data={n:z.read(n) for n in z.namelist() if n.endswith('.class')}
   assert refdata is None or data==refdata
   refdata=data
 with zipfile.ZipFile(base/'build'/artifact(140)) as z:
  refs=set().union(*(cls(z.read(n),True) for n in z.namelist() if n.endswith('.class')))
 print('Checking',len(refs),'class/member references')
 groups=defaultdict(list)
 for v in sys.argv[1:] or sorted([p.stem for p in (engines).glob('*.jar')],key=float):
  groups[scan(v,refs)].append(v)
 for issues,versions in groups.items():
  print('Versions:',', '.join(versions),'issues:',len(issues))
  for issue in issues:print(' ',*issue)
 if any(groups):sys.exit(1)

