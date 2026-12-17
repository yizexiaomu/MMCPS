"""The loader floors change across releases. Every package uses the same class files."""
bands=((140,146),(147,153),(154,160.8))
def artifact(v):
 major=int(str(v).split('.')[0])
 for floor,end in bands:
  if floor<=major<=int(end):return f'TechClick-MobilePC-{floor}-{end}.jar'
 raise ValueError('Unsupported target '+str(v))
