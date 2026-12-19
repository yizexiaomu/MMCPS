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
import mindustry.world.Tile;
import mindustry.world.blocks.environment.Floor;
import java.util.*;
import java.util.function.Function;
import static mindustry.Vars.*;

/** Test-only fixed arena, actual headless PvP simulation. No test hook in the production worker. */
public class AssaultTrial extends Plugin{
    private final CampaignPlugin plugin=new CampaignPlugin();
    public void init(){
        plugin.init();
        dataDirectory.child("campaign-workers").mkdirs();
        CampaignServer game=(CampaignServer)Core.app.getListeners().find(l->l instanceof CampaignServer);
        ServerControl server=(ServerControl)Core.app.getListeners().find(l->l instanceof ServerControl);
        server.handler.register("trial","<type> <count> <seed> <layout>","test",a->{
            try(Room r=new Room(game,Planets.serpulo.getStartSector())){
                r.battle(r.stage,false,42L,false,0,"stage","*","*");
                String result=r.executor.submit(()->(String)r.loader.loadClass("coopcampaign.AssaultTrial")
                    .getMethod("exercise",Function.class,String[].class).invoke(null,r.entry,a)).get();
                Log.info("TRIAL @",result);
            }catch(Exception ex){Log.err(ex);Log.info("TRIAL ERROR");}
        });
    }
    public static String exercise(Function<Object[],Object> lane,String[] args){
        int count=Integer.parseInt(args[1]),seed=Integer.parseInt(args[2]);
        Mathf.rand.setSeed(seed);
        Team atk=Team.sharded,def=Team.crux;
        int x=world.width()/2,y=world.height()/2;
        for(int i=x-58;i<=x+33;i++)for(int j=y-28;j<=y+28;j++){
            Tile t=world.tile(i,j);t.setBlock(Blocks.air);t.setFloor((Floor)Blocks.stone);t.clearOverlay();
        }
        boolean deep=args[3].equals("deep");
        world.tile(x+16,y).setBlock(deep?Blocks.coreNucleus:Blocks.coreShard,def);
        List<Building> turrets=new ArrayList<>();
        for(int i=0;i<12;i++){
            Tile tile=world.tile(x+3*(i/6),y+(i%6)*4-10);
            tile.setBlock(Blocks.scatter,def);turrets.add(tile.build);
        }
        if(deep)for(int i=0;i<12;i++){
            Tile tile=world.tile(x-8+4*(i/6),y+(i%6)*4-10);
            tile.setBlock(Blocks.cyclone,def);turrets.add(tile.build);
        }
        // Isolate combat from the transport cap. No free health, damage or invulnerability.
        state.rules.unitCap=128;
        for(int n=0;n<10;n++)lane.apply(new Object[]{"tick",1f,"1,0,admin",1f,true});
        int width=Math.min(8,count);
        for(int i=0;i<count;i++){
            Unit u=content.unit(args[0]).spawn(atk,(x-32-2*(i/width))*8,(y+(i%width)*2-width+1)*8);
            u.command().commandPosition(new Vec2((x+16)*8,y*8));
        }
        int live=0,standing=0,frames=0;
        for(int frame=0;frame<1200;frame++){
            for(Building z:turrets)if(z.isValid()){
                mindustry.type.Item item=z.block==Blocks.cyclone?Items.surgeAlloy:Items.metaglass;
                if(z.acceptItem(null,item))z.handleItem(null,item);
            }
            lane.apply(new Object[]{"tick",1f,"1,0,admin",1f,true});
            frames++;
            live=standing=0;
            for(Unit u:Groups.unit)if(u.team==atk&&u.isValid())live++;
            for(Building z:turrets)if(z.isValid())standing++;
            if(live==0||def.core()==null)break;
        }
        return args[3]+" "+args[0]+" n="+count+" seed="+seed+" survivors="+live+" guns="+standing+" core="+(def.core()!=null)+" ticks="+frames;
    }
}
