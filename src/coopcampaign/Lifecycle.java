package coopcampaign;

import arc.Core;
import arc.util.*;
import mindustry.type.*;
import java.util.*;
import static mindustry.Vars.*;

/** Only the coordinator decides which worlds are resident. Never keep a loader in the sleep list. */
final class Lifecycle{
    final Parallel h;
    final Set<Sector> sleeping=new LinkedHashSet<>();
    private final Map<Sector,Integer> pins=new LinkedHashMap<>();
    int timeout=setting("idle",300),grace=setting("combat",120);
    boolean adaptive=setting("adaptive",1)!=0;
    long next,rootLeft;
    int budget=60,healthy;
    boolean rootBusy;
    Lifecycle(Parallel hub){
        h=hub;
        for(Planet p:CampaignServer.planets)for(Sector s:p.sectors){
            int value=setting("pin-"+p.name+"-"+s.id,0);
            if(value>0)pins.put(s,Math.min(60,value));
        }
    }
    static int setting(String key,int fallback){return Core.settings.getInt("coop-life-"+key,fallback);}
    void store(String key,int value){
        Core.settings.put("coop-life-"+key,value);Core.settings.forceSave();h.revision++;
    }
    int pin(Sector s){return pins.getOrDefault(s,0);}
    boolean rootRuns(){
        return h.enabled&&(pin(state.getSector())>0||rootBusy&&Time.millis()<rootLeft+1000L*grace);
    }
    void start(){
        clear();
        for(Sector s:pins.keySet())if(s!=state.getSector()&&s.hasBase())sleeping.add(s);
        for(Sector s:new ArrayList<>(sleeping)){
            if(h.rooms.size()+1>=h.max)break;
            String result=wake(s);Log.info("@",result);
        }
    }
    void clear(){sleeping.clear();budget=60;next=rootLeft=0;healthy=0;rootBusy=false;}
    boolean allowed(Sector s){return h.live(s)||sleeping.contains(s)&&s.hasBase();}
    String status(){
        StringBuilder b=new StringBuilder("区块调度 · idle ").append(timeout).append(" s · combat ").append(grace)
            .append(" s · adaptive ").append(adaptive?"on":"off").append(" · ").append(budget).append(" TPS");
        if(h.enabled)for(Sector s:h.list()){
            Room r=h.rooms.get(s);
            b.append('\n').append(Parallel.key(s)).append(" · ").append(h.health(s)).append(pin(s)>0?" · 常驻 "+pin(s):"")
                .append(" · ").append(r==null?60:r.target).append(" TPS");
        }
        for(Sector s:sleeping)b.append("\n休眠 ").append(Parallel.key(s));
        return b.toString();
    }
    boolean inCombatGrace(Room r,long now){
        return r.clients.isEmpty()&&r.wasOccupied&&r.fighting&&now-r.emptySince<grace*1000L;
    }
    boolean eligible(Room r){
        return !r.failed&&!r.lost&&r.clients.isEmpty()&&pin(r.sector)==0&&r.sector!=h.home()
            &&!h.stopped.contains(r.sector)&&!r.background&&!inCombatGrace(r,Time.millis());
    }
    String sleep(Room r){
        if(r==null||!eligible(r))return "仅可休眠无人、非常驻且未手动暂停的普通分区。";
        if(!h.game.saveRoom(r))return "战役存档失败。";
        Sector s=r.sector;
        h.rooms.remove(s);sleeping.add(s);h.revision++;h.ratesDirty=true;
        r.close();Compat.refresh(s);
        Log.info("Sector asleep @",r.name);
        return "已休眠 "+r.name;
    }
    String wake(Sector s){
        if(!h.enabled||!sleeping.contains(s)||!s.hasBase())return "没有可唤醒的分区。";
        try{
            if(h.rooms.size()+1>=h.max){
                Room victim=null;
                for(Room r:h.rooms.values())if(eligible(r)&&(victim==null||r.emptySince<victim.emptySince))victim=r;
                if(victim!=null)sleep(victim);
            }
            if(h.rooms.size()+1>=h.max)return "没有空闲区块名额。";
            return h.open(s);
        }catch(Exception e){Log.err(e);return "区块唤醒失败。";}
    }
    String command(String[] a){
        if(a.length==0||a[0].equals("list"))return status();
        if(a.length==2){
            int t=Strings.parseInt(a[1],-1);
            if(a[0].equals("idle")&&(t==0||t>=5&&t<=86400)){timeout=t;store("idle",t);}
            else if(a[0].equals("combat")&&t>=0&&t<=3600){grace=t;store("combat",t);}
            else if(a[0].equals("adaptive")&&Arrays.asList("on","off").contains(a[1])){
                adaptive=a[1].equals("on");store("adaptive",adaptive?1:0);budget=60;
            }else return "idle 0 | 5..86400 · combat 0..3600 · adaptive on | off";
            next=0;return status();
        }
        if(a.length>=3&&a.length<=4){
            Sector s=h.game.ops.sector(a[1],a[2]);
            if(s==null)return "找不到目标区块。";
            if(a[0].equals("unpin")||a[0].equals("pin")){
                int rate=a[0].equals("unpin")?0:a.length==4?Strings.parseInt(a[3],-1):60;
                if(rate<0||rate>60||rate==0&&a[0].equals("pin")||s==state.getSector()&&rate>0&&rate!=60)return "常驻分区可选 1–60 TPS，原始托管区固定 60 TPS。";
                if(rate!=0){
                    if(!h.enabled||!allowed(s))return "目标分区未开放。";
                    if(sleeping.contains(s)){String result=wake(s);if(!h.live(s))return result;}
                    pins.put(s,rate);
                }else pins.remove(s);
                store("pin-"+s.planet.name+"-"+s.id,rate);next=0;
                return (rate==0?"已取消常驻 ":"已常驻 "+rate+" TPS · ")+Parallel.key(s);
            }
            if(a[0].equals("sleep"))return sleep(h.rooms.get(s));
            if(a[0].equals("wake"))return wake(s);
        }
        return "camplife list | idle | combat | adaptive | pin/unpin/sleep/wake <planet> <id> [TPS]";
    }
    void update(long now){
        if(!h.enabled||now<next)return;
        next=now+500;
        boolean busy=h.monitor.primary.load>0.82;
        for(Room r:h.rooms.values())if(!r.failed&&(r.load>0.82||r.link!=null&&r.link.used>r.link.limit*.86))busy=true;
        Runtime vm=Runtime.getRuntime();
        busy|=(vm.totalMemory()-vm.freeMemory())>vm.maxMemory()*.86;
        if(!adaptive)budget=60;
        else if(busy){healthy=0;budget=Math.max(10,budget-10);}
        else if(++healthy>=8){budget=Math.min(60,budget+5);healthy=0;}
        if(!mindustry.gen.Groups.player.isEmpty()){
            rootLeft=now;rootBusy=state.rules.attackMode||state.rules.waves;
        }
        if(!state.rules.attackMode&&!state.rules.waves)rootBusy=false;
        Room retire=null;
        for(Room r:h.rooms.values()){
            if(r.failed||r.lost)continue;
            boolean occupied=!r.clients.isEmpty();
            if(occupied){r.wasOccupied=true;r.emptySince=now;}
            boolean combat=inCombatGrace(r,now);
            int rate=pin(r.sector);
            r.background=!occupied&&(rate>0||combat);
            r.target=occupied||combat?60:rate>0?Math.min(rate,budget):10;
            if(retire==null&&timeout>0&&now-r.emptySince>=timeout*1000L&&eligible(r))retire=r;
        }
        if(retire!=null){
            retire.emptySince=now;
            sleep(retire);
        }
    }
}
