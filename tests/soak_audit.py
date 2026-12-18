"""Recheck a completed soak from its saved samples and unedited server/client log."""
import json,re,sys
from pathlib import Path

def audit(folder,minimum=3600):
    path=Path(folder)
    lines=(path/'session.log').read_text(encoding='utf8').splitlines()
    samples=[json.loads(l) for l in (path/'samples.jsonl').read_text(encoding='utf8').splitlines()]
    timing=json.loads((path/'duration.json').read_text(encoding='utf8'))
    ids=[w[0] for w in samples[0]['worlds']]
    assert len(set(ids))==12 and len(ids)==12
    assert timing['sha256']==lines[0].split()[-1]
    assert set(timing['workers'])=={'campaign-serpulo '+str(i) for i in ids[1:]}
    assert timing['duration']==samples[-1]['elapsed']>=minimum
    assert timing['final']==samples[-1]['worlds']
    assert len(timing['saves'])>=minimum//300-1
    for record in samples:
        worlds=record['worlds']
        assert [w[0] for w in worlds]==ids
        assert all(w[2]==1 and w[3]>=1200 and w[4]>=400 and w[5]>=60 and w[6]==1 for w in worlds),record
    for old,new in zip(samples,samples[1:]):
        assert 0<new['elapsed']-old['elapsed']<60
        for a,b in zip(old['worlds'],new['worlds']):
            assert b[1]>a[1] and b[7]>=a[7] and b[8]>=a[8],(a,b)
    assert all(w[7]>0 and w[8]>0 for w in timing['final'])
    # Only the optional public-server browser fetch is unrelated to localhost play.
    browser=[l for l in lines if re.match(r'^Pilot\d+ \[E\] Failed to fetch community servers:',l)]
    bad=[l for l in lines if l not in browser and re.search(r'Exception|\[E\]|CHECK FAILED|Sector stopped:|OutOfMemoryError|\(timeout\)|Kicking connection|SCENARIO FAILED',l)]
    assert not bad,bad[:6]
    merge=lines.index('S > multi off home')
    assert not any('has disconnected.' in l for l in lines[:merge])
    for i,loc in enumerate(ids):
        inspected=[l for l in lines[:merge] if l.startswith('Pilot%d CHECK STATS '%i)]
        assert len(inspected)>=len(samples)+1
        assert all(('serpulo %d '%loc) in l and 'players=1 alive=true' in l and 'paused=false' in l for l in inspected)
        assert any(l.startswith('Pilot%d CHECK STATS serpulo 170 '%i) and 'players=12 alive=true' in l for l in lines[merge:])
    assert sum('Opened a server on port' in l for l in lines)==2
    line=next(l for l in reversed(lines) if 'SAMPLE ' in l)
    restored=[list(map(int,x.split(':'))) for x in line.split('SAMPLE ')[1].split()[:-1]]
    assert [x[0] for x in restored]==ids and all(x[3]>=1200 and x[5]>=60 for x in restored)
    first,last=samples[0],samples[-1]
    duration=last['elapsed']-first['elapsed']
    result=dict(sha256=timing['sha256'],start=first['wall'],end=last['wall'],elapsed=last['elapsed'],
        samples=len(samples),worlds=ids,workers=timing['workers'],saves=timing['saves'],
        minOccupied=min(w[4] for s in samples for w in s['worlds']),
        minUnits=min(w[5] for s in samples for w in s['worlds']),
        peakHeapMiB=max(s['heapMiB'] for s in samples),
        tickRates=[round((b[1]-a[1])/duration,3) for a,b in zip(first['worlds'],last['worlds'])],
        sentDelta=sum(b[7]-a[7] for a,b in zip(first['worlds'],last['worlds'])),
        landingsStartedDelta=sum(b[8]-a[8] for a,b in zip(first['worlds'],last['worlds'])),
        restored=restored,communityBrowserErrors=len(browser))
    pids=timing.get('pids',[])
    if pids:
        assert len(pids)==len(set(pids))==11
        snapshots=[i for i,l in enumerate(lines[:merge]) if l=='S > campprocess status']
        assert len(snapshots)==len(samples)+1
        totals=[]
        for i,sample in zip(snapshots[1:],samples):
            rows=[re.search(r'serpulo (\d+) · local · PID (\d+) · JVM (\d+)/',line) for line in lines[i+1:i+16]]
            values=[list(map(int,row.groups())) for row in rows if row]
            assert [v[0] for v in values]==ids[1:] and [v[1] for v in values]==pids
            totals.append(sum(v[2] for v in values)+sample['heapMiB'])
        result.update(workerCount=len(pids),peakCombinedSampledHeapMiB=max(totals))
    (path/'audit.json').write_text(json.dumps(result,indent=2),encoding='utf8')
    print('PASS',result)
if __name__=='__main__':
    import argparse
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('folder')
    parser.add_argument('--minimum',type=int,default=3600,help='Minimum measured seconds (default 3600)')
    args=parser.parse_args()
    if args.minimum<1:parser.error('Minimum duration must be positive.')
    audit(args.folder,args.minimum)
