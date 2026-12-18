package coopcampaign;

import arc.*;
import arc.files.Fi;
import arc.util.Log;
import mindustry.content.*;
import mindustry.game.*;
import mindustry.io.SaveIO;
import mindustry.mod.Plugin;
import mindustry.server.ServerControl;
import mindustry.type.Sector;
import mindustry.world.*;
import mindustry.world.blocks.environment.Floor;
import java.util.*;
import static mindustry.Vars.*;

/** Disposable server only. Audit the modified map without using the planner's path or cost map. */
public final class TerrainCheck extends Plugin{
    public void init(){
        ServerControl host=(ServerControl)Core.app.getListeners().find(l->l instanceof ServerControl);
        host.handler.register("terrain","<count>","test",args->{
            try{
                int count=Integer.parseInt(args[0]);
                for(int i=0;i<12;i++)synthetic(i);
                List<Sector> choices=new ArrayList<>();
                for(Sector s:Planets.serpulo.sectors)if(s.preset==null&&!s.hasEnemyBase()&&s.getSize()>=150)choices.add(s);
                Collections.shuffle(choices,new Random(14561));
                count=Math.min(count,choices.size());
                for(int i=0;i<count;i++){
                    Sector s=choices.get(i);
                    logic.reset();
                    Fi file=dataDirectory.child("terrain-check-"+s.id+".msav");
                    Battle b=new Battle(s,false,777L+i);
                    b.init(file,true,0,"shard","*","*");
                    verify();
                    if(i%10==0){
                        // Simulate an existing player building on the generated road. Reload must preserve it.
                        int x=world.width()/2,y=world.height()/2;
                        world.tile(x,y).setBlock(Blocks.conveyor,Team.sharded);
                        SaveIO.save(file);
                        logic.reset();
                        new Battle(s,false,12L).init(file,true,0,"shard","*","*");
                        require(world.tile(x,y).block()==Blocks.conveyor,"overwrote saved building");
                        world.tile(x,y).remove();verify();
                    }
                    Log.info("TERRAIN OK @ @",i,s.id);
                }
                Log.info("TERRAIN PASS 12 synthetic, @/@ natural",count,choices.size());
            }catch(Throwable e){Log.err(e);Log.info("CHECK FAILED @",e.toString());}
        });
        Log.info("TERRAIN READY");
    }
    static void require(boolean value,String error){if(!value)throw new AssertionError(error);}
    static void synthetic(int i){
        logic.reset();
        int w=i<4?150:i<8?203:316,h=i<4?150:i<8?157:225;
        state.rules=new Rules();state.rules.pvp=true;state.rules.waves=false;
        state.rules.enemyCoreBuildRadius=8*22;
        world.loadGenerator(w,h,tiles->{
            tiles.fill();
            for(Tile t:tiles){
                int d=Math.max(Math.abs(t.x-w/2),Math.abs(t.y-h/2));
                boolean lake=i%4==1||i%4==2&&d>6&&d<40;
                t.setFloor((Floor)(lake?Blocks.deepwater:Blocks.stone));
                if(i%4==0||i%4==3&&d>9&&d<34)t.setBlock(Blocks.stoneWall);
            }
        });
        Battle b=new Battle(Planets.serpulo.getStartSector(),false,986L+i);
        new DuelTerrain(b.random).generate(b);
        verify();
        if(i%4>=2)require(reachableOutside(w/2,h/2,42),"isolated central island");
        Log.info("SYNTHETIC OK @",i);
    }
    static boolean reachableOutside(int x,int y,int radius){
        int w=world.width(),h=world.height();
        boolean[] seen=new boolean[w*h];int[] q=new int[w*h],step={1,-1,w,-w};
        q[0]=x+y*w;seen[q[0]]=true;
        for(int k=0,n=1;k<n;k++){
            int p=q[k];
            if(Math.max(Math.abs(p%w-x),Math.abs(p/w-y))>=radius)return true;
            for(int d:step)if(!seen[p+d]){
                seen[p+d]=true;Tile t=world.tile((p+d)%w,(p+d)/w);
                if(t.block()==Blocks.air&&t.floor().hasSurface())q[n++]=p+d;
            }
        }
        return false;
    }
    static void verify(){
        int w=world.width(),h=world.height();
        Tile a=Team.sharded.core().tile,b=Team.crux.core().tile;
        require(Math.hypot(a.x-b.x,a.y-b.y)>=Math.max(60,.48*Math.min(w,h)),"separation");
        require(a.x+b.x==2*(w/2)&&a.y+b.y==2*(h/2),"unequal distance");
        for(Team team:new Team[]{Team.sharded,Team.crux}){
            Tile c=team.core().tile;
            int copper=0,lead=0,coal=0,sand=0;
            for(int x=c.x-14;x<=c.x+14;x++)for(int y=c.y-14;y<=c.y+14;y++){
                Tile t=world.tile(x,y);
                require(t.build!=null?t.team()==team:belt(team,x,y),"pad "+x+","+y);
                if(t.overlay()==Blocks.oreCopper)copper++;
                if(t.overlay()==Blocks.oreLead)lead++;
                if(t.overlay()==Blocks.oreCoal)coal++;
                if(t.floor()==Blocks.sand)sand++;
            }
            require(copper==25&&lead==25&&coal==25&&sand==40,"starting resources");
            // Flood from center using 5x5 squares, no diagonal corner shortcuts.
            boolean[] seen=new boolean[w*h];int[] q=new int[w*h],step={1,-1,w,-w};
            int mid=(h/2)*w+w/2;
            require(wide(team,mid),"center blocked");
            seen[mid]=true;q[0]=mid;
            boolean reached=false;
            for(int k=0,n=1;k<n;k++){
                int p=q[k];
                if(Math.max(Math.abs(p%w-c.x),Math.abs(p/w-c.y))<=8){reached=true;break;}
                for(int d:step)if(!seen[p+d]){
                    seen[p+d]=true;
                    if(wide(team,p+d))q[n++]=p+d;
                }
            }
            require(reached,"sealed base "+c);
        }
    }
    static boolean wide(Team team,int p){
        int x=p%world.width(),y=p/world.width();
        if(x<3||y<3||x+3>=world.width()||y+3>=world.height())return false;
        for(int dx=-2;dx<=2;dx++)for(int dy=-2;dy<=2;dy++)if(!belt(team,x+dx,y+dy))return false;
        return true;
    }
    static boolean belt(Team team,int x,int y){
        Tile t=world.tile(x,y);
        return t.block()==Blocks.air&&t.floor().hasSurface()&&t.floor().damageTaken<=0&&
            Build.validPlace(Blocks.conveyor,team,x,y,0);
    }
}
