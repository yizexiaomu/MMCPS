package coopcampaign;
import arc.*;
import arc.util.*;
import mindustry.content.*;
import mindustry.gen.*;
import mindustry.mod.Plugin;
import mindustry.type.*;
import mindustry.game.Team;
import mindustry.world.*;
import mindustry.world.blocks.sandbox.ItemSource.ItemSourceBuild;
import mindustry.server.ServerControl;
import mindustry.world.blocks.campaign.LandingPad.LandingPadBuild;
import mindustry.world.blocks.campaign.LaunchPad.LaunchPadBuild;
import mindustry.game.EventType.*;
import java.util.*;
import static mindustry.Vars.*;

/** Compiled only into an isolated copy of the mod, never the release. */
public class Scenario extends Plugin{
    private final CampaignPlugin target=new CampaignPlugin();
    public void init(){
        target.init();
        CampaignServer game=(CampaignServer)Core.app.getListeners().find(l->l instanceof CampaignServer);
        ServerControl host=(ServerControl)Core.app.getListeners().find(l->l instanceof ServerControl);
        host.handler.register("scenario","<operation> [args...]","test only",args->{
            String[] a=String.join(" ",args).split(" ");
            try{
                if(a[0].equals("preview")){
                    Room r=game.multi.rooms.get(game.resolve(Planets.serpulo,a[1]));
                    r.observe();
                    Log.info("PREVIEW @",r.displayStock().get(Items.copper));return;
                }
                if(a[0].equals("grace")){
                    Parallel hub=game.multi;
                    Room room=hub.rooms.get(game.resolve(Planets.serpulo,a[1]));
                    boolean occupied=room.wasOccupied,fighting=room.fighting;
                    long empty=room.emptySince;
                    try{
                        room.wasOccupied=true;room.fighting=true;room.emptySince=Time.millis();
                        if(hub.life.eligible(room))throw new AssertionError("evicted before next scheduler poll");
                        room.emptySince-=(hub.life.grace+1)*1000L;
                        if(!hub.life.eligible(room))throw new AssertionError("grace did not expire");
                    }finally{room.wasOccupied=occupied;room.fighting=fighting;room.emptySince=empty;}
                    Log.info("GRACE PASS");return;
                }
                if(a[0].equals("cooldown")){
                    Parallel hub=game.multi;
                    Sector target=game.resolve(Planets.serpulo,a[1]);
                    Room origin=hub.rooms.get(game.resolve(Planets.serpulo,a[2]));
                    if(!hub.life.sleeping.contains(target)||origin==null)throw new AssertionError("missing test worlds");
                    mindustry.net.NetConnection c=new mindustry.net.NetConnection("127.0.0.1"){
                        public void send(Object o,boolean reliable){}
                        public void close(){}
                    };
                    Player p=Player.create();p.con=c;c.player=p;c.hasConnected=true;
                    hub.moved.put(c,new Parallel.Visit(origin,-1));hub.lastMove.put(c,Time.millis());
                    try{
                        String result=hub.join(p,target);
                        if(!result.contains("正在切换")||!hub.life.sleeping.contains(target)||hub.live(target))
                            throw new AssertionError("rejected transfer changed residency: "+result);
                    }finally{hub.moved.remove(c);hub.lastMove.remove(c);}
                    Log.info("COOLDOWN PASS");return;
                }
                if(a[0].equals("failcharge")){
                    Room r=game.multi.rooms.get(game.resolve(Planets.serpulo,a[1]));
                    java.lang.reflect.Field entry=Room.class.getDeclaredField("entry");entry.setAccessible(true);
                    java.util.function.Function<Object[],Object> fn=r.entry;
                    java.nio.file.Path path=game.saves.ready;
                    java.util.concurrent.atomic.AtomicBoolean once=new java.util.concurrent.atomic.AtomicBoolean(true);
                    entry.set(r,(java.util.function.Function<Object[],Object>)(v->{
                        Object result=fn.apply(v);
                        if(v[0].equals("charge")&&result instanceof Map&&once.getAndSet(false)){
                            try{java.nio.file.Files.createDirectory(path);java.nio.file.Files.createFile(path.resolve("injected"));}
                            catch(java.io.IOException ex){throw new RuntimeException(ex);}
                        }
                        return result;
                    }));
                    Log.info("INJECTED after charge");return;
                }
                if(a[0].equals("history")){
                    game.ops.history.next=0;Log.info("HISTORY DUE");return;
                }
                if(a[0].equals("unlock")){
                    Sector to=game.resolve(Planets.serpulo,a[1]);to.preset.unlock();Log.info("UNLOCK @",to.id);return;
                }
                if(a[0].equals("budget")){
                    Room r=game.multi.rooms.values().iterator().next();
                    r.load=1.2;game.multi.life.next=0;game.multi.life.update(Time.millis());
                    Log.info("BUDGET @",game.multi.life.budget);return;
                }
                if(a[0].equals("open")){
                    calm();
                    for(Item i:content.items())if(i==Items.copper||i==Items.lead||i==Items.silicon||i==Items.graphite||i==Items.titanium)
                        state.rules.defaultTeam.items().set(i,3500);
                    Sector dest=game.resolve(Planets.serpulo,a[1]);
                    if(dest.preset!=null)dest.preset.unlock();
                    String result=game.multi.open(dest);
                    if(!game.multi.rooms.containsKey(dest))throw new IllegalStateException(result);
                    invoke(game.multi.rooms.get(dest),"calm");
                    Log.info("SCENARIO opened @ @",dest.id,result);return;
                }
                if(a[0].equals("sample")){
                    StringBuilder b=new StringBuilder();
                    for(Sector s:game.multi.list())b.append(invoke(game.multi.rooms.get(s),"stat")).append(" ");
                    Runtime j=Runtime.getRuntime();
                    Log.info("SAMPLE @heap=@",b,(j.totalMemory()-j.freeMemory())/1048576);return;
                }
                Sector s=game.resolve(Planets.serpulo,a[1]);
                if(s==null||!game.multi.live(s))throw new IllegalArgumentException("not live "+a[1]);
                String op=a[0]+(a.length>2?" "+String.join(" ",Arrays.copyOfRange(a,2,a.length)):"");
                Log.info("SCENARIO @ @ @",a[0],s.id,invoke(game.multi.rooms.get(s),op));
            }catch(Throwable e){Log.err(e);Log.info("SCENARIO FAILED @",e.toString());}
        });
    }
    static String invoke(Room r,String op)throws Exception{
        if(r==null)return local(op);
        if(r.link!=null)return (String)r.call("test-local",op);
        return r.executor.submit(()->(String)r.loader.loadClass("coopcampaign.Scenario").getMethod("local",String.class).invoke(null,op)).get();
    }
    static void calm(){
        state.rules.waveTimer=false;state.rules.waves=false;state.rules.attackMode=false;
        state.rules.limitMapArea=false;state.rules.disableOutsideArea=false;state.rules.canGameOver=false;state.rules.unitCap=500;
    }
    static void load(){
        calm();
        Team t=state.rules.defaultTeam;
        int rows=0;
        for(int y=5;y<world.height()-5&&rows<24;y+=2)for(int x=5;x+52<world.width()-4&&rows<24;x+=55){
            boolean clear=true;
            for(int k=0;k<52;k++)if(world.tile(x+k,y).build!=null)clear=false;
            if(!clear)continue;
            for(int k=0;k<52;k++){
                Tile tile=world.tile(x+k,y);tile.setFloor(Blocks.stone.asFloor());tile.clearOverlay();
                tile.setBlock(k==0?Blocks.itemSource:k==51?Blocks.itemVoid:Blocks.titaniumConveyor,t,0);
                if(k==0)((ItemSourceBuild)tile.build).outputItem=Items.copper;
            }
            rows++;
        }
        if(rows<24)throw new IllegalStateException("Insufficient rows "+rows);
        pads(new String[]{"factory","2","1"});
        LandingPadBuild receiver=receivers().get(0);
        world.tile(receiver.tile.x+3,receiver.tile.y).setBlock(Blocks.titaniumConveyor,t,0);
        world.tile(receiver.tile.x+4,receiver.tile.y).setBlock(Blocks.itemVoid,t,0);
        Events.run(Trigger.update,()->{
            if(state.isCampaign()&&!state.isPaused()&&receiver.isValid()){
                receiver.liquids.set(Liquids.water,3000);
                if(receiver.arriving!=null&&!inFlight)arrivals++;
                inFlight=receiver.arriving!=null;
            }
        });
        for(int n=0;n<80;n++)UnitTypes.flare.spawn(t,t.core().x+(n%10)*12,t.core().y+(n/10)*12);
    }
    static List<LandingPadBuild> receivers(){
        List<LandingPadBuild> found=new ArrayList<>();
        for(Building b:state.rules.defaultTeam.data().buildings)if(b instanceof LandingPadBuild)found.add((LandingPadBuild)b);
        found.sort(Comparator.comparingInt(Building::pos));
        return found;
    }
    static int sent,turns,arrivals;
    static boolean installed,inFlight;
    static Tile place(Block block,int slot){
        Team team=state.rules.defaultTeam;
        int x=slot>=6?Math.max(8,Math.min(world.width()-8,team.core().tileX()+8*(slot-5))):12+slot*8;
        int y=slot>=6?Math.max(7,team.core().tileY()-4):13;
        while(y<world.height()-6){
            boolean free=true;
            for(int i=x-2;i<=x+3;i++)for(int j=y-2;j<=y+3;j++)if(world.tile(i,j).build!=null)free=false;
            if(free)break;
            y+=8;
        }
        Tile tile=world.tile(x,y);
        for(int i=x-2;i<=x+3;i++)for(int j=y-2;j<=y+3;j++){
            Tile p=world.tile(i,j);p.setFloor(Blocks.stone.asFloor());p.clearOverlay();p.setBlock(Blocks.air);
        }
        tile.setBlock(block,team,0);return tile;
    }
    static void feed(){
        if(installed)return;
        installed=true;
        Events.on(LaunchItemEvent.class,e->sent+=e.stack.amount);
        Events.on(TurnEvent.class,e->turns++);
        Events.run(Trigger.update,()->{
            if(!state.isCampaign()||state.isPaused())return;
            for(Building b:state.rules.defaultTeam.data().buildings)if(b.block==Blocks.advancedLaunchPad){
                b.liquids.set(Liquids.oil,b.block.liquidCapacity);
                if(b.items.total()==0){
                    b.items.add(Items.copper,100);
                    b.produced(Items.copper,100);
                }
            }
        });
    }
    static String pads(String[] a){
        Sector here=state.getSector();
        Team t=state.rules.defaultTeam;
        if(a[0].equals("factory")){
            calm();feed();
            for(int n=0;n<Integer.parseInt(a[1]);n++){
                Tile build=place(Blocks.advancedLaunchPad,n);
                world.tile(build.x+3,build.y).setBlock(Blocks.powerSource,t);
            }
            for(int n=0;n<Integer.parseInt(a[2]);n++){
                LandingPadBuild b=(LandingPadBuild)place(Blocks.landingPad,6+n).build;
                b.config=Items.copper;b.priority=10+n;
            }
        }
        if(a[0].equals("supply"))feed();
        if(a[0].equals("water"))for(LandingPadBuild b:receivers())b.liquids.set(Liquids.water,Float.parseFloat(a[1]));
        if(a[0].equals("empty"))for(LandingPadBuild b:receivers())b.items.clear();
        if(a[0].equals("drain")){
            LandingPadBuild b=receivers().get(0);
            world.tile(b.tile.x+3,b.tile.y).setNet(Blocks.titaniumConveyor,t,0);
            world.tile(b.tile.x+4,b.tile.y).setNet(Blocks.itemVoid,t,0);
        }
        if(a[0].equals("change"))for(LandingPadBuild b:receivers())b.config=content.item(a[1]);
        if(a[0].equals("turn"))universe.runTurn();
        StringBuilder report=new StringBuilder("tick="+(long)state.tick+" legacy="+Compat.legacyPads(here.planet)+" sent="+sent+
            " out="+here.info.getExport(Items.copper)+" in="+here.info.getImportRate(here.planet,Items.copper)+
            " timer="+here.info.importCooldownTimers.get(Items.copper,0f)+" core="+t.items().get(Items.copper)+
            " dest="+(here.info.destination==null?-1:here.info.destination.id)+" turns="+turns);
        for(Building b:t.data().buildings)if(b.block==Blocks.advancedLaunchPad){
            report.append(" power=").append(b.efficiency).append(" charging=").append((int)((LaunchPadBuild)b).launchCounter);break;
        }
        int index=0;
        for(LandingPadBuild b:receivers()){
            report.append(" p").append(index++).append("=").append(b.items.get(Items.copper)).append(",").append(Math.round(b.liquids.get(Liquids.water)))
             .append(",").append(b.priority).append(",").append(b.arriving==null?"-":b.arriving.name).append(",").append(b.arrivingTimer)
             .append(",").append(b.cooldown).append(",").append(b.config==null?"-":b.config.name).append(",").append((int)b.liquidRemoved);
        }
        return report.toString();
    }
    public static String local(String op){
        if(op.startsWith("setstock ")){
            calm();
            for(Item i:content.items())state.rules.defaultTeam.items().set(i,Integer.parseInt(op.split(" ")[1]));
            return "ok";
        }
        if(op.equals("money"))return ""+state.rules.defaultTeam.items().get(Items.copper);
        if(!op.equals("load")&&!op.equals("stat")&&!op.equals("calm"))return pads(op.split(" "));
        Team t=state.rules.defaultTeam;
        if(op.equals("load"))load();
        if(op.equals("calm"))calm();
        int belts=0,occupied=0,units=0;
        for(Building z:t.data().buildings)if(z.block==Blocks.titaniumConveyor){belts++;if(z.items.total()>0)occupied++;}
        for(Unit u:Groups.unit)if(u.team==t&&!u.spawnedByCore)units++;
        return state.getSector().id+":"+(long)state.tick+":"+Groups.player.size()+":"+belts+":"+occupied+":"+units+":"+(state.gameOver||state.isPaused()?0:1)+":"+sent+":"+arrivals;
    }
}
