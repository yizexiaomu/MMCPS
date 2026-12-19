package coopcampaign;

import arc.Core;
import arc.util.Log;
import mindustry.content.*;
import mindustry.game.Team;
import mindustry.gen.*;
import mindustry.mod.Plugin;
import mindustry.server.ServerControl;
import mindustry.world.*;
import mindustry.world.blocks.environment.Floor;
import java.util.*;
import static mindustry.Vars.*;

/** Test-only worker. Exercise the production site survey and order lifecycle on controlled terrain. */
public class LandingTrial extends Plugin{
    public void init(){
        new CampaignPlugin().init();
        dataDirectory.child("campaign-workers").mkdirs();
        CampaignServer game=(CampaignServer)Core.app.getListeners().find(l->l instanceof CampaignServer);
        ServerControl server=(ServerControl)Core.app.getListeners().find(l->l instanceof ServerControl);
        server.handler.register("landingtest","","test",a->{
            try(Room r=new Room(game,Planets.serpulo.getStartSector())){
                r.battle(r.stage,false,42L,false,0,"stage","*","*");
                String result=r.executor.submit(()->(String)r.loader.loadClass("coopcampaign.LandingTrial")
                    .getMethod("run").invoke(null)).get();
                Log.info("SITES @",result);
            }catch(Exception ex){Log.err(ex);Log.info("SITES ERROR");}
        });
    }
    static Map<String,String> order(){
        Map<String,String> v=new LinkedHashMap<>();
        String[] entries={"mode=assault","id=raid1","side=0","core=shard","kit=guard","hold=5","timeout=60","pilots=0","dir=auto","limit=8"};
        for(String entry:entries){String[] p=entry.split("=");v.put(p[0],p[1]);}
        return v;
    }
    static void check(boolean ok,String label){
        if(!ok)throw new AssertionError(label);
    }
    static void square(int x,int y,int r,Block floor){
        for(int dx=-r;dx<=r;dx++)for(int dy=-r;dy<=r;dy++)world.tile(x+dx,y+dy).setFloor((Floor)floor);
    }
    public static String run(){
        Battle trial=new Battle(Planets.serpulo.getStartSector(),false,0L);
        trial.setTech(0,"*");trial.setTech(1,"*");
        Beachhead h=trial.beach;
        Team t=Team.sharded,opp=Team.crux;
        int x=world.width()/2,y=world.height()/2;
        for(Tile k:world.tiles){k.setBlock(Blocks.air);k.setFloor((Floor)Blocks.deepwater);k.clearOverlay();}
        Tile pad=world.tile(x,y);
        List<String> air=Collections.singletonList("flare:50:0:0:13");
        List<String> ground=Collections.singletonList("dagger:50:0:0:14");
        check(h.new Survey(0,5,true).choose("auto")==null,"all water");
        check(h.slots(ground,t,null,"auto",5,8,true)==null,"no land slots");
        for(String dir:Beachhead.directions){
            List<Tile> slots=h.slots(air,t,null,dir,5,8,true);
            check(slots!=null&&Beachhead.directions[Beachhead.direction(slots.get(0).x,slots.get(0).y)].equals(dir),"air bearing "+dir);
        }
        square(x,y,5,Blocks.stone);
        Beachhead.Survey only=h.new Survey(0,5,true);
        check(only.safe(x,y,true)&&!only.safe(x+1,y,true),"one legal site");
        h.rnd.setSeed(123);
        int missed=0;
        for(int i=0;i<32;i++)if(only.choose("auto")!=pad)missed++;
        square(x,y,40,Blocks.stone);
        Tile turret=world.tile(x+14,y);
        for(Block block:new Block[]{Blocks.scatter,Blocks.segment,Blocks.parallax,Blocks.duo,Blocks.salvo}){
            turret.setBlock(block,opp);
            Beachhead.Survey survey=h.new Survey(0,5,false);
            boolean safe=survey.safe(x,y,false),aa=survey.covered(survey.aa,x,y);
            if(block==Blocks.scatter)check(safe&&aa,"air defense");
            if(block==Blocks.duo||block==Blocks.salvo)check(!safe,"empty armed gun");
            if(block==Blocks.segment){segment=safe;interceptAA=aa;}
            if(block==Blocks.parallax){tractor=safe;check(aa,"tractor anti-air");}
            turret.remove();
        }
        turret.setBlock(Blocks.conveyor,opp);
        check(h.new Survey(0,5,false).safe(x,y,false)&&!h.new Survey(0,5,false).safe(x,y,true),"building separation");
        turret.remove();
        Tile enemyCore=world.tile(x+26,y);
        enemyCore.setBlock(Blocks.coreShard,opp);
        check(!h.new Survey(0,5,false).safe(x,y,false),"enemy core");
        enemyCore.remove();
        state.rules.unitCap=50;
        Unit worker=UnitTypes.mono.spawn(opp,(x+10)*8,y*8);
        check(!h.new Survey(0,5,false).safe(x,y,false),"nearby enemy");
        worker.remove();
        Unit u=UnitTypes.flare.spawn(t,(x+12)*8,y*8);
        Unit leftover=UnitTypes.flare.spawn(t,(x-12)*8,y*8);
        h.resume(order());h.roster.add(u);h.claim=pad;h.held=285;h.age=14;h.tick();
        check(h.signal==1,"control complete");
        pad.setBlock(Blocks.conveyor,opp);
        check(!h.finish(true,Collections.emptyMap())&&h.signal==0&&h.held==0&&pad.block()==Blocks.conveyor&&t.core()==null,"last moment obstruction");
        pad.remove();
        h.claim=pad;h.held=120;h.age=29;u.set((x+39)*8,y*8);h.tick();
        check(h.held==0&&h.claim!=pad,"left area, leftover must not count");
        u.set((x+12)*8,y*8);
        h.claim=pad;h.held=150;h.age=44;turret.setBlock(Blocks.salvo,opp);h.tick();
        check(h.held==0,"hostile gun interrupts");turret.remove();
        h.age=h.timeout-1;h.tick();
        check(h.signal==-1,"timed out");
        Map<String,String> expired=h.snapshot();
        Beachhead restored=new Beachhead(trial);
        restored.resume(expired);
        check(restored.signal==-1,"timeout preserved by reload");
        boolean lateShrink=(Boolean)h.command("war-shrink",0,new Object[]{"war-shrink",0,Collections.emptyMap()});
        check(h.finish(false,Collections.emptyMap())&&!u.isValid()&&leftover.isValid(),"withdraw only expedition");
        h.resume(order());h.age=14;h.tick();
        check(h.signal==-1,"only old units left");h.finish(false,Collections.emptyMap());
        h.resume(order());
        Unit lost=UnitTypes.flare.spawn(t,(x+15)*8,y*8);
        h.roster.add(lost);lost.remove();
        Map<String,String> relief=order();relief.put("mode","relief");relief.put("raid","raid1");
        boolean resurrect=h.receive(0,relief,air,Collections.emptyMap()).equals("ok");
        h.finish(false,Collections.emptyMap());
        h.resume(order());h.roster.add(leftover);h.claim=pad;
        h.held=h.goal-15;h.age=14;h.tick();
        check(h.signal==1&&h.finish(true,Collections.singletonMap("copper",23)),"safe landing");
        check(t.core()!=null&&t.items().get(Items.copper)==23&&leftover.isValid(),"survivor and cargo");
        Map<String,String> supply=order();supply.put("mode","supply");
        check(!h.receive(0,supply,Collections.emptyList(),Collections.singletonMap("copper",t.core().storageCapacity)).equals("ok")
            &&t.items().get(Items.copper)==23,"full storage");
        check(h.receive(0,supply,Collections.emptyList(),Collections.singletonMap("copper",t.core().storageCapacity-23)).equals("ok")
            &&t.items().get(Items.copper)==t.core().storageCapacity,"exact capacity");
        check(!h.receive(0,supply,Collections.nCopies(9,air.get(0)),Collections.emptyMap()).equals("ok"),"supply batch bound");
        check(h.eligible(leftover,t)&&!h.eligible(leftover,opp),"team boundary");
        trial.setTech(0,"core-shard");
        check(!h.eligible(leftover,t),"locked unit");trial.setTech(0,"*");
        leftover.stack.set(Items.copper,1);check(!h.eligible(leftover,t),"freight");leftover.stack.amount=0;
        leftover.spawnedByCore=true;check(!h.eligible(leftover,t),"core unit");leftover.spawnedByCore=false;
        Unit boat=UnitTypes.risso.spawn(t,pad.x*8,pad.y*8);
        check(boat.isValid()&&!h.eligible(boat,t),"naval unit");boat.remove();
        Unit alpha=UnitTypes.alpha.spawn(t,pad.x*8,pad.y*8);
        check(alpha.isValid()&&!h.eligible(alpha,t),"loaned unit");alpha.remove();
        check(h.pack(t,Collections.singletonMap("flare",2))==null&&leftover.isValid(),"failed reservation");
        check(h.pack(t,Collections.singletonMap("flare",1)).size()==1,"exact reservation");
        check(h.slots(Arrays.asList(air.get(0),ground.get(0)),t,null,"north",5,8,true)==null,"blocked bearing");
        for(Tile k:world.tiles)if(k.build==null)k.setFloor((Floor)Blocks.stone);
        List<Tile> mixed=h.slots(Arrays.asList(air.get(0),ground.get(0)),t,null,"north",5,8,true);
        check(mixed!=null&&mixed.get(0)!=mixed.get(1)&&mixed.get(1).floor().hasSurface(),"mixed air and land");
        return "misses="+missed+" segmentSafe="+segment+" interceptAA="+interceptAA+" tractorSafe="+tractor+
            " lateShrink="+lateShrink+" resurrect="+resurrect+" controls=passed";
    }
    static boolean segment,interceptAA,tractor;
}
