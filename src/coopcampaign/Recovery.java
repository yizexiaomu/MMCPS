package coopcampaign;

import arc.util.*;
import mindustry.gen.*;
import mindustry.net.*;
import mindustry.type.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import static mindustry.Vars.*;

/** Only the application thread swaps a room's identity. Late messages from an
 * abandoned executor can never reach a new player binding or transaction. */
final class Recovery{
    final Parallel hub;
    static final class Job{
        int attempts;
        boolean planned;
        long next,started;
        Room candidate;
        Future<Object> init;
        final Set<NetConnection> evacuated=Collections.newSetFromMap(new IdentityHashMap<>());
        void discard(){if(candidate!=null)candidate.quarantine();candidate=null;init=null;}
    }
    final Map<Sector,Job> jobs=new HashMap<>();
    final Map<Sector,Integer> restarts=new HashMap<>();
    final Map<Sector,Deque<Long>> recent=new HashMap<>();
    Recovery(Parallel h){hub=h;}
    void clear(){
        for(Job j:jobs.values())j.discard();
        jobs.clear();restarts.clear();recent.clear();
    }
    String retry(Sector s){
        Job j=jobs.get(s);
        if(j==null||j.init!=null)return "没有等待重试的区块。";
        j.next=0;j.attempts=0;recent.remove(s);
        return "正在恢复 "+Parallel.key(s);
    }
    void poll(Room old,boolean battle){poll(old,battle,false);}
    void reloadBackup(Room old){poll(old,false,true);}
    private void poll(Room old,boolean battle,boolean planned){
        Sector s=old.sector;
        War w=hub.game.war;
        long now=Time.millis();
        Job j=jobs.get(s);
        if(j==null){
            old.failed=true;
            old.quarantine();
            j=new Job();j.planned=planned;jobs.put(s,j);
            hub.revision++;hub.ratesDirty=true;
            if(!battle)hub.game.freight.rollback(s);
            for(NetConnection c:new ArrayList<>(old.clients.values())){
                hub.detach(c);
                if(c.player==null||!c.isConnected()||c.kicked)continue;
                hub.lastMove.remove(c);w.moves.remove(c);
                if(battle)j.evacuated.add(c);
                hub.reset(c.player);Call.worldDataBegin(c);netServer.sendWorldData(c.player);
            }
            if(!planned){
                hub.announce("区块已隔离 "+old.name+" · 正在恢复");
                Deque<Long> window=recent.computeIfAbsent(s,k->new ArrayDeque<>());
                while(!window.isEmpty()&&now-window.peekFirst()>=60000)window.removeFirst();
                if(window.size()>=3){
                    j.attempts=3;hub.announce("自动恢复失败 "+old.name+" · /campperf");
                }
            }
        }
        if(j.init==null&&(j.attempts>=3||now<j.next))return;
        try{
            if(j.init==null){
                j.attempts++;
                GroupSave storage=battle?w.saves:hub.game.saves;
                storage.recover();
                Path file=battle?w.worldFile(s):hub.game.file(s).file().toPath();
                storage.repair(file);
                if(!GroupSave.valid(file))throw new IOException("Missing committed map "+old.name);
                j.started=now;
                j.candidate=new Room(hub.game,s,old.plan);
                if(battle){
                    j.init=j.candidate.battleAsync(file,w.siege,w.seed,s==w.first,0,"shard",
                        String.join(",",w.tech.get(0)),String.join(",",w.tech.get(1)));
                }else{
                    s.loadInfo();
                    if(!s.info.hasCore)throw new IOException("Missing committed base "+old.name);
                    j.init=j.candidate.startAsync(new CampaignServer.Launch());
                }
                return;
            }
            if(!j.init.isDone()){
                if(now-j.started>35000)throw new TimeoutException("Sector restore");
                return;
            }
            j.init.get();
            Room fresh=j.candidate;
            if(battle){
                fresh.mask=(Integer)fresh.call("war-mask",0);
                Map<String,String> raid=w.exp.runs.get(s);
                if(raid!=null)fresh.call("war-resume",w.exp.side(raid),new LinkedHashMap<>(raid));
                for(int i=0;i<2;i++)fresh.call("war-tech",i,String.join(",",w.tech.get(i)));
                w.owners.put(s,fresh.mask);w.reconcile=true;
            }else{
                for(mindustry.content.TechTree.TechNode n:mindustry.content.TechTree.all)
                    if(n.content.unlocked())fresh.queue("unlock",n.content.name);
            }
            fresh.runAsync(battle||hub.stopped.contains(s)?"1,1,admin":state.rules.tags.get("coop-clock-160"),battle?1f:CampaignClock.factor());
            (battle?w.rooms:hub.rooms).put(s,fresh);
            jobs.remove(s);
            if(!j.planned){
                restarts.merge(s,1,Integer::sum);
                recent.computeIfAbsent(s,k->new ArrayDeque<>()).addLast(now);
            }
            hub.revision++;hub.ratesDirty=true;
            Log.info("Sector recovered @",old.name);
            hub.announce("区块已恢复 "+old.name);
            for(NetConnection c:j.evacuated){
                if(!c.isConnected()||c.kicked||c.player==null||hub.moved.containsKey(c))continue;
                w.moves.remove(c);
                if(c.player.isAdded())w.admit(c.player);
            }
        }catch(Exception ex){
            Log.err(ex);j.discard();j.next=now+1000L*j.attempts*j.attempts;
            if(j.attempts>=3)hub.announce("自动恢复失败 "+old.name+" · /campperf");
        }
    }
}
