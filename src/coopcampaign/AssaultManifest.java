package coopcampaign;

import mindustry.content.Planets;
import mindustry.type.Sector;
import java.util.*;
import static mindustry.Vars.content;

/** A single order can draw real units from several live bases. Only the coordinator owns this object. */
final class AssaultManifest{
    final War w;
    final Sector home,target;
    final int team;
    final boolean joint;
    final Map<Sector,Map<String,Integer>> requests=new LinkedHashMap<>();
    final Map<Room,List<List<String>>> packs=new LinkedHashMap<>();
    final List<List<String>> wave=new ArrayList<>();
    long requested,total,points;
    // Standard Serpulo production chains. Unknown units pay the top tier to avoid
    // a cheap bypass if a content mod extends the planet's production tree.
    static int cost(String type){
        switch(type){
            case "alpha":case "dagger":case "nova":case "crawler":case "flare":case "mono":return 1;
            case "mace":case "pulsar":case "atrax":case "horizon":case "poly":return 2;
            case "fortress":case "quasar":case "spiroct":case "zenith":case "mega":return 4;
            case "scepter":case "vela":case "arkyid":case "antumbra":case "quad":return 12;
            default:return 32;
        }
    }
    static long preview(Map<String,Integer> amounts){
        long result=amounts.getOrDefault("pilots",0);
        for(Map.Entry<String,Integer> e:amounts.entrySet()){
            String k=e.getKey();
            if(k.startsWith("unit.")||k.startsWith("from."))result+=(long)cost(k.substring(k.lastIndexOf('.')+1))*e.getValue();
        }
        return result;
    }
    // Page the manifest instead of making the IPC collection bound a gameplay limit.
    static List<List<String>> pages(List<String> rows){
        if(rows==null)return null;
        List<List<String>> pages=new ArrayList<>();
        for(int start=0;start<rows.size();){
            int end=start+Math.min(1024,rows.size()-start);
            pages.add(rows.subList(start,end));start=end;
        }
        return pages;
    }
    static List<String> flatten(List<List<String>> pages){
        List<String> rows=new ArrayList<>();
        for(List<String> page:pages)rows.addAll(page);
        return rows;
    }
    AssaultManifest(War w,Sector home,Sector target,int team,boolean joint){
        this.w=w;this.home=home;this.target=target;this.team=team;this.joint=joint;
    }
    String add(String key,String value){
        Sector s=home;String type;
        if(key.startsWith("from.")){
            if(!joint)return "请在双队强攻中开启多区联合强攻。";
            String[] parts=key.split("\\.",3);
            if(parts.length!=3)return "物资格式或数量无效。";
            s=w.game.resolve(Planets.serpulo,parts[1]);type=parts[2];
        }else type=key.substring(5);
        if(s==null||s==target||!w.owns(s,team)||!w.rooms.containsKey(s)||w.rooms.get(s).failed)
            return "请从已加载且有己方核心的区块调兵。";
        int n=value.equals("all")?0:Expeditions.positive(value);
        if(n<0||content.unit(type)==null)return "物资格式或数量无效。";
        // Names, preset aliases and numeric IDs may all resolve to the same source.
        if(requests.computeIfAbsent(s,k->new LinkedHashMap<>()).putIfAbsent(type,n)!=null)
            return "同一区块的同种单位不能重复选择。";
        requested+=n;
        return null;
    }
    String check(int max,long count){
        if(!w.exp.on("troops")&&(!requests.isEmpty()||count>0))return "每批兵力上限 0";
        return max==0||count<=max?null:"每批兵力上限 "+max;
    }
    // The caller holds every participant from this point through the joint checkpoint.
    @SuppressWarnings("unchecked")
    String prepare(int max,int pilots,int budget){
        points=pilots;
        if(budget>0&&points>budget)return "兵力点数超限 "+points+" / "+budget;
        for(Map.Entry<Sector,Map<String,Integer>> entry:requests.entrySet()){
            Room r=w.rooms.get(entry.getKey());
            if(r==null||r.failed||((Integer)r.call("war-mask",team)&(1<<team))==0)return "出发基地已失守。";
            Map<String,Integer> needs=new LinkedHashMap<>(entry.getValue());
            if(needs.containsValue(0)){
                Map<String,Integer> available=(Map<String,Integer>)r.call("war-units",team);
                for(Map.Entry<String,Integer> unit:needs.entrySet())if(unit.getValue()==0){
                    int n=available.getOrDefault(unit.getKey(),0);
                    if(n<=0)return "可调部队不足。 #"+r.sector.id;
                    unit.setValue(n);
                }
            }
            for(Map.Entry<String,Integer> unit:needs.entrySet())points+=(long)cost(unit.getKey())*unit.getValue();
            if(budget>0&&points>budget)return "兵力点数超限 "+points+" / "+budget;
            List<List<String>> pack=(List<List<String>>)r.call("war-pack",team,needs);
            if(pack==null)return "可调部队不足。 #"+r.sector.id;
            for(List<String> page:pack)total+=page.size();
            String error=check(max,total+pilots);
            if(error!=null)return error;
            packs.put(r,pack);wave.addAll(pack);
        }
        return null;
    }
    void commit(){
        for(Map.Entry<Room,List<List<String>>> entry:packs.entrySet())entry.getKey().call("war-commit",team,entry.getValue());
    }
}
