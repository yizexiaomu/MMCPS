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
    }
    Expeditions(War w){this.w=w;}
    String setting(String k){return w.get("exp-"+k,options.get(k).get(0));}
    boolean on(String k){return "on".equals(setting(k));}
    int seconds(String k){return Integer.parseInt(setting(k));}
    String settings(String[] a,boolean admin){
        if(a.length>1){
            if(!admin)return "仅管理员可以修改对战设置。";
            if(a.length!=3||!options.containsKey(a[1])||!options.get(a[1]).contains(a[2]))return "/war exp "+options;
            if(a[1].equals("hold")&&Integer.parseInt(a[2])>=seconds("timeout")||a[1].equals("timeout")&&Integer.parseInt(a[2])<=seconds("hold"))return "控制时间必须小于强攻时限。";
            if(a[1].equals("mode")&&a[2].equals("assault")&&!on("troops")||
                a[1].equals("troops")&&a[2].equals("off")&&setting("mode").equals("assault"))return "强攻需要开启携带部队。";
            w.put("exp-"+a[1],a[2]);
        }
        List<String> out=new ArrayList<>();for(String k:options.keySet())out.add(names.get(k)+" "+setting(k));
        return String.join(" · ",out);
    }
    int limit(int size){return setting("size").equals("core")?size<=3?8:size==4?16:24:seconds("size");}
    void reset(){runs.clear();ticks=0;scouting.clear();}
    Sector source(Map<String,String> v){return Planets.serpulo.sectors.get(Integer.parseInt(v.get("from")));}
    int side(Map<String,String> v){return Integer.parseInt(v.get("side"));}
    boolean allowed(Sector s,int i){return runs.containsKey(s)&&side(runs.get(s))==i;}
    boolean pinned(Sector s){
        if(runs.containsKey(s))return true;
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
        StringBuilder s=new StringBuilder();
        runs.forEach((to,v)->{if(i==side(v))s.append("#").append(source(v).id).append(" → #").append(to.id).append(" · ").append(w.rooms.get(to).call("war-progress",i)).append("\n");});
        return s.length()==0?"暂无先遣队。":s.toString();
    }
    Map<String,Integer> army(Player p){
        Room r=w.rooms.get(w.at(p));
        return r==null||!w.owns(r.sector,w.side(p))?Collections.emptyMap():(Map<String,Integer>)r.call("war-units",w.side(p));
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
        if(from==null||to==null||from==to||!w.owns(from,i))return "目标不可用。";
        if(supply){
            if(!on("supply")||!w.owns(to,i))return "只能增援己方有核心的区块。";
        }else{
            if(!w.reachable(from,to,i))return "只能发往相邻区块或已研究的主线区块。";
            if(runs.containsKey(to))return "已有先遣队。";
            if((w.siege||w.mask(to)!=0)&&w.fights()>=w.fronts)return "交火区块已达上限。";
            if(forced&&setting("mode").equals("direct"))return "强攻已关闭。";
        }
        int cd=remaining(to,i,supply);
        if(cd>0)return "冷却剩余 "+cd+"s";
        Room src=w.rooms.get(from);
        Object size=src.call("war-size",i);
        if(!(size instanceof Integer))return "出发基地已失守。";
        int start=supply?2:3;
        String core=supply||a.length<3?"shard":a[2],kit="basic",dir="auto";
        Schematic load=War.loadout(core);
        if(load==null||!supply&&!w.unlocked(i,load.findCore().name))return "所选核心尚未解锁。";
        if(!supply&&(Integer)size<load.findCore().size)return "发射基地的核心过小。";
        int max=limit(supply?(Integer)size:load.findCore().size),pilots=0,n=0;
        int cap=(int)((supply?War.loadout((Integer)size>=5?"nucleus":(Integer)size==4?"foundation":"shard"):load).findCore().itemCapacity*to.planet.launchCapacityMultiplier);
        Map<String,Integer> cargo=new LinkedHashMap<>(),price=new LinkedHashMap<>(),troops=new LinkedHashMap<>();
        if(!supply)load.requirements().each((item,count)->{if(count>0)price.put(item.name,count);});
        Set<String> seen=new HashSet<>();
        for(int j=start;j<a.length;j++){
            String[] pair=a[j].split("=",-1);String key=pair[0];
            if(pair.length!=2||!seen.add(key))return "物资格式或数量无效。";
            String value=pair[1];
            if(!supply&&key.equals("kit")&&Arrays.asList("basic","guard","outpost").contains(value)){kit=value;continue;}
            if(!supply&&key.equals("dir")&&(value.equals("auto")||Arrays.asList(Beachhead.directions).contains(value))){dir=value;continue;}
            int count=Strings.parseInt(value,-1);
            if(count<1||count>cap)return "物资格式或数量无效。";
            if(key.startsWith("unit.")&&content.unit(key.substring(5))!=null){n+=count;troops.put(key.substring(5),count);}
            else if(!supply&&key.equals("pilots")){pilots=count;n+=count;}
            else if(content.item(key)!=null&&Compat.allowed(content.item(key),Planets.serpulo)){cargo.put(key,count);price.merge(key,count,Integer::sum);}
            else return "物资格式或数量无效。";
        }
        if(n>max||n>0&&!on("troops"))return "每批兵力上限 "+(on("troops")?max:0);
        if(supply&&n==0&&cargo.isEmpty())return "请先选择部队或物资。";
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
        order.put("mode",supply?"supply":forced?"assault":setting("mode"));
        saveAmounts(order,"refund",price);
        if(pilots>0){price.merge("copper",100*pilots,Integer::sum);price.merge("lead",50*pilots,Integer::sum);}
        Object stock=src.call("war-stock",i);
        if(!(stock instanceof Map))return "出发基地已失守。";
        for(Map.Entry<String,Integer> e:price.entrySet())if(((Map<String,Integer>)stock).getOrDefault(e.getKey(),0)<e.getValue())return "发射物资不足 "+price;
        if(!w.rooms.containsKey(to)&&w.rooms.size()>=w.hub.max&&w.rooms.values().stream().noneMatch(r->r.clients.isEmpty()&&!pinned(r.sector)))return "已达并行区块上限。";
        boolean fresh=!w.owners.containsKey(to);
        Room dst=w.open(to,false,i,"stage");
        src.hold();dst.hold();
        boolean accepted=false,writing=false;
        try{
            src.fence();dst.fence();
            if(src.failed||dst.failed)return "目标区块暂不可用。";
            int live=dst.refreshMask();w.owners.put(to,live);
            if(!supply&&(live&(1<<(1-i)))!=0){
                int bonus=Integer.parseInt(w.get("aid","0"));
                if(bonus>0)for(String item:new String[]{"copper","lead"})cargo.put(item,Math.min(load.findCore().itemCapacity,cargo.getOrDefault(item,0)+bonus));
            }
            saveAmounts(order,"cargo",cargo);
            List<String> pack=(List<String>)src.call("war-pack",i,troops);
            if(pack==null)return "可调部队不足。";
            if(!(Boolean)src.call("war-pay",i,price))return "发射物资不足 "+price;
            writing=true;
            String result=(String)dst.call("war-receive",i,order,pack,cargo);
            if(!result.equals("attack")&&!result.equals("ok")){
                src.call("war-give",i,price);writing=false;return result;
            }
            src.call("war-commit",i,pack);
            accepted=true;
            if(result.equals("attack"))runs.put(to,order);
            else if(supply||live!=0)stamp(to,i,true);
            w.owners.put(to,dst.refreshMask());w.reconcile=true;
            w.save(src,dst);writing=false;
            if(result.equals("attack")){
                w.hub.announce("先遣队来袭 #"+to.id);
                return "先遣队已抵达 · /war join "+to.id;
            }
            if(!supply&&live!=0)w.hub.announce(w.team(i)+" · 已着陆 #"+to.id);
            return (supply?"增援已抵达 ":"已着陆 ")+CampaignServer.label(to)+" · /war join "+to.id;
        }finally{
            if(writing)w.abort(src,dst);
            src.release();dst.release();
            if(fresh&&!accepted&&!writing){w.owners.remove(to);w.rooms.remove(to);dst.close();}
        }
    }
}
