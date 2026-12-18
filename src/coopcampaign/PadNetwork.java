package coopcampaign;

import arc.Events;
import arc.util.Time;
import mindustry.game.EventType.PlayerLeave;
import mindustry.gen.*;
import mindustry.type.*;
import java.util.*;
import static mindustry.Vars.*;

/** Share only vanilla export averages. Each engine still owns its LandingPadBuild instances,
 * importCooldownTimers, liquid, item output, landing RPC and per-item arbitration queue. */
final class PadNetwork{
    final CampaignServer server;
    private final View local=new View();
    private int cadence;
    static final String channel="coop-pad-1";
    private final Map<Player,Long> recent=new IdentityHashMap<>();
    PadNetwork(CampaignServer server){
        this.server=server;
        netServer.addPacketHandler(channel,this::inspect);
        Events.on(PlayerLeave.class,e->recent.remove(e.player));
    }
    private void inspect(Player p,String item){
        if(!server.running()||server.war.active||p==null||p.con==null||!p.con.hasConnected||!server.multi.present(p)||
            item==null||item.length()>96||content.item(item)==null)return;
        long now=Time.millis();
        if(now-recent.getOrDefault(p,0L)<250)return;
        recent.put(p,now);
        Sector to=server.multi.sector(p);
        if(Compat.legacyPads(to.planet))return;
        int sources=0;float perSecond=0;
        for(Sector s:to.planet.sectors){
            if(s==to||s.info.destination!=to)continue;
            float rate=outputs(s).getOrDefault(item,0f);
            if(rate>0){sources++;perSecond+=rate;}
        }
        Call.clientPacketReliable(p.con,channel,Parallel.key(to)+" "+item+" "+sources+" "+(int)(perSecond*60)+" "+
            (Permissions.can(p,"route")?redirectable(to,item).size():0));
    }

    // A separate instance lives in every class loader. Universe.runTurn() can replace or
    // clear a cache, so retain an independent snapshot and restore it on TurnEvent.
    static final class View{
        private float[] rates;
        void replace(Sector s,Map<String,Float> values){
            if(Compat.legacyPads(s.planet)){rates=null;return;}
            rates=new float[content.items().size];
            values.forEach((name,v)->{Item item=content.item(name);if(item!=null)rates[item.id]=v;});
            apply(s);
        }
        void apply(Sector s){if(rates!=null)Compat.imports(s,rates);}
    }
    static Map<String,Float> exports(Sector s){
        if(s.info.export.size==0)return Collections.emptyMap();
        Map<String,Float> result=new LinkedHashMap<>();
        s.info.export.each((item,stat)->{if(stat.mean>0&&Float.isFinite(stat.mean))result.put(item.name,stat.mean);});
        return Collections.unmodifiableMap(result);
    }
    Map<String,Float> outputs(Sector s){
        Room room=server.multi.rooms.get(s);
        if(room==null)return s.hasBase()?exports(s):Collections.emptyMap();
        if(room.failed||room.lost)return Collections.emptyMap();
        return room.exports==null?exports(s):room.exports;
    }
    Map<String,Float> inbound(Sector dest){
        Map<String,Float> rates=new LinkedHashMap<>();
        for(Sector s:dest.planet.sectors){
            if(s==dest||s.info.destination!=dest)continue;
            Map<String,Float> sample=outputs(s);
            float sum=0f;
            for(float v:sample.values())sum+=v;
            // Vanilla eachImport() applies the threshold per sector, not per item.
            if(sum>=0.01f)sample.forEach((key,v)->rates.merge(key,v,Float::sum));
        }
        return Collections.unmodifiableMap(rates);
    }
    void turn(){
        if(server.running()&&server.multi.enabled)local.apply(state.getSector());
    }
    void synchronize(boolean force){
        if(!server.multi.enabled||!server.running()||!force&&++cadence<12)return;
        cadence=0;
        Sector s=state.getSector();
        if(!Compat.legacyPads(s.planet))local.replace(s,inbound(s));
        for(Room r:server.multi.rooms.values()){
            if(r.failed||r.lost||Compat.legacyPads(r.sector.planet))continue;
            Map<String,Float> next=inbound(r.sector);
            if(force||!next.equals(r.imports)){
                r.imports=next;
                r.queue("imports",next);
            }
        }
    }
    List<Sector> redirectable(Sector to,String item){
        List<Sector> result=new ArrayList<>();
        for(Sector s:to.planet.sectors)if(s!=to&&s.info.destination!=to&&outputs(s).getOrDefault(item,0f)>0)result.add(s);
        return result;
    }
    String gather(Sector to,String item){
        if(to==null||!to.hasBase()||Compat.legacyPads(to.planet)||content.item(item)==null)return "降落台或物品不可用。";
        List<Sector> sources=redirectable(to,item);
        if(sources.isEmpty())return "没有可改线的出口基地。";
        List<Room> members=new ArrayList<>();
        for(Sector s:sources){Room r=server.multi.rooms.get(s);if(r!=null)members.add(r);}
        try(SectorBatch batch=new SectorBatch(members)){
            for(Sector s:sources){
                Room r=server.multi.rooms.get(s);
                if(r!=null)r.call("route",to.id);
                Sector old=s.info.destination;s.info.destination=to;s.saveInfo();
                if(old!=null)Compat.refresh(old);
            }
            Compat.refresh(to);synchronize(true);
            return "改线基地 "+sources.size()+" → "+CampaignServer.label(to)+(server.checkpointSafe(batch.members)?"":"（未保存）");
        }
    }
    String status(Sector to){
        if(Compat.legacyPads(to.planet))return "旧版发射台";
        Map<String,Float> values=inbound(to);
        StringBuilder lines=new StringBuilder("降落台 · ").append(CampaignServer.label(to)).append(" · 每分钟");
        if(values.isEmpty())return lines+" · 0";
        values.forEach((name,rate)->{
            int n=0;
            for(Sector s:to.planet.sectors)if(s!=to&&s.info.destination==to&&outputs(s).containsKey(name))n++;
            lines.append("\n").append(content.item(name).localizedName).append(" × ").append((int)(rate*60)).append(" · 来源 ").append(n);
        });
        return lines.toString();
    }
}
