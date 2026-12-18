package coopcampaign;

import arc.*;
import arc.util.*;
import mindustry.game.EventType.*;
import mindustry.gen.*;
import mindustry.type.*;
import java.util.*;
import java.util.concurrent.*;
import static mindustry.Vars.*;

/** Only the coordinator owns the ledger. A receipt is settled once, on the coordinator. */
final class Freight{
    static final String key="coop-freight-v1";
    final CampaignServer server;
    final PadNetwork pads;
    final Map<String,Lot> lots=new LinkedHashMap<>();
    long next;
    static final class Lot{
        Sector from,to; Item item; long amount; int offered; long credited;
        Future<Object> receipt;
        Lot(Sector a,Sector b,Item i){from=a;to=b;item=i;}
    }
    Freight(CampaignServer game){
        server=game;pads=new PadNetwork(game);
        String text=Core.settings.getString(key,"");
        for(String row:text.split(";")){
            if(row.isEmpty())continue;
            String[] a=row.split(",");
            Planet p=CampaignServer.planet(a[0]);
            if(p==null || a.length!=5)throw new IllegalStateException("Unknown cargo format");
            record(p.sectors.get(Integer.parseInt(a[1])),Integer.parseInt(a[2]),a[3],Long.parseLong(a[4]));
        }
        // Vanilla's legacy background turn cannot see a masked destination. Only fill that specific gap.
        Events.on(TurnEvent.class,e->{
            if(!server.running()||!server.multi.enabled||!server.multi.inFrame)return;
            Planet p=state.getSector().planet;
            if(!Compat.legacyPads(p)){pads.turn();return;}
            for(Sector s:p.sectors){
                Sector dest=s.info.destination;
                if(s==state.getSector()||server.multi.rooms.containsKey(s)||!s.hasBase()||s.isAttacked()||dest==null||!server.multi.rooms.containsKey(dest))continue;
                s.info.export.each((item,stat)->record(s,dest.id,item.name,(int)(stat.mean*(int)(turnDuration/60f))));
            }
        });
        Events.on(LaunchItemEvent.class,e->{
            if(!server.running()||!server.multi.enabled)return;
            Sector from=state.getSector(),to=from.info.destination;
            // During simulation the coordinator masks live saves, so vanilla cannot also credit them.
            if(Compat.legacyPads(from.planet) && to!=null && server.multi.rooms.containsKey(to) && server.multi.inFrame)
                record(from,to.id,e.stack.item.name,e.stack.amount);
        });
    }
    void record(Sector from,int dest,String name,long n){
        Item item=content.item(name);
        if(n<=0||item==null||dest<0||dest>=from.planet.sectors.size||dest==from.id)return;
        Sector to=from.planet.sectors.get(dest);
        String id=from.planet.name+","+from.id+","+dest+","+name;
        Lot x=lots.computeIfAbsent(id,k->new Lot(from,to,item));
        x.amount=Math.addExact(x.amount,n);
    }
    static int credit(Item item,int count){
        if(item==null||count<1||state.gameOver||state.rules.defaultTeam.core()==null)return 0;
        int free=state.rules.defaultTeam.core().storageCapacity-state.rules.defaultTeam.items().get(item);
        int add=Math.max(0,Math.min(count,free));
        if(add>0)state.rules.defaultTeam.items().add(item,add);
        return add;
    }
    boolean involved(Sector s){
        for(Lot x:lots.values())if(x.from==s||x.to==s)return true;
        return false;
    }
    // A destination credit becomes final only together with its map. If the
    // instance dies first its replacement has not received that credit.
    void rollback(Sector s){
        for(Lot x:lots.values())if(x.to==s){
            x.receipt=null;x.offered=0;x.amount+=x.credited;x.credited=0;
        }
    }
    void committed(Collection<Room> saved){
        for(Lot x:lots.values())if(x.to==state.getSector())x.credited=0;
        for(Room r:saved)for(Lot x:lots.values())if(x.to==r.sector)x.credited=0;
        lots.values().removeIf(x->x.amount==0&&x.receipt==null&&x.credited==0);
    }
    private void settle(Lot x,boolean sync){
        if(x.receipt==null||!sync&&!x.receipt.isDone())return;
        try{
            int accepted=(Integer)x.receipt.get(10,TimeUnit.SECONDS);
            if(accepted<0||accepted>x.offered)throw new IllegalStateException("Invalid cargo acknowledgement");
            x.amount-=accepted;x.credited+=accepted;x.receipt=null;x.offered=0;
        }catch(Exception e){
            Room r=server.multi.rooms.get(x.to);
            if(r==null)throw new IllegalStateException("Unconfirmed cargo to "+x.to.id,e);
            r.failed=true;rollback(x.to);
            Log.err("Unconfirmed sector credit, recovering @",r.name);
        }
    }
    void update(boolean snapshot){
        long now=Time.millis();
        if(!snapshot && now<next)return;
        next=now+400;
        Iterator<Lot> iter=lots.values().iterator();
        while(iter.hasNext()){
            Lot x=iter.next();
            settle(x,snapshot);
            if(x.amount==0){if(x.credited==0)iter.remove();continue;}
            if(x.receipt!=null || snapshot)continue;
            // Old previews recorded direct deliveries even on modern planets. Retain that
            // ledger intact but never credit it on top of native landing pad throughput.
            if(!Compat.legacyPads(x.from.planet))continue;
            Room r=server.multi.rooms.get(x.to);
            int batch=(int)Math.min(x.amount,1000000L);
            if(r!=null){
                if(r.failed||r.lost)continue;
                x.offered=batch;
                String item=x.item.name;
                x.receipt=r.executor.submit(()->r.entry.apply(new Object[]{"credit",item,batch}));
            }else if(x.to==state.getSector()){
                int accepted=credit(x.item,batch);x.amount-=accepted;x.credited+=accepted;
            }
            else if(x.to.hasBase()&&!Compat.frozen(x.to)){
                int n=Math.min(batch,Math.max(0,x.to.info.storageCapacity-x.to.info.items.get(x.item)));
                if(n>0){x.to.info.items.add(x.item,n);x.to.saveInfo();x.amount-=n;}
            }
            if(x.amount==0&&x.credited==0)iter.remove();
        }
        if(snapshot){
            StringBuilder b=new StringBuilder();
            for(Map.Entry<String,Lot> e:lots.entrySet())if(e.getValue().amount>0)b.append(e.getKey()).append(',').append(e.getValue().amount).append(';');
            Core.settings.put(key,b.toString());
        }
    }
    String status(){
        StringBuilder b=new StringBuilder("在途物资 "+lots.values().stream().filter(x->x.amount>0).count());
        for(Lot x:lots.values())if(x.amount>0)b.append(Compat.legacyPads(x.from.planet)?"\n":"\n旧版待处理 · ").append(x.from.id).append(" → ").append(x.to.id).append("  ").append(x.item.localizedName).append(" × ").append(x.amount);
        return b.toString();
    }
}
