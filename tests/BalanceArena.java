package coopcampaign;
import arc.Core;
import arc.math.Mathf;
import arc.math.geom.Vec2;
import arc.util.Log;
import mindustry.content.*;
import mindustry.game.Team;
import mindustry.gen.*;
import mindustry.mod.Plugin;
import mindustry.server.ServerControl;
import mindustry.type.Item;
import mindustry.world.*;
import mindustry.world.blocks.environment.Floor;
import java.util.*;
import java.util.function.Function;
import static mindustry.Vars.*;

/** Synthetic battlegrounds using the stock engine in disposable PvP workers. */
public class BalanceArena extends Plugin{
    final CampaignPlugin plugin=new CampaignPlugin();
    public void init(){
        plugin.init();
        dataDirectory.child("campaign-workers").mkdirs();
        CampaignServer game=(CampaignServer)Core.app.getListeners().find(l->l instanceof CampaignServer);
        ServerControl server=(ServerControl)Core.app.getListeners().find(l->l instanceof ServerControl);
        server.handler.register("arena","<line> <army> <approach> <seed> <team>","test",a->{
            try(Room r=new Room(game,Planets.serpulo.getStartSector())){
                r.battle(r.stage,false,42L,false,0,"stage","*","*");
                String result=r.executor.submit(()->(String)r.loader.loadClass("coopcampaign.BalanceArena")
                    .getMethod("fight",Function.class,String[].class).invoke(null,r.entry,a)).get();
                Log.info("ARENA @",result);
            }catch(Exception ex){Log.err(ex);Log.info("ARENA ERROR");}
        });
    }
    public static String fight(Function<Object[],Object> lane,String[] a){
        String defense=a[0],plan=a[2];
        Mathf.rand.setSeed(Integer.parseInt(a[3]));
        Team atk=a[4].equals("yellow")?Team.sharded:Team.crux,def=atk==Team.sharded?Team.crux:Team.sharded;
        int x=world.width()/2,y=world.height()/2;
        for(int i=x-78;i<=x+78;i++)for(int j=y-78;j<=y+78;j++){
            Tile tile=world.tile(i,j);tile.setBlock(Blocks.air);tile.setFloor((Floor)Blocks.stone);tile.clearOverlay();
        }
        world.tile(x,y).setBlock(Blocks.coreNucleus,def);
        Map<Building,Item> guns=new LinkedHashMap<>();
        List<Building> walls=new ArrayList<>();
        boolean ring=defense.startsWith("ring"),bunker=defense.equals("bunker");
        if(!defense.equals("bare")){
            int total=defense.equals("aa")||defense.equals("salvo")?12:24;
            for(int i=0;i<total;i++){
                int offset=(i%6)*4-10,dx=4*(i/6)-24,dy=offset;
                if(ring){
                    int d=i/6;
                    dx=d==0?-16:d==2?16:offset;
                    dy=d==1?-16:d==3?16:offset;
                }
                Block block=defense.startsWith("spectre")?Blocks.spectre:
                    defense.equals("mixed")?(i<12?Blocks.spectre:Blocks.cyclone):
                    defense.equals("burst")?(i<12?Blocks.swarmer:Blocks.fuse):
                    defense.equals("aa")?Blocks.scatter:defense.equals("salvo")?Blocks.salvo:
                    ring?(i%2==0?Blocks.cyclone:Blocks.scatter):
                    (i<12?Blocks.cyclone:Blocks.scatter);
                Tile at=world.tile(x+dx,y+dy);at.setBlock(block,def);
                guns.put(at.build,block==Blocks.scatter?Items.metaglass:
                    block==Blocks.salvo||block==Blocks.spectre||block==Blocks.fuse?Items.thorium:Items.surgeAlloy);
            }
            if(bunker)for(int j=-17;j<=17;j+=2){
                Tile t=world.tile(x-28,y+j);t.setBlock(Blocks.thoriumWallLarge,def);walls.add(t.build);
            }
        }
        state.rules.unitCap=512;
        if(defense.equals("ringpatrol"))for(int i=0;i<8;i++)UnitTypes.antumbra.spawn(def,(x-6)*8,(y-7+2*i)*8);
        for(Building z:guns.keySet())if(!z.isValid())throw new AssertionError("Bad placement");
        for(int n=0;n<12;n++)lane.apply(new Object[]{"tick",1f,"1,0,admin",1f,true});
        List<String> units=new ArrayList<>();
        for(String part:a[1].split("\\+")){
            String[] p=part.split(":");
            for(int j=0;j<Integer.parseInt(p[1]);j++)units.add(p[0]);
        }
        int sent=0,alive=0,ticks=0,hits=0,cooling=0;
        float closest=Float.MAX_VALUE,coreHealth=def.core().health;
        int duration=1800;
        for(int frame=0;frame<duration;frame++){
            int waves=plan.equals("waves")?4:1;
            if(frame%180==0&&frame/180<waves){
                int last=(frame/180+1)*units.size()/waves;
                int row=0;
                while(sent<last){
                    int heading=plan.equals("rear")?2:plan.equals("side")?1:plan.equals("split")?sent%4:0;
                    int n=plan.equals("split")?row/4:row;
                    int dist=48+2*(n/8),offset=2*(n%8)-7;
                    int sx=x+(heading==0?-dist:heading==2?dist:offset),sy=y+(heading==1?-dist:heading==3?dist:offset);
                    Unit u=content.unit(units.get(sent)).spawn(atk,sx*8,sy*8);
                    if(!u.isValid())throw new AssertionError("Invalid unit "+units.get(sent));
                    u.command().commandPosition(new Vec2(x*8,y*8));sent++;row++;
                }
            }
            if(!defense.equals("empty")&&(!defense.equals("cut")||frame<25)&&(!defense.equals("ration")||frame%90==0)){
                for(Map.Entry<Building,Item> e:guns.entrySet()){
                    Building z=e.getKey();
                    if(z.isValid()&&z.acceptItem(null,e.getValue())){z.handleItem(null,e.getValue());hits++;}
                    if(defense.equals("spectreCold")&&z.isValid()&&z.acceptLiquid(null,Liquids.cryofluid)){
                        z.handleLiquid(null,Liquids.cryofluid,1f);cooling++;
                    }
                }
            }
            lane.apply(new Object[]{"tick",1f,"1,0,admin",1f,true});ticks++;
            alive=0;
            for(Unit u:Groups.unit)if(u.team==atk&&u.isValid()){alive++;closest=Math.min(closest,u.dst(x*8,y*8)/8f);}
            if(def.core()==null||alive==0&&sent==units.size())break;
        }
        int standing=0,wallCount=0,patrol=0;
        for(Building z:guns.keySet())if(z.isValid())standing++;
        for(Building z:walls)if(z.isValid())wallCount++;
        for(Unit u:Groups.unit)if(u.team==def&&u.isValid())patrol++;
        if(!guns.isEmpty()&&!defense.equals("empty")&&hits==0)throw new AssertionError("No ammo accepted");
        if(defense.equals("spectreCold")&&cooling==0)throw new AssertionError("No coolant accepted");
        return "sent="+sent+" alive="+alive+" guns="+standing+" walls="+wallCount+" patrol="+patrol+
            " hpPct="+(def.core()==null?0:Math.round(100*def.core().health/coreHealth))+
            " fallen="+(def.core()==null?1:0)+" ticks="+ticks+" nearest="+Math.round(closest)+" ammo="+hits;
    }
}
