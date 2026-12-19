package coopcampaign;
import arc.*;
import arc.util.*;
import mindustry.content.*;
import mindustry.gen.*;
import mindustry.mod.Plugin;
import mindustry.type.*;
import mindustry.server.ServerControl;
import java.util.*;
import static mindustry.Vars.*;

/** Only injected into a temporary test copy of the plugin. Never part of a distribution. */
public class Fixture extends Plugin{
    private final CampaignPlugin target=new CampaignPlugin();
    public void init(){
        target.init();
        CampaignServer game=(CampaignServer)Core.app.getListeners().find(l->l instanceof CampaignServer);
        ServerControl host=(ServerControl)Core.app.getListeners().find(l->l instanceof ServerControl);
        host.handler.register("fixture","<operation> [args...]","test only",args->{
            String[] a=String.join(" ",args).split(" ");
            try{
                if(a[0].equals("rootfault")){
                    java.util.concurrent.atomic.AtomicBoolean armed=new java.util.concurrent.atomic.AtomicBoolean(true);
                    Events.run(mindustry.game.EventType.Trigger.update,()->{if(armed.getAndSet(false))throw new IllegalStateException("Injected primary failure");});
                    Log.info("INJECTED root");return;
                }
                if(a[0].equals("fault")||a[0].equals("hang")||a[0].equals("delayworld")){
                    Room room=game.war.active?game.war.rooms.get(game.war.first):game.multi.rooms.get(game.resolve(CampaignServer.planet(a[1]),a[2]));
                    if(a[0].equals("rootfault")){
                    java.util.concurrent.atomic.AtomicBoolean armed=new java.util.concurrent.atomic.AtomicBoolean(true);
                    Events.run(mindustry.game.EventType.Trigger.update,()->{if(armed.getAndSet(false))throw new IllegalStateException("Injected primary failure");});
                    Log.info("INJECTED root");return;
                }
                if(a[0].equals("fault"))room.executor.execute(()->{
                        try{java.lang.reflect.Field f=Room.class.getDeclaredField("failure");f.setAccessible(true);f.set(room,new RuntimeException("Injected sector failure"));}
                        catch(Exception ex){throw new RuntimeException(ex);}
                    });
                    else room.executor.execute(()->{try{Thread.sleep(a[0].equals("hang")?15000:3200);}catch(InterruptedException ex){Thread.currentThread().interrupt();}});
                    Log.info("INJECTED @",room.name);return;
                }
                if(a[0].equals("failcommit")||a[0].equals("failarrival")){
                    Room r=game.war.rooms.get(game.resolve(Planets.serpulo,a[1]));
                    java.lang.reflect.Field field=Room.class.getDeclaredField("entry");field.setAccessible(true);
                    java.util.function.Function<Object[],Object> fn=r.entry;
                    field.set(r,(java.util.function.Function<Object[],Object>)(v->{
                        Object result=fn.apply(v);
                        if(a[0].equals("failcommit")&&v[0].equals("war-commit"))throw new IllegalStateException("Injected unit commit failure");
                        if(a[0].equals("failarrival")&&v[0].equals("war-receive"))throw new IllegalStateException("Injected arrival failure");
                        return result;
                    }));
                    Log.info("FIXTURE @",a[0]);return;
                }
                if(a[0].startsWith("army:")||a[0].equals("lose")||a[0].equals("forces")||a[0].equals("occupy")||a[0].equals("wipe")||a[0].equals("block")||a[0].equals("clear")||a[0].equals("count")){
                    Room r=game.war.rooms.get(a[1].equals("first")?game.war.first:game.resolve(Planets.serpulo,a[1]));
                    String value=r.link!=null?(String)r.call("test-army",a[0],Integer.parseInt(a[2])):r.executor.submit(()->(String)r.loader.loadClass("coopcampaign.Fixture").getMethod("army",String.class,int.class).invoke(null,a[0],Integer.parseInt(a[2]))).get();
                    Log.info("FIXTURE @ @ @ @",a[0],a[1],value,r.call("war-stock",Integer.parseInt(a[2])));return;
                }
                if(a[0].equals("report")){
                    for(int team=0;team<2;team++)Log.info("REPORT @ @",team,game.war.exp.status(team));
                    return;
                }
                if(a[0].equals("send")){
                    for(Player p:game.multi.players())if(game.war.side(p)==Integer.parseInt(a[1])){
                        String cmd=String.join(" ",Arrays.copyOfRange(a,2,a.length));Log.info("RESULT @",game.war.command(p,cmd));return;
                    }
                    throw new IllegalStateException("unknown side");
                }
                if(a[0].equals("terminal")){
                    Room r=game.war.open(SectorPresets.planetaryTerminal.sector,false,0,"stage");
                    try(SectorBatch batch=new SectorBatch(Collections.singleton(r))){
                        if(r.link!=null)r.call("test-army","terminal",1);
                        else r.executor.submit(()->r.loader.loadClass("coopcampaign.Fixture").getMethod("army",String.class,int.class).invoke(null,"terminal",1)).get();
                        if(r.refreshMask()!=1)throw new IllegalStateException("Terminal must be yellow");
                    }
                    Log.info("FIXTURE terminal");return;
                }
                if(a[0].equals("simultaneous")){
                    try(SectorBatch batch=new SectorBatch(game.war.rooms.values())){
                        for(Room r:batch.members){
                            for(int team:new int[]{0,1}){
                                if(r.link!=null)r.call("test-destroy",team);
                                else r.executor.submit(()->r.loader.loadClass("coopcampaign.Fixture").getMethod("destroy",int.class).invoke(null,team)).get();
                            }
                            r.refreshMask();
                        }
                    }
                    Log.info("FIXTURE simultaneous");return;
                }
                if(a[0].equals("destroy")){
                    int side=Integer.parseInt(a[1]);
                    for(Sector s:new ArrayList<>(game.war.owners.keySet()))if(game.war.owns(s,side))game.war.open(s,s==game.war.first,side,"shard");
                    for(Room r:game.war.rooms.values())if(r.link!=null)r.call("test-destroy",side);else r.executor.submit(()->{
                        r.loader.loadClass("coopcampaign.Fixture").getMethod("destroy",int.class).invoke(null,side);
                        return null;
                    }).get();
                    Log.info("FIXTURE destroyed");return;
                }
                if(a[0].equals("fill")){
                    Room r=game.war.rooms.get(game.war.first);
                    for(int side=0;side<2;side++){
                        Map<String,Integer> m=new HashMap<>();
                        for(String item:new String[]{"copper","lead","silicon","graphite","titanium","thorium"})m.put(item,3000);
                        r.call("war-give",side,m);
                    }
                    Log.info("FIXTURE filled @",r.call("war-stock",0));return;
                }
                Room r=game.multi.rooms.get(Planets.serpulo.sectors.get(Integer.parseInt(a[1])));
                if(a[0].equals("delay")){
                    r.executor.execute(()->{try{Thread.sleep(2100);}catch(InterruptedException ex){Thread.currentThread().interrupt();}});
                }else if(a[0].equals("launch")){
                    int n=Integer.parseInt(a[2]);
                    if(r==null)launch(n);
                    else if(r.link!=null)r.call("test-launch",n);
                    else r.executor.submit(()->{r.loader.loadClass("coopcampaign.Fixture").getMethod("launch",int.class).invoke(null,n);return null;}).get();
                }else if(a[0].equals("stock")){
                    Log.info("STOCK @",r==null?state.rules.defaultTeam.items().get(Items.copper):r.stock().get(Items.copper));return;
                }
                Log.info("FIXTURE @",a[0]);
            }catch(Exception e){Log.err(e);}
        });
    }
    public static String army(String op,int side){
        mindustry.game.Team t=side==0?mindustry.game.Team.sharded:mindustry.game.Team.crux;
        if(op.equals("lose"))destroy(side);
        if(op.equals("terminal")){
            mindustry.world.Tile at=t.core().tile;
            destroy(side);
            at.setBlock(Blocks.coreShard,mindustry.game.Team.sharded);
        }
        if(op.startsWith("army:")){
            String[] values=op.split(":");
            UnitType type=content.unit(values[1]);
            int count=Integer.parseInt(values[2]),old=state.rules.unitCap;
            try{
                state.rules.unitCap=old+count+Groups.unit.size();
                for(int n=0;n<count;n++){
                    Unit u=type.spawn(t,t.core().x,t.core().y);
                    u.flag=1000+n;u.health=u.maxHealth*.75f;
                }
            }finally{state.rules.unitCap=old;}
        }
        if(op.equals("forces")){
            for(int n=0;n<4;n++)UnitTypes.flare.spawn(t,t.core().x,t.core().y).health=63;
        }
        if(op.equals("occupy")){
            Battle trial=new Battle(Planets.serpulo.getStartSector(),false,0L);
            Beachhead.Survey survey=trial.beach.new Survey(side,5,true);
            outer:for(int x=20;x<world.width()-20;x++)for(int y=20;y<world.height()-20;y++){
                if(!survey.safe(x,y,false))continue;
                for(Unit u:Groups.unit)if(u.team==t&&!u.isPlayer()&&u.type.flying&&!u.spawnedByCore){
                    u.set(world.tile(x-10,y));break outer;
                }
            }
        }
        if(op.equals("wipe")){
            List<Unit> remove=new ArrayList<>();
            for(Unit u:Groups.unit)if(u.team==t&&!u.spawnedByCore)remove.add(u);
            for(Unit u:remove)Call.unitDespawn(u);
        }
        if(op.equals("block")||op.equals("clear")){
            for(int x=2;x<world.width();x+=4)for(int y=2;y<world.height();y+=4){
                mindustry.world.Tile tile=world.tile(x,y);
                if(op.equals("block")&&tile.block()==Blocks.air)tile.setBlock(Blocks.conveyor,t);
                if(op.equals("clear")&&tile.block()==Blocks.conveyor&&tile.team()==t)tile.remove();
            }
        }
        int units=0,belt=0;float hp=0;
        for(Unit u:Groups.unit)if(u.team==t&&!u.spawnedByCore){units++;hp+=u.health;}
        for(Building z:t.data().buildings)if(z.block==Blocks.conveyor)belt++;
        int flags=0;
        Map<String,Integer> counts=new TreeMap<>();
        for(Unit u:Groups.unit)if(u.team==t&&!u.spawnedByCore){
            counts.merge(u.type.name,1,Integer::sum);
            if(u.flag>=1000&&u.flag<100000)flags++;
        }
        return "units="+units+" hp="+hp+" belts="+belt+" core="+(t.core()!=null)+" buildings="+t.data().buildings.size+
            " flags="+flags+" rulesCap="+state.rules.unitCap+" counts="+counts;
    }
    public static void destroy(int side){
        mindustry.game.Team t=side==0?mindustry.game.Team.sharded:mindustry.game.Team.crux;
        while(t.core()!=null)t.core().tile.remove();
    }
    public static void launch(int n){
        LaunchPayload x=LaunchPayload.create();x.team=state.rules.defaultTeam;x.stacks.add(new ItemStack(Items.copper,n));x.lifetime=2f;x.add();
    }
}
