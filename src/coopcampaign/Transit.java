package coopcampaign;

import arc.util.Log;
import mindustry.content.Planets;
import mindustry.type.Sector;
import java.util.*;

/** Match-thread ledger. Only immutable manifest strings cross a world boundary. */
final class Transit{
    final Expeditions exp;
    final War w;
    final Map<String,Flight> pending=new LinkedHashMap<>();
    Transit(Expeditions e){exp=e;w=e.w;}
    void clear(){pending.clear();}
    static Sector sector(String id){return Planets.serpulo.sectors.get(Integer.parseInt(id));}
    static String key(Sector target,int team){return target.id+"."+team;}
    final class Flight{
        final Sector to;
        final Map<String,String> order=new LinkedHashMap<>();
        final Map<Sector,List<List<String>>> packs=new LinkedHashMap<>();
        final Map<String,Integer> debit=new LinkedHashMap<>();
        long due,alertAt=-1;
        boolean hostile,alerted;
        Flight(Sector target){to=target;}
        int team(){return exp.side(order);}
        Sector origin(){return exp.source(order);}
        String mode(){return order.get("mode");}
        boolean landing(){return !mode().equals("relief")&&!mode().equals("supply");}
        int seconds(){return (int)Math.max(0,(due-exp.ticks+59)/60);}
        boolean visible(){return alertAt>=0&&exp.ticks>=alertAt;}
        String warning(){return "[scarlet]进攻预警[] · #"+to.id+" · 预计抵达 "+seconds()+"s";}
        String receipt(){
            return "运输在途 #"+origin().id+" → #"+to.id+" · 预计抵达 "+seconds()+"s · 调兵 "+order.get("count")+
                " · 出兵区块 "+packs.size()+" · 兵力点数 "+order.get("used");
        }
        Set<Sector> scope(){
            Set<Sector> result=new LinkedHashSet<>(packs.keySet());
            result.add(origin());result.add(to);return result;
        }
    }
    Flight add(Sector to,Map<String,String> order,AssaultManifest manifest,Map<String,Integer> price,int seconds,int warning,boolean hostile){
        Flight f=new Flight(to);
        f.order.putAll(order);f.debit.putAll(price);
        f.order.put("count",""+manifest.total);f.order.put("used",""+manifest.points);
        manifest.packs.forEach((room,pages)->f.packs.put(room.sector,pages));
        f.due=exp.ticks+60L*seconds;f.hostile=hostile;
        if(warning>0)f.alertAt=f.due-60L*warning;
        if(pending.putIfAbsent(key(to,f.team()),f)!=null)throw new IllegalStateException("Duplicate shipment");
        return f;
    }
    boolean pinned(Sector s){
        for(Flight f:pending.values())if(f.to==s||f.origin()==s||f.packs.containsKey(s))return true;
        return false;
    }
    boolean busy(Sector s,int team,boolean supply){
        for(Flight f:pending.values())if(f.to==s&&(f.team()==team||!supply&&f.landing()))return true;
        return false;
    }
    int fronts(){
        int n=0;
        for(Flight f:pending.values())if(f.landing()&&f.hostile&&w.mask(f.to)!=3)n++;
        return n;
    }
    String status(int team,Sector target){
        StringBuilder out=new StringBuilder();
        for(Flight f:pending.values())if(target==null||target==f.to){
            if(team<0)out.append(w.team(f.team())).append(" · ").append(f.receipt()).append('\n');
            else if(f.team()==team)out.append(f.receipt()).append('\n');
            else if(f.visible())out.append(f.warning()).append('\n');
        }
        return out.toString();
    }
    String report(int team){
        String text=status(team,null);
        return text.isEmpty()?"暂无在途运输。":text.trim();
    }
    void warn(Flight f){
        if(!f.alerted&&f.visible()){
            f.alerted=true;
            exp.notifyTeam(1-f.team(),f.warning());
        }
    }
    void update(){
        if(pending.isEmpty())return;
        for(Flight f:new ArrayList<>(pending.values())){
            if(w.unresolved||w.paused||pending.get(key(f.to,f.team()))!=f)continue;
            warn(f);
            if(exp.ticks>=f.due)deliver(f);
        }
    }
    // Debit + manifest and delivery + removal are each committed in one GroupSave.
    // Hold the participant worlds only for settlement, never for the travel interval.
    void deliver(Flight f){
        List<Room> scope=new ArrayList<>();
        for(Sector s:f.scope()){
            Room room=w.rooms.get(s);
            if(room==null||room.failed)return; // Recovery will replace this worker.
            scope.add(room);
        }
        Room[] affected=scope.toArray(new Room[0]);
        int side=f.team();
        Room target=w.rooms.get(f.to);
        String message;
        boolean arrived=false,attack=false;
        try(SectorBatch batch=new SectorBatch(scope)){
            // Preserve production, damage and ownership changes since departure.
            // A failed arrival may retry the paid flight but must not rewind its trip.
            w.save(affected);
            int live=target.refreshMask();
            boolean legal=f.landing()?live==(f.hostile?1<<(1-side):0):
                f.mode().equals("relief")?exp.allowed(f.to,side)&&f.order.get("raid").equals(exp.runs.get(f.to).get("id")):
                (live&(1<<side))!=0;
            List<List<String>> wave=new ArrayList<>();
            for(List<List<String>> pages:f.packs.values())wave.addAll(pages);
            String result=legal?(String)target.call("war-receive",side,f.order,wave,exp.amounts(f.order,"cargo")):"目标不可用。";
            pending.remove(key(f.to,side));
            arrived=result.equals("ok")||result.equals("attack");attack=result.equals("attack");
            if(arrived){
                exp.arrived(f.to,f.order,result,live);
                message=(attack?"先遣队已抵达":f.landing()?"已着陆":f.mode().equals("relief")?"前线增援已抵达":"增援已抵达")+
                    " · /war join "+f.to.id;
            }else{
                boolean refunded=f.debit.isEmpty()||(Boolean)w.rooms.get(f.origin()).call("war-give",side,f.debit);
                for(Map.Entry<Sector,List<List<String>>> pack:f.packs.entrySet()){
                    if(!(Boolean)w.rooms.get(pack.getKey()).call("war-return",side,pack.getValue()))refunded=false;
                }
                message="运输退回 #"+f.to.id+" · "+result+" · "+(refunded?"已退回各出发基地。":"失守基地无法接收退回物资或部队。");
            }
            w.owners.put(f.to,target.refreshMask());w.reconcile=true;
            w.save(affected);
        }catch(Exception ex){
            w.abort(affected);Log.err(ex);return;
        }
        exp.notifyTeam(side,message);
        if(attack)w.hub.announce("先遣队来袭 #"+f.to.id);
        else if(arrived&&f.landing()&&f.hostile)w.hub.announce(w.team(side)+" · 已着陆 #"+f.to.id);
    }
    void checkpoint(){
        Properties data=w.data;
        data.keySet().removeIf(k->k.toString().startsWith("flight."));
        data.setProperty("flight-order",String.join(",",pending.keySet()));
        for(Map.Entry<String,Flight> entry:pending.entrySet()){
            Flight f=entry.getValue();String p="flight."+entry.getKey()+".";
            data.setProperty(p+"due",""+f.due);
            data.setProperty(p+"alert",""+f.alertAt);
            data.setProperty(p+"hostile",""+f.hostile);
            List<String> sources=new ArrayList<>();
            for(Sector source:f.packs.keySet())sources.add(""+source.id);
            data.setProperty(p+"sources",String.join(",",sources));
            f.order.forEach((k,v)->data.setProperty(p+"order."+k,v));
            f.debit.forEach((k,v)->data.setProperty(p+"debit."+k,""+v));
            f.packs.forEach((s,pages)->{
                for(int n=0;n<pages.size();n++)data.setProperty(p+"pack."+s.id+"."+n,String.join("\n",pages.get(n)));
            });
        }
    }
    void load(){
        pending.clear();
        // Properties has no ordering guarantee. Keep both simultaneous settlement
        // order and the order of the sources within a formation across restarts.
        String index=w.data.getProperty("flight-order","");
        if(!index.isEmpty())for(String id:index.split(",")){
            if(!id.matches("[0-9]+\\.[01]")||pending.containsKey(id))throw new IllegalStateException("Invalid shipment index");
            pending.put(id,new Flight(sector(id.substring(0,id.indexOf('.')))));
        }
        for(Map.Entry<String,Flight> entry:pending.entrySet()){
            Flight f=entry.getValue();String p="flight."+entry.getKey()+".";
            f.due=Long.parseLong(w.data.getProperty(p+"due"));
            f.alertAt=Long.parseLong(w.data.getProperty(p+"alert"));
            f.hostile=Boolean.parseBoolean(w.data.getProperty(p+"hostile"));
            for(String field:w.data.stringPropertyNames()){
                if(field.startsWith(p+"order."))f.order.put(field.substring(p.length()+6),w.data.getProperty(field));
                if(field.startsWith(p+"debit."))f.debit.put(field.substring(p.length()+6),Integer.parseInt(w.data.getProperty(field)));
            }
            String sources=w.data.getProperty(p+"sources");
            if(!sources.isEmpty())for(String id:sources.split(",")){
                String prefix=p+"pack."+id+".";
                List<List<String>> pages=new ArrayList<>();
                for(int n=0;w.data.containsKey(prefix+n);n++)pages.add(Arrays.asList(w.data.getProperty(prefix+n).split("\n")));
                if(pages.isEmpty()||f.packs.put(sector(id),pages)!=null)throw new IllegalStateException("Missing or repeated source "+id);
            }
            long count=0;
            for(List<List<String>> pages:f.packs.values())for(List<String> page:pages)count+=page.size();
            if(!key(f.to,f.team()).equals(entry.getKey())||count!=Long.parseLong(f.order.get("count"))||f.origin()==f.to)
                throw new IllegalStateException("Incomplete shipment "+entry.getKey());
        }
    }
    void reopen()throws Exception{
        for(Flight f:pending.values())for(Sector s:f.scope()){
            if(!w.owners.containsKey(s))throw new IllegalStateException("Missing shipment sector "+s.id);
            w.open(s,s==w.first,f.team(),"stage");
        }
    }
}
