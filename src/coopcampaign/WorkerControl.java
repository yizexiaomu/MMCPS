package coopcampaign;

import arc.Core;
import arc.util.*;
import mindustry.gen.*;
import mindustry.net.NetConnection;
import mindustry.type.Sector;
import java.io.*;
import java.util.*;
import static mindustry.Vars.*;

/** Commands, menus, and the live handoff all execute on the authoritative game thread. */
final class WorkerControl {
    static final String help="campprocess status | mode thread/process | heap 256..8192 | node <alias> | restart <planet> <id> | migrate <planet> <id> thread/process [alias]";
    static String status(CampaignServer g){
        WorkerPlan plan=WorkerPlan.current();
        StringBuilder b=new StringBuilder("新分区默认模式 · ").append(plan.process?"process":"thread")
            .append(" · ").append(plan.node).append(" · -Xmx").append(plan.heap).append("m");
        b.append("\n").append("可用节点 · ").append(String.join(", ",WorkerPlan.nodes));
        for(Room r:g.multi.monitor.rooms().values())
            b.append('\n').append(r.name).append(" · ").append(r.runtime()).append(r.failed?" · 故障":"");
        return b.toString();
    }
    static String run(CampaignServer g,Player p,String[] a)throws Exception{
        if(!Permissions.can(p,"process"))return Permissions.denied;
        if(a.length==0||a.length==1&&a[0].equals("status"))return status(g);
        if(a.length==2){
            String value=a[1];
            if(a[0].equals("mode")&&(value.equals("thread")||value.equals("process"))){
                Core.settings.put(WorkerPlan.prefix+"process",value.equals("process"));
            }else if(a[0].equals("heap")){
                int n=Strings.parseInt(value,-1);
                if(n<256||n>8192)return help;
                Core.settings.put(WorkerPlan.prefix+"heap",n);
            }else if(a[0].equals("node")&&WorkerPlan.nodes.contains(value)){
                Core.settings.put(WorkerPlan.prefix+"node",value);
            }else return help;
            Core.settings.forceSave();g.multi.revision++;
            return "已更新分区设置 · "+WorkerPlan.current().label()+" · -Xmx"+WorkerPlan.current().heap+"m";
        }
        boolean restart=a.length==3&&a[0].equals("restart");
        if(!restart && !((a.length==4||a.length==5)&&a[0].equals("migrate")))return help;
        Sector s=g.ops.sector(a[1],a[2]);
        Room r=g.multi.monitor.rooms().get(s);
        if(r==null)return "只能选择已开放的额外分区或对战区块。";
        if(r.failed||r.lost||g.multi.inFrame||g.war.active&&g.war.unresolved)return "目标区块暂不可用。";
        WorkerPlan defaults=WorkerPlan.current();
        boolean process=restart?r.plan.process:a[3].equals("process");
        if(!restart&&!process&&(!a[3].equals("thread")||a.length!=4))return help;
        String node=restart?r.plan.node:a.length==5?a[4]:defaults.node;
        if(!WorkerPlan.nodes.contains(node))return help;
        WorkerPlan plan=new WorkerPlan(process,defaults.heap,node);
        Log.info("MMCPS handoff @ -> @ by @",r.name,plan.label(),p==null?"console":p.plainName());
        return swap(g,r,plan);
    }

    // Keep the old instance frozen and its player tokens valid until the replacement has loaded
    // the committed snapshot AND prepared a complete world stream for every current visitor.
    private static String swap(CampaignServer g,Room old,WorkerPlan plan)throws Exception{
        Parallel hub=g.multi;War w=g.war;boolean battle=w.active;
        Sector s=old.sector;
        Room fresh=null;
        boolean published=false;
        old.hold();
        try{
            old.fence();old.observe();
            if(old.failed||old.lost)return "目标区块暂不可用。";
            if(battle)w.save(old);
            else if(!g.saveRoom(old))return "战役存档失败。";
            fresh=new Room(g,s,plan);
            if(battle){
                fresh.battle(w.worldFile(s),w.siege,w.seed,s==w.first,0,"shard",
                    String.join(",",w.tech.get(0)),String.join(",",w.tech.get(1)));
                if(fresh.mask!=w.mask(s))throw new IOException("Ownership changed during handoff");
                Map<String,String> raid=w.exp.runs.get(s);
                if(raid!=null)fresh.call("war-resume",w.exp.side(raid),new LinkedHashMap<>(raid));
            }else{
                fresh.start(new CampaignServer.Launch());
                if(old.imports!=null)fresh.call("imports",old.imports);
            }
            for(NetConnection c:old.clients.values()){
                if(c.player==null||c.kicked||!c.isConnected())throw new IOException("Player left during handoff");
                Player q=c.player;
                long id=++hub.seq;
                if(battle)fresh.call("join",id,c.address,c.uuid,c.usid,c.mobile,q.name,q.locale,q.color.rgba(),q.admin,w.side(q),Permissions.can(q,"build"),Lang.language(q));
                else fresh.call("join",id,c.address,c.uuid,c.usid,c.mobile,q.name,q.locale,q.color.rgba(),q.admin,Permissions.can(q,"build"),Lang.language(q));
                if(!fresh.prepared(id))throw new IOException("Missing handoff world stream");
                fresh.clients.put(id,c);
            }
            fresh.fence();
            fresh.target=old.target;fresh.background=old.background;fresh.wasOccupied=old.wasOccupied;
            fresh.fighting=old.fighting;fresh.tick=old.tick;fresh.wave=old.wave;fresh.paused=old.paused;
            fresh.exports=old.exports;
            hub.monitor.rooms().put(s,fresh);
            published=true;
            hub.revision++;hub.ratesDirty=true;
            hub.monitor.metrics.history.remove(s);
            for(Map.Entry<Long,NetConnection> binding:fresh.clients.entrySet()){
                NetConnection c=binding.getValue();
                hub.moved.put(c,new Parallel.Visit(fresh,binding.getKey()));
                g.menus.forget(c.player);hub.reset(c.player);
            }
            fresh.runAsync(battle?(w.paused?"1,1,admin":"1,0,admin"):
                hub.stopped.contains(s)?"1,1,admin":state.rules.tags.get("coop-clock-160"),battle?1f:CampaignClock.factor());
            fresh.emptySince=old.emptySince;
            for(NetConnection c:fresh.clients.values())Call.worldDataBegin(c);
            fresh.drain(hub);
            Log.info("MMCPS handoff complete @ -> @",fresh.name,fresh.runtime());
            return "区块热切换完成 · "+fresh.name+" · "+fresh.runtime();
        }catch(Exception ex){
            Log.err(ex);
            if(published){fresh.failed=true;return "目标区块暂不可用。";}
            if(fresh!=null)fresh.keep=true;
            if(old.failed)return "目标区块暂不可用。";
            return "热切换未完成，原区块保持不变。";
        }finally{
            if(published)old.close();
            else{
                old.release();
                if(fresh!=null)fresh.close();
            }
        }
    }
}