"""Validate the DEX checksums and type table, plus the portable JVM classes."""
from pathlib import Path
import sys,struct,zipfile,hashlib,zlib
base=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(base))
from versions import bands,artifact
first=None
for floor,_ in bands:
 name=artifact(floor)
 with zipfile.ZipFile(base/'build'/name) as z:
  assert z.testzip() is None
  assert 'cooptech/TechClick.class' in z.namelist()
  assert b'main: cooptech.TechClick' in z.read('mod.hjson')
  dex=z.read('classes.dex')
  assert first is None or dex==first
  first=dex
  assert dex[:8]==b'dex\n035\x00'
  def num(i):return struct.unpack_from('<I',dex,i)[0]
  assert len(dex)==num(32) and num(36)==112
  assert hashlib.sha1(dex[32:]).digest()==dex[12:32]
  assert zlib.adler32(dex[12:])==num(8)
  def string(i):
   start=num(num(60)+4*i)
   while dex[start]&128:start+=1
   return dex[start+1:dex.index(0,start+1)].decode('utf8','replace')
  def desc(i):return string(num(num(68)+4*i))
  classes={desc(num(num(100)+32*i)) for i in range(num(96))}
  assert 'Lcooptech/TechClick;' in classes and 'Lcooptech/AtlasScreen;' in classes
  assert all(n.startswith(('Lcooptech/','Lcoopclock/')) for n in classes),classes
  print('PASS',name,len(classes),'types',len(dex),'bytes',hashlib.sha256(dex).hexdigest())
