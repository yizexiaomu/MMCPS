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
                if(a[0].equals("destroy")){
                    int side=Integer.parseInt(a[1]);
                    for(Sector s:new ArrayList<>(game.war.owners.keySet()))if(game.war.owns(s,side))game.war.open(s,s==game.war.first,side,"shard");
                    for(Room r:game.war.rooms.values())r.executor.submit(()->{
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
                    else r.executor.submit(()->{r.loader.loadClass("coopcampaign.Fixture").getMethod("launch",int.class).invoke(null,n);return null;}).get();
                }else if(a[0].equals("stock")){
                    Log.info("STOCK @",r==null?state.rules.defaultTeam.items().get(Items.copper):r.stock().get(Items.copper));return;
                }
                Log.info("FIXTURE @",a[0]);
            }catch(Exception e){Log.err(e);}
        });
    }
    public static void destroy(int side){
        mindustry.game.Team t=side==0?mindustry.game.Team.sharded:mindustry.game.Team.crux;
        while(t.core()!=null)t.core().tile.remove();
    }
    public static void launch(int n){
        LaunchPayload x=LaunchPayload.create();x.team=state.rules.defaultTeam;x.stacks.add(new ItemStack(Items.copper,n));x.lifetime=2f;x.add();
    }
}
