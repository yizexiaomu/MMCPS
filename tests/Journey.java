package coopcampaign;

import arc.*;
import arc.util.*;
import mindustry.content.*;
import mindustry.content.TechTree.TechNode;
import mindustry.entities.Damage;
import mindustry.game.*;
import mindustry.game.EventType.*;
import mindustry.gen.*;
import mindustry.mod.Plugin;
import mindustry.server.ServerControl;
import mindustry.type.*;
import mindustry.world.Tile;
import java.util.*;
import static mindustry.Vars.*;

/** Assisted integration run. Only the game can report a capture. The fixture supplies
 * materials, allied combat units and accelerated waves. Never loaded by release jars. */
public class Journey extends Plugin{
    final CampaignPlugin target=new CampaignPlugin();
    CampaignServer game;
    Research tech;
    Sector fighting;
    double initial,lastWave,lastStrike;
    int assaults,events,spawns,shots;
    Set<String> captures=new LinkedHashSet<>();
    public void init(){
        target.init();
        game=(CampaignServer)Core.app.getListeners().find(l->l instanceof CampaignServer);
        tech=new Research(game);
        ServerControl host=(ServerControl)Core.app.getListeners().find(l->l instanceof ServerControl);
        Events.on(SectorCaptureEvent.class,e->{
            if(e.sector==state.getSector()){
                captures.add(e.sector.preset.name);events++;
                Log.info("VICTORY @ wave=@ tick=@ units=@ strikes=@ events=@",e.sector.preset.name,state.wave,(long)state.tick,spawns,shots,events);
                fighting=null;
            }
        });
        Events.run(Trigger.update,()->{
            if(fighting==null||!state.isGame()||state.isPaused())return;
            try{fight();}catch(Throwable t){fighting=null;Log.err(t);Log.info("JOURNEY ERROR @",t);}
        });
        host.handler.register("journey","<operation>","assisted playthrough",a->{
            try{
                if(a[0].equals("go"))advance();
                else if(a[0].equals("start"))begin();
                else if(a[0].equals("audit"))audit();
                else Log.info("JOURNEY STATUS @ flags=@ objectives=@ enemies=@ wave=@ win=@ attack=@ cores=@ waves=@ tick=@",
                    state.getSector().preset.name,state.rules.objectiveFlags,state.rules.objectives.all.size,state.enemies,state.wave,state.rules.winWave,
                    state.rules.attackMode,state.rules.waveTeam.cores().size,state.rules.waves,(long)state.tick);
            }catch(Throwable t){Log.err(t);Log.info("JOURNEY ERROR @",t);}
        });
    }
    List<SectorPreset> maps(){
        List<SectorPreset> result=new ArrayList<>();
        for(TechNode n:TechTree.all)if(tech.belongs(n)&&n.content instanceof SectorPreset){
            SectorPreset p=(SectorPreset)n.content;
            if(p.sector!=null&&p.sector.preset==p&&!result.contains(p))result.add(p);
        }
        result.sort(Comparator.comparingInt(p->p.isLastSector?1:0));return result;
    }
    void audit(){
        int held=0,unlocked=0;String missing="";
        for(SectorPreset p:maps()){
            if(p.sector.hasBase()&&p.sector.info.wasCaptured&&p.sector.isCaptured())held++;
            else missing+=p.name+",";
        }
        for(TechNode n:TechTree.all)if(tech.belongs(n)&&n.content.unlocked())unlocked++;
        Log.info("JOURNEY AUDIT @ held=@/@ tech=@ missing=@ current=@",state.getPlanet().name,held,maps().size(),unlocked,missing,state.getSector().preset.name);
    }
    void supply(){
        Team us=state.rules.defaultTeam;
        for(Item i:content.items())if(Compat.allowed(i,state.getPlanet()))us.items().set(i,us.core().storageCapacity);
        tech.discover();
        // Test-production of liquids via the same dump path as vanilla factories.
        for(int x=3;x<world.width()-2;x++){
            Tile at=world.tile(x,3);
            if(at.build!=null)continue;
            at.setBlock(Blocks.conduit,us);
            for(TechNode n:TechTree.all)if(tech.belongs(n)&&n.content instanceof Liquid&&n.content.locked()){
                Liquid l=(Liquid)n.content;
                at.build.liquids.clear();at.build.liquids.add(l,1);at.build.dumpLiquid(l);
            }
            at.remove();break;
        }
        tech.auto();
    }
    void advance(){
        Sector here=state.getSector();
        if(!here.isCaptured()||!here.info.wasCaptured)throw new IllegalStateException("capture pending "+here);
        supply();boolean changed;
        do{
            changed=false;
            for(TechNode n:TechTree.all){
                if(!tech.belongs(n)||n.content.unlocked()||!tech.ready(n)||n.requirements.length==0)continue;
                if(n.content instanceof Item||n.content instanceof Liquid)continue;
                for(int i=0;i<n.requirements.length;i++){
                    ItemStack req=n.requirements[i];
                    state.rules.defaultTeam.items().set(req.item,Math.max(req.amount,1));
                }
                String report=tech.spend(null,n);
                if(!n.content.unlocked()||report.contains("保存失败"))throw new IllegalStateException(n.content.name+" "+report);
                changed=true;
            }
        }while(changed);
        if(here.planet==Planets.erekir&&Blocks.coreAcropolis.unlocked()&&state.rules.defaultTeam.core().block.size<Blocks.coreAcropolis.size){
            Team team=state.rules.defaultTeam;
            team.core().tile.setBlock(Blocks.coreAcropolis,team);
            for(Tile tile:world.tiles){
                if(team.core().storageCapacity>=6000)break;
                if(tile.floor()==Blocks.coreZone&&tile.build==null&&mindustry.world.Build.validPlace(Blocks.coreBastion,team,tile.x,tile.y,0,false)){
                    tile.setBlock(Blocks.coreBastion,team);
                }
            }
            Log.info("Upgraded test core, capacity @",team.core().storageCapacity);
        }
        supply();game.checkpointSafe();
        if(here.planet==Planets.erekir && SectorPresets.origin.unlocked() && !SectorPresets.origin.sector.hasBase() && !game.available(SectorPresets.origin.sector)){
            for(Sector s:here.planet.sectors)if(s.hasBase()&&s.isCaptured()&&s.info.storageCapacity>=5000){
                ItemSeq available=s.items(),restock=new ItemSeq();
                for(ItemStack req:SectorPresets.origin.generator.map.rules().loadout)if(Compat.allowed(req.item,s.planet))
                    restock.add(req.item,Math.max(0,s.info.storageCapacity-available.get(req.item)));
                s.addItems(restock);s.saveInfo();
                Log.info("Restocked captured base @, storage @",s.id,s.info.storageCapacity);
                if(game.available(SectorPresets.origin.sector))break;
            }
        }
        List<SectorPreset> list=maps();
        StringBuilder why=new StringBuilder();
        for(SectorPreset p:list){
            if(p.sector.hasBase()&&p.sector.info.wasCaptured)continue;
            if(p.locked()||!game.available(p.sector)){
                why.append(p.name).append("=").append(game.reason(p.sector)).append(" ");
                if(!p.sector.allowLaunchLoadout())for(ItemStack req:p.generator.map.rules().loadout)
                    if(Compat.allowed(req.item,here.planet))why.append(req.item.name).append("=").append(here.items().get(req.item)).append("/").append(req.amount).append(" ");
                if(p.techNode!=null)for(Objectives.Objective o:p.techNode.objectives)if(!o.complete())why.append(o.display()).append(" ");
                continue;
            }
            CampaignServer.Launch plan=game.plan(p.sector,"");
            if(plan.error!=null)throw new IllegalStateException(plan.error);
            if(plan.from==null)throw new IllegalStateException("missing origin "+p.name);
            ItemSeq before=plan.from.items();
            String result=game.go(p.sector,"");
            if(state.getSector()!=p.sector)throw new IllegalStateException(result);
            ItemSeq after=plan.from.items();
            plan.cost.each((i,n)->{if(n>0&&before.get(i)-after.get(i)!=n)throw new IllegalStateException("launch debit "+i+" "+before.get(i)+"-"+after.get(i)+"!="+n);});
            Log.info("JOURNEY LAUNCH @ id=@ from=@ cost=@",p.name,p.sector.id,plan.from.id,plan.cost.total);return;
        }
        if(why.length()>0)throw new IllegalStateException(why.toString());
        audit();
    }
    void begin(){
        Sector s=state.getSector();
        if(s.info.wasCaptured){Log.info("JOURNEY ALREADY @",s.preset.name);return;}
        supply();fighting=s;initial=lastStrike=lastWave=state.tick;assaults=spawns=shots=0;
        Team us=state.rules.defaultTeam;
        us.rules().unitDamageMultiplier=150f;us.rules().unitHealthMultiplier=100f;
        us.rules().blockHealthMultiplier=100f;state.rules.unitCap=500;
        Log.info("JOURNEY BEGIN @ id=@ wave=@ win=@ attack=@ cores=@ waves=@ maps=@",s.preset.name,s.id,state.wave,state.rules.winWave,
            state.rules.attackMode,state.rules.waveTeam.cores().size,state.rules.waves,maps().size());
    }
    void fight(){
        Team us=state.rules.defaultTeam,foe=state.rules.waveTeam;
        if(state.gameOver||us.core()==null||state.getSector()!=fighting)throw new IllegalStateException("lost or changed sector");
        if(state.tick-initial>60*60*12)throw new IllegalStateException("simulation stalled "+fighting.preset.name);
        if(state.rules.waves&&state.rules.winWave>0&&state.wave<state.rules.winWave&&!spawner.isSpawning()&&state.tick-lastWave>90){
            logic.runWave();lastWave=state.tick;
        }
        if(state.tick-lastStrike<30)return;
        lastStrike=state.tick;assaults++;
        if(state.rules.attackMode&&assaults%12==1){
            for(Building core:foe.cores()){
                if(spawns>=80)break;
                for(int n=0;n<3;n++){
                    UnitType t=state.getPlanet()==Planets.erekir?UnitTypes.disrupt:UnitTypes.eclipse;
                    t.spawn(us,core.x+70+n*12,core.y+40);spawns++;
                }
            }
        }
        // Accelerate combat with team-attributed strikes; no direct changes to sector, enemy HP or capture state.
        List<Unit> targets=new ArrayList<>();
        for(Unit u:Groups.unit)if(u.team==foe&&!u.dead)targets.add(u);
        for(Unit u:targets)if(!u.dead){Damage.damage(us,u.x,u.y,42f,500000f,true,true,true);shots++;}
        if(state.rules.attackMode&&assaults>30){
            for(Building b:new ArrayList<Building>(Arrays.asList(foe.cores().toArray(Building.class)))){
                Damage.damage(us,b.x,b.y,48f,500000f,true,true,true);shots++;
            }
        }
    }
}
