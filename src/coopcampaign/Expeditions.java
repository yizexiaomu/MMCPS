package coopcampaign;

import arc.util.*;
import mindustry.content.Planets;
import mindustry.game.Schematic;
import mindustry.gen.Player;
import mindustry.type.*;
import mindustry.world.Block;
import java.util.*;
import static mindustry.Vars.*;

/** Coordinator-side ledger. A pending order, both maps and each cooldown share one checkpoint. */
final class Expeditions{
    final War w;
    final Transit transit;
    static final String pointTable="兵力点数表 · T1 ×1 · T2 ×2 · T3 ×4 · T4 ×12 · T5 ×32 · 先遣机 ×1";
    final Map<Sector,Map<String,String>> runs=new LinkedHashMap<>();
    final Map<String,Long> scouting=new HashMap<>();
    long ticks;
    static final Map<String,List<String>> options=new LinkedHashMap<>();
    static final Map<String,String> names=new LinkedHashMap<>();
    static void setting(String k,String label,String values){
        names.put(k,label);options.put(k,Arrays.asList(values.split(" ")));
    }
    static{
        setting("mode","登陆方式","auto direct assault");
        setting("troops","携带部队","on off");
        setting("kits","预制阵地","on off");
        setting("supply","后方增援","on off");
        setting("hold","连续控制秒数","20 5 10 30 45 60");
        setting("interval","增援间隔秒数","90 30 60 120 180 300");
        setting("timeout","强攻时限秒数","300 60 120 180 600 900");
        setting("retry","重试冷却秒数","180 30 60 120 300 600");
        setting("size","每批兵力上限","core 4 8 12 16 24 32");
        setting("attacksize","双队强攻每批上限","inherit 32 64 128 256 512 unlimited");
        setting("joint","多区联合强攻","on off");
        setting("points","每批兵力点数","off 32 64 128 256 512 1024");
        setting("firstcd","首波增援冷却","off on");
        setting("travel","跨区运输秒数","off 5 10 15 30 60 120");
        setting("warning","进攻预警秒数","off 5 10 15 30 60 120");
    }
    Expeditions(War w){this.w=w;transit=new Transit(this);}
    String setting(String k){return w.get("exp-"+k,options.get(k).get(0));}
    boolean on(String k){return "on".equals(setting(k));}
    int seconds(String k){return Integer.parseInt(setting(k));}
    int optional(String k){return setting(k).equals("off")?0:seconds(k);}
    int budget(Sector target,int team){
        return allowed(target,team)?Integer.parseInt(runs.get(target).getOrDefault("budget","0")):optional("points");
    }
    static int customMax(String key){
        if(key.equals("travel")||key.equals("warning"))return 3600;
        return key.equals("attacksize")||key.equals("points")?Integer.MAX_VALUE:0;
    }
    String settings(String[] a,boolean admin){
        if(a.length>1){
            if(!admin)return "仅管理员可以修改对战设置。";
            if(a.length!=3||!options.containsKey(a[1]))return "/war exp "+options;
            int n=positive(a[2]);
            if(!options.get(a[1]).contains(a[2])&&!(n>0&&n<=customMax(a[1])))
                return "/war exp "+a[1]+" "+options.get(a[1])+(customMax(a[1])>0?" | 1–"+customMax(a[1]):"");
            if(a[1].equals("hold")&&Integer.parseInt(a[2])>=seconds("timeout")||a[1].equals("timeout")&&Integer.parseInt(a[2])<=seconds("hold"))return "控制时间必须小于强攻时限。";
            if(a[1].equals("mode")&&a[2].equals("assault")&&!on("troops")||
                a[1].equals("troops")&&a[2].equals("off")&&setting("mode").equals("assault"))return "强攻需要开启携带部队。";
            w.put("exp-"+a[1],a[2]);
        }
        List<String> out=new ArrayList<>();for(String k:options.keySet())out.add(names.get(k)+" "+setting(k));
        return String.join(" · ",out);
    }
    int limit(int size){return setting("size").equals("core")?size<=3?8:size==4?16:24:seconds("size");}
    static int positive(String text){
        if(!text.matches("[1-9][0-9]{0,9}"))return -1;
        try{return Integer.parseInt(text);}catch(NumberFormatException ex){return -1;}
    }
    // Zero is an order policy only. It is never added to the engine's unit cap.
    int assaultLimit(int fallback){
        String s=setting("attacksize");
        return w.siege||s.equals("inherit")?fallback:s.equals("unlimited")?0:Integer.parseInt(s);
    }
    boolean front(Sector s,int side){return !w.siege&&allowed(s,side)&&on("joint")&&on("supply")&&on("troops");}
    void reset(){runs.clear();ticks=0;scouting.clear();transit.clear();}
    Sector source(Map<String,String> v){return Planets.serpulo.sectors.get(Integer.parseInt(v.get("from")));}
    int side(Map<String,String> v){return Integer.parseInt(v.get("side"));}
    boolean allowed(Sector s,int i){return runs.containsKey(s)&&side(runs.get(s))==i;}
    boolean pinned(Sector s){
        if(runs.containsKey(s)||transit.pinned(s))return true;
        for(Map<String,String> v:runs.values())if(source(v)==s)return true;
        return false;
    }
    String cooldown(Sector s,int i,boolean supply){return (supply?"supply.":"retry.")+s.id+"."+i;}
    void stamp(Sector s,int i,boolean supply){
        w.data.setProperty(cooldown(s,i,supply),""+(ticks+60L*seconds(supply?"interval":"retry")));
    }
    int remaining(Sector s,int i,boolean supply){
        long end=Long.parseLong(w.data.getProperty(cooldown(s,i,supply),"0"));
        return (int)Math.max(0,(end-ticks+59)/60);
    }
    void checkpoint(Collection<Room> selected){
        transit.checkpoint();
        w.data.setProperty("exp-clock",""+ticks);
        w.data.keySet().removeIf(k->k.toString().startsWith("raid."));
        runs.forEach((s,v)->{
            Map<String,String> copy=selected.contains(w.rooms.get(s))?
                (Map<String,String>)w.rooms.get(s).call("war-snapshot",side(v)):new LinkedHashMap<>(v);
            // The executor owns the escrow after launch (e.g. it may have returned the prefab).
            // Publish exactly the same remainder to live settlement and to the checkpoint.
            v.clear();v.putAll(copy);
            copy.forEach((name,val)->w.data.setProperty("raid."+s.id+"."+name,val));
        });
    }
    void restore()throws Exception{
        ticks=Long.parseLong(w.data.getProperty("exp-clock","0"));
        transit.load();
        for(String k:w.data.stringPropertyNames())if(k.startsWith("raid.")){
            String[] f=k.split("\\.",3);
            Sector s=Planets.serpulo.sectors.get(Integer.parseInt(f[1]));
            runs.computeIfAbsent(s,z->new LinkedHashMap<>()).put(f[2],w.data.getProperty(k));
        }
        for(Map.Entry<Sector,Map<String,String>> e:runs.entrySet()){
            Map<String,String> v=e.getValue();
            w.open(source(v),false,side(v),"stage");
            Room r=w.open(e.getKey(),false,side(v),"stage");
            r.call("war-resume",side(v),v);
        }
        transit.reopen();
    }
    void saveAmounts(Map<String,String> v,String kind,Map<String,Integer> m){m.forEach((k,n)->v.put(kind+"."+k,""+n));}
    Map<String,Integer> amounts(Map<String,String> v,String kind){
        Map<String,Integer> out=new LinkedHashMap<>();
        v.forEach((k,n)->{if(k.startsWith(kind+"."))out.put(k.substring(kind.length()+1),Integer.parseInt(n));});
        return out;
    }
    void resolve(Room r)throws Exception{
        Sector to=r.sector;Map<String,String> v=runs.get(to);
        if(v==null||r.assault==0||w.paused||w.winner>=0)return;
        int i=side(v);Room from=w.rooms.get(source(v));
        r.hold();from.hold();
        try{
            r.fence();from.fence();
            Map<String,String> ledger=(Map<String,String>)r.call("war-snapshot",i);
            boolean success=r.assault>0;
            r.assault=0;
            if(!(Boolean)r.call("war-finish",i,success,amounts(ledger,"cargo")))return;
            runs.remove(to);
            if(!success){
                boolean refunded=(Boolean)from.call("war-give",i,amounts(ledger,"refund"));
                stamp(to,i,false);
                notifyTeam(i,"#"+to.id+" · 强攻失败 · "+(refunded?"未投入的物资已退回。":"出发基地已失守。"));
            }else{
                stamp(to,i,true);w.hub.announce(w.team(i)+" · 已着陆 #"+to.id);
            }
            w.owners.put(to,r.refreshMask());w.reconcile=true;w.save(r,from);
        }catch(Exception ex){w.abort(r,from);throw ex;}
        finally{from.release();r.release();}
    }
    void notifyTeam(int i,String message){
        for(Player p:w.hub.players())if(w.side(p)==i)Lang.send(p,message);
    }
    String shrink(Player p)throws Exception{
        int i=w.side(p);Sector s=w.at(p);
        if(!allowed(s,i))return "请先进入先遣队所在区块。";
        Map<String,String> order=runs.get(s);
        if(order.get("kit").equals("basic"))return "已经是最小阵地。";
        Room r=w.rooms.get(s),src=w.rooms.get(source(order));
        Map<String,Integer> refund=kitCost(order.get("kit"));
        r.hold();src.hold();
        try{
            r.fence();src.fence();
            if(r.failed||src.failed||((Integer)src.call("war-mask",i)&(1<<i))==0)return "出发基地已失守。";
            if(!(Boolean)r.call("war-shrink",i,refund))return "目标不可用。";
            r.assault=0;order.put("kit","basic");
            src.call("war-give",i,refund);
            w.save(r,src);
            return "已缩为仅核心，阵地材料已退回。";
        }catch(Exception err){
            w.abort(r,src);throw err;
        }finally{r.release();src.release();}
    }
    String status(int i){
        StringBuilder s=new StringBuilder(transit.status(i,null));
        runs.forEach((to,v)->{if(i==side(v))s.append("#").append(source(v).id).append(" → #").append(to.id).append(" · ").append(w.rooms.get(to).call("war-progress",i)).append("\n");});
        return s.length()==0?"暂无先遣队。":s.toString();
    }
    Map<String,Integer> army(Player p){
        return army(p,w.at(p));
    }
    Map<String,Integer> army(Player p,Sector s){
        Room r=w.rooms.get(s);
        return r==null||r.failed||!w.owns(s,w.side(p))?Collections.emptyMap():(Map<String,Integer>)r.call("war-units",w.side(p));
    }
    String scout(Player p,Sector s,String core,String kit)throws Exception{
        int i=w.side(p);
        if(!w.reachable(w.at(p),s,i)||runs.containsKey(s))return "目标不可用。";
        if(War.loadout(core)==null||!Arrays.asList("basic","guard","outpost").contains(kit))return "目标不可用。";
        if(!w.owners.containsKey(s)&&!w.siege)return "无人占领";
        if(!w.owners.containsKey(s)&&w.fights()>=w.fronts)return "交火区块已达上限。";
        String id=w.key(p);
        long now=Time.millis();
        if(now-scouting.getOrDefault(id,0L)<10000)return "侦察冷却中。";
        scouting.put(id,now);
        Room r=w.rooms.get(s);
        if(r!=null)return (String)r.call("war-scout",i,Beachhead.radius(kit,core));
        if(w.rooms.size()>=w.hub.max)return "已达并行区块上限。";
        // A preview must never register a sector, unlock a defender or reveal exact coordinates.
        try(Room probe=new Room(w.game,s)){
            probe.battle(w.worldFile(s),w.siege,w.seed,false,i,"stage",String.join(",",w.tech.get(0)),String.join(",",w.tech.get(1)));
            return (String)probe.call("war-scout",i,Beachhead.radius(kit,core));
        }
    }
    static Map<String,Integer> kitCost(String kit){
        Map<String,Integer> result=new LinkedHashMap<>();
        if(!Beachhead.layout(kit).isEmpty())for(String part:Beachhead.layout(kit).split(";")){
            Block block=content.block(part.split(",")[0]);
            if(block==null)throw new IllegalArgumentException("Unknown prefab");
            for(ItemStack item:block.requirements)result.merge(item.item.name,item.amount,Integer::sum);
        }
        return result;
    }
    String send(Player p,Sector to,String[] a)throws Exception{
        boolean supply=a[0].equalsIgnoreCase("reinforce"),forced=a[0].equalsIgnoreCase("invade");
        Sector from=w.at(p);int i=w.side(p);
        boolean relief=supply&&front(to,i);
        if(transit.busy(to,i,supply))return "该目标已有运输在途。";
        // A commander on the beachhead can draw solely from an explicitly named
        // surviving base. Unqualified unit.* always means the original launch base.
        boolean onFront=relief&&from==to;
        if(onFront)from=source(runs.get(to));
        if(from==null||to==null||from==to||!onFront&&!w.owns(from,i))return "目标不可用。";
        if(supply){
            if(!relief&&(!on("supply")||!w.owns(to,i)))return "只能增援己方有核心的区块。";
        }else{
            if(!w.reachable(from,to,i))return "只能发往相邻区块或已研究的主线区块。";
            if(runs.containsKey(to))return "已有先遣队。";
            if((w.siege||w.mask(to)!=0)&&w.fights()>=w.fronts)return "交火区块已达上限。";
            if(forced&&setting("mode").equals("direct"))return "强攻已关闭。";
        }
        int cd=remaining(to,i,supply);
        if(cd>0)return "冷却剩余 "+cd+"s";
        boolean assault=!w.siege&&!supply&&w.owns(to,1-i)&&(forced||setting("mode").equals("assault"));
        AssaultManifest manifest=new AssaultManifest(w,from,to,i,relief||assault&&on("joint"));
        Map<String,String> fields=new LinkedHashMap<>();
        for(int j=supply?2:3;j<a.length;j++){
            String[] pair=a[j].split("=",-1);String key=pair[0];
            if(pair.length!=2)return "物资格式或数量无效。";
            if(key.startsWith("unit.")||key.startsWith("from.")){
                if(onFront&&key.startsWith("unit.")&&!w.owns(from,i))return "目标不可用。";
                String error=manifest.add(key,pair[1]);if(error!=null)return error;
            }else if(fields.putIfAbsent(key,pair[1])!=null)return "物资格式或数量无效。";
        }
        if(onFront&&!manifest.requests.isEmpty())from=manifest.requests.keySet().iterator().next();
        Room src=w.rooms.get(from);
        if(src==null||src.failed)return "目标区块暂不可用。";
        Object size=src.call("war-size",i);
        if(!(size instanceof Integer))return "出发基地已失守。";
        String core=supply||a.length<3?"shard":a[2],kit="basic",dir="auto";
        Schematic load=War.loadout(core);
        if(load==null||!supply&&!w.unlocked(i,load.findCore().name))return "所选核心尚未解锁。";
        if(!supply&&(Integer)size<load.findCore().size)return "发射基地的核心过小。";
        int normal=limit(supply?(Integer)size:load.findCore().size),pilots=0;
        int max=relief?Integer.parseInt(runs.get(to).get("limit")):assault?assaultLimit(normal):normal;
        int cap=(int)((supply?War.loadout((Integer)size>=5?"nucleus":(Integer)size==4?"foundation":"shard"):load).findCore().itemCapacity*to.planet.launchCapacityMultiplier);
        Map<String,Integer> cargo=new LinkedHashMap<>(),price=new LinkedHashMap<>();
        if(!supply)load.requirements().each((item,count)->{if(count>0)price.put(item.name,count);});
        for(Map.Entry<String,String> field:fields.entrySet()){
            String key=field.getKey(),value=field.getValue();
            if(!supply&&key.equals("kit")&&Arrays.asList("basic","guard","outpost").contains(value)){kit=value;continue;}
            if((!supply||relief)&&key.equals("dir")&&(value.equals("auto")||Arrays.asList(Beachhead.directions).contains(value))){dir=value;continue;}
            if(relief)return "核心建成前只能增援现有部队。";
            int count=positive(value);
            if(count<1||count>cap)return "物资格式或数量无效。";
            if(!supply&&key.equals("pilots"))pilots=count;
            else if(content.item(key)!=null&&Compat.allowed(content.item(key),Planets.serpulo)){cargo.put(key,count);price.merge(key,count,Integer::sum);}
            else return "物资格式或数量无效。";
        }
        String check=manifest.check(max,manifest.requested+pilots);
        if(check!=null)return check;
        if(supply&&manifest.requests.isEmpty()&&cargo.isEmpty())return "请先选择部队或物资。";
        if(!kit.equals("basic")){
            if(!on("kits"))return "预制阵地已关闭。";
            for(String part:Beachhead.layout(kit).split(";")){
                String name=part.split(",")[0];
                if(!w.unlocked(i,name))return "尚未研究 "+name;
            }
            kitCost(kit).forEach((k,v)->price.merge(k,v,Integer::sum));
        }
        Map<String,String> order=new LinkedHashMap<>();
        order.put("id",UUID.randomUUID().toString());order.put("from",""+from.id);order.put("side",""+i);
        order.put("core",core);order.put("kit",kit);order.put("dir",dir);order.put("pilots",""+pilots);
        order.put("limit",""+max);order.put("hold",setting("hold"));order.put("timeout",setting("timeout"));
        int points=budget(to,i);
        order.put("budget",""+points);
        order.put("firstcd",""+(on("firstcd")?seconds("interval"):0));
        order.put("mode",relief?"relief":supply?"supply":forced?"assault":setting("mode"));
        if(relief)order.put("raid",runs.get(to).get("id"));
        saveAmounts(order,"refund",price);
        if(pilots>0){price.merge("copper",100*pilots,Integer::sum);price.merge("lead",50*pilots,Integer::sum);}
        Object stock=src.call("war-stock",i);
        if(!(stock instanceof Map))return "出发基地已失守。";
        for(Map.Entry<String,Integer> e:price.entrySet())if(((Map<String,Integer>)stock).getOrDefault(e.getKey(),0)<e.getValue())return "发射物资不足 "+price;
        Set<Sector> sources=new LinkedHashSet<>(manifest.requests.keySet());sources.add(from);
        if(!w.rooms.containsKey(to)&&w.rooms.size()>=w.hub.max&&w.rooms.values().stream().noneMatch(r->r.clients.isEmpty()&&!pinned(r.sector)&&!sources.contains(r.sector)))return "已达并行区块上限。";
        boolean fresh=!w.owners.containsKey(to);
        Room dst=w.open(to,false,i,"stage",sources);
        List<Room> scope=new ArrayList<>();
        for(Sector s:sources)scope.add(w.rooms.get(s));
        scope.add(dst);
        Room[] affected=scope.toArray(new Room[0]);
        boolean accepted=false,writing=false;
        SectorBatch locked=null;
        try{
            locked=new SectorBatch(scope);
            int live=dst.refreshMask();w.owners.put(to,live);
            if(assault&&live!=(1<<(1-i)))return "目标不可用。";
            if(relief&&(dst.assault!=0||!allowed(to,i)))return "目标不可用。";
            if(!supply&&(live&(1<<(1-i)))!=0){
                int bonus=Integer.parseInt(w.get("aid","0"));
                if(bonus>0)for(String item:new String[]{"copper","lead"})cargo.put(item,Math.min(load.findCore().itemCapacity,cargo.getOrDefault(item,0)+bonus));
            }
            saveAmounts(order,"cargo",cargo);
            String error=manifest.prepare(max,pilots,points);
            if(error!=null)return error;
            boolean hostile=relief||!supply&&(live&(1<<(1-i)))!=0;
            int warning=hostile?optional("warning"):0,delay=Math.max(optional("travel"),warning);
            if(delay>0){
                String preflight=(String)dst.call("war-check",i,order,manifest.wave,cargo);
                if(!preflight.equals("ok"))return preflight;
            }
            // A failed handoff must restore freshly manufactured units too, even before autosave.
            if(assault||relief||delay>0)w.save(affected);
            writing=true;
            if(!(Boolean)src.call("war-pay",i,price)){writing=false;return "发射物资不足 "+price;}
            if(delay>0){
                manifest.commit();
                Transit.Flight flight=transit.add(to,order,manifest,price,delay,warning,hostile);
                accepted=true;
                w.save(affected);writing=false;
                transit.warn(flight);
                return flight.receipt();
            }
            String result=(String)dst.call("war-receive",i,order,manifest.wave,cargo);
            if(!result.equals("attack")&&!result.equals("ok")){
                src.call("war-give",i,price);writing=false;return result;
            }
            manifest.commit();
            accepted=true;
            arrived(to,order,result,live);
            w.owners.put(to,dst.refreshMask());w.reconcile=true;
            w.save(affected);writing=false;
            String summary=" · 调兵 "+manifest.total+" · 出兵区块 "+manifest.packs.size();
            if(result.equals("attack")){
                w.hub.announce("先遣队来袭 #"+to.id);
                return "先遣队已抵达 · /war join "+to.id+summary;
            }
            if(relief)return "前线增援已抵达 #"+to.id+summary;
            if(!supply&&live!=0)w.hub.announce(w.team(i)+" · 已着陆 #"+to.id);
            return (supply?"增援已抵达 ":"已着陆 ")+CampaignServer.label(to)+" · /war join "+to.id;
        }finally{
            if(writing)w.abort(affected);
            if(locked!=null)locked.close();
            if(fresh&&!accepted&&!writing){w.owners.remove(to);w.data.remove("own."+to.id);w.rooms.remove(to);dst.close();}
        }
    }
    void arrived(Sector to,Map<String,String> order,String result,int live){
        int team=side(order);
        if(result.equals("attack")){
            runs.put(to,order);
            int interval=Integer.parseInt(order.getOrDefault("firstcd","0"));
            if(interval>0)w.data.setProperty(cooldown(to,team,true),""+(ticks+60L*interval));
        }else if(live!=0||order.get("mode").equals("relief"))stamp(to,team,true);
    }
}
