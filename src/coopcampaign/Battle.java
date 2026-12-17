package coopcampaign;

import arc.*;
import arc.files.Fi;
import mindustry.content.*;
import mindustry.game.*;
import mindustry.game.EventType.*;
import mindustry.gen.*;
import mindustry.io.*;
import mindustry.net.Administration.ActionType;
import mindustry.type.*;
import mindustry.world.*;
import mindustry.world.blocks.environment.Floor;
import mindustry.world.blocks.storage.CoreBlock;
import java.util.*;
import static mindustry.Vars.*;

/** Runs exclusively inside one sector executor. The host never accesses a live tile. */
final class Battle{
    final Team[] teams={Team.sharded,Team.crux};
    final Set<String> a=new HashSet<>(),b=new HashSet<>(),tree=new HashSet<>();
    final Sector sector;
    final boolean siege;
    boolean legacyPause;
    final Random random;
    final int radius=14;
    Battle(Sector s,boolean npc,long seed){
        sector=s;siege=npc;random=new Random(seed+s.id*700001L);
        for(TechTree.TechNode n:TechTree.all){
            TechTree.TechNode root=n;
            while(root.parent!=null)root=root.parent;
            if(root==Planets.serpulo.techTree)tree.add(n.content.name);
        }
    }
    static void flag(Object obj,String name,boolean value){
        try{obj.getClass().getField(name).setBoolean(obj,value);}catch(ReflectiveOperationException ignored){}
    }
    void init(Fi f,boolean first,int side,String core,String left,String right){
        if(f.exists()){SaveIO.load(f);Compat.pause(false);}
        else{
            universe.clearLoadoutInfo();
            world.loadSector(sector);
        }
        Rules rules=state.rules;
        rules.sector=null;rules.loadout.clear();
        Compat.setPlanet(Planets.serpulo);
        rules.env=Planets.serpulo.defaultEnv;
        rules.defaultTeam=Team.sharded;rules.waveTeam=Team.crux;
        rules.pvp=true;rules.waves=false;rules.waveTimer=false;rules.attackMode=false;
        rules.canGameOver=false;rules.infiniteResources=false;rules.editor=false;
        rules.limitMapArea=false;rules.objectives.clear();rules.bannedBlocks.clear();rules.bannedUnits.clear();
        rules.enemyCoreBuildRadius=8f*22;rules.hideBannedBlocks=true;
        try{rules.getClass().getField("pvpAutoPause").setBoolean(rules,false);}catch(ReflectiveOperationException older){legacyPause=true;}
        flag(rules,"coreCapture",false);
        flag(rules,"sectorInvasion",false);flag(rules,"allowEditRules",false);
        flag(rules,"allowEditWorldProcessors",false);flag(rules,"cleanupDeadTeams",false);
        rules.teams=new Rules.TeamRules();
        for(Team t:teams){
            t.rules().cheat=false;t.rules().infiniteResources=false;t.rules().rtsAi=false;
            flag(t.rules(),"infiniteAmmo",false);flag(t.rules(),"buildAi",false);flag(t.rules(),"prebuildAi",false);
        }
        rules.tags.put("coop-war",siege?"siege":"duel");
        rules.tags.put("coop-war-sector",""+sector.id);
        rules.tags.remove("coop-tech-160");
        if(!f.exists()){
            ArrayList<Building> remove=new ArrayList<>();
            for(Tile t:world.tiles){
                if(t.build!=null && t.build.tile==t && (!siege || !first && t.team()==Team.sharded && t.block() instanceof CoreBlock))remove.add(t.build);
                if(t.overlay()==Blocks.spawn)t.clearOverlay();
            }
            for(Building z:remove)if(z.tile.build==z)z.tile.remove();
            ArrayList<Unit> initialUnits=new ArrayList<>();
            for(Unit u:Groups.unit)initialUnits.add(u);
            for(Unit u:initialUnits)u.remove();
            int x=world.width(),y=world.height();
            if(first&&!siege){
                Tile[] pair=pair(x,y);
                land(pair[0],0,"shard");land(pair[1],1,"shard");
            }else{
                if(siege && teams[1].core()==null){
                    Tile at=free(teams[0]);if(at==null)throw new IllegalStateException("No defender site");
                    land(at,1,"shard");
                }
                if(teams[side].core()==null){
                    Tile at=free(teams[1-side]);
                    if(at==null)throw new IllegalStateException("No safe landing");
                    land(at,side,core);
                }
            }
            logic.play();
            for(int i=0;i<2;i++)if(teams[i].core()!=null){
                if(!siege||i==0)teams[i].items().clear();
                if(first||siege&&i==1){
                    teams[i].items().set(Items.copper,Math.max(200,teams[i].items().get(Items.copper)));
                    teams[i].items().set(Items.lead,Math.max(100,teams[i].items().get(Items.lead)));
                }
            }
        }
        state.gameOver=false;
        setTech(0,left);setTech(1,right);
        netServer.admins.addActionFilter(e->{
            if(e.player==null)return true;
            if(e.type==ActionType.placeBlock && e.block!=null)return permits(e.player.team(),e.block.name);
            if(e.config instanceof Integer&&e.tile!=null&&e.tile.block() instanceof mindustry.world.blocks.units.UnitFactory){
                mindustry.world.blocks.units.UnitFactory factory=(mindustry.world.blocks.units.UnitFactory)e.tile.block();
                int plan=(Integer)e.config;
                if(plan>=0&&plan<factory.plans.size)return permits(e.player.team(),factory.plans.get(plan).unit.name);
            }
            if(e.config instanceof UnitType)return permits(e.player.team(),((UnitType)e.config).name);
            if(e.config instanceof Block)return permits(e.player.team(),((Block)e.config).name);
            return true;
        });
        Events.on(UnitCreateEvent.class,e->{
            if(e.unit!=null && !e.unit.spawnedByCore() && !permits(e.unit.team(),e.unit.type.name)){
                Unit u=e.unit;Core.app.post(()->{if(u.isAdded())u.kill();});
            }
        });
        Events.on(PlayerConnectionConfirmed.class,e->{
            sendRules(e.player);
            if(e.player.dead()&&e.player.team().core()!=null)e.player.checkSpawn();
        });
    }
    boolean permits(Team t,String name){
        Set<String> set=t==teams[0]?a:b;
        return tree.contains(name)&&(set.contains("*")||set.contains(name))||name.equals("alpha")||name.equals("beta")||name.equals("gamma");
    }
    void sendRules(Player p){
        if(p.con==null)return;
        Rules copy=state.rules.copy();
        for(Block block:content.blocks())if(!permits(p.team(),block.name))copy.bannedBlocks.add(block);
        for(UnitType unit:content.units())if(!permits(p.team(),unit.name))copy.bannedUnits.add(unit);
        Call.setRules(p.con,copy);
    }
    void setTech(int side,String names){
        Set<String> set=side==0?a:b;set.clear();set.addAll(Arrays.asList(names.split(",")));
        for(Player p:Groups.player)if(p.team()==teams[side])sendRules(p);
    }
    private Tile[] pair(int w,int h){
        Tile p=null,q=null;
        double best=0,offset=random.nextDouble()*Math.PI*2;
        for(int i=0;i<64;i++){
            double angle=offset+i*Math.PI/32;
            for(double r=.425;r>=.245;r-=.025){
                int dx=(int)(Math.cos(angle)*r*w),dy=(int)(Math.sin(angle)*r*h);
                Tile l=world.tile(w/2+dx,h/2+dy),m=world.tile(w/2-dx,h/2-dy);
                double d=4.0*(dx*dx+dy*dy);
                if(d>best && fits(l)&&fits(m)){p=l;q=m;best=d;break;}
            }
        }
        if(p==null || best<Math.pow(Math.min(w,h)*.48,2) || best<3600)throw new IllegalStateException("Insufficient spawn separation");
        return new Tile[]{p,q};
    }
    private boolean fits(Tile t){
        if(t==null)return false;
        for(int x=t.x-radius-1;x<=t.x+radius+1;x++)for(int y=t.y-radius-1;y<=t.y+radius+1;y++){
            Tile k=world.tile(x,y);
            if(k==null||k.build!=null||x<3||y<3||x>=world.width()-3||y>=world.height()-3||world.getDarkness(x,y)>=3f && k.block()==Blocks.air)return false;
        }
        return true;
    }
    private Tile free(Team opponent){
        Tile result=null;double best=-1;
        for(int i=0;i<650;i++){
            Tile at=world.tile(random.nextInt(world.width()),random.nextInt(world.height()));
            if(!fits(at))continue;
            double score=random.nextDouble();
            if(opponent!=null && opponent.core()!=null){
                score=Double.MAX_VALUE;
                for(Building core:opponent.cores())score=Math.min(score,at.dst(core)/8f);
                if(score<Math.max(52,Math.min(world.width(),world.height())*.32))continue;
                boolean nearby=false;
                for(Building z:opponent.data().buildings)if(at.dst(z)<8*34){nearby=true;break;}
                if(nearby)continue;
            }
            if(score>best){result=at;best=score;}
        }
        return result;
    }
    private void land(Tile center,int side,String core){
        if(!fits(center))throw new IllegalStateException("Landing footprint occupied");
        for(int dx=-radius;dx<=radius;dx++)for(int dy=-radius;dy<=radius;dy++){
            Tile t=world.tile(center.x+dx,center.y+dy);
            t.setBlock(Blocks.air);t.setFloor((Floor)(dy>=10&&dx<=-7?Blocks.sand:Blocks.stone));
            t.clearOverlay();
            if(Math.abs(dx-7)<=2 && Math.abs(dy)<=2)t.setOverlay(Blocks.oreCopper);
            if(Math.abs(dx+7)<=2 && Math.abs(dy)<=2)t.setOverlay(Blocks.oreLead);
            if(Math.abs(dx)<=2 && Math.abs(dy+9)<=2)t.setOverlay(Blocks.oreCoal);
        }
        Schematic loadout=core.equals("nucleus")?Loadouts.basicNucleus:core.equals("foundation")?Loadouts.basicFoundation:Loadouts.basicShard;
        Schematics.placeLoadout(loadout,center.x,center.y,teams[side]);
        if(teams[side].core()==null)throw new IllegalStateException("Core placement failed");
        for(int dx=-radius;dx<=radius;dx++)for(int dy=-radius;dy<=radius;dy++){
            Tile t=world.tile(center.x+dx,center.y+dy);
            if(!t.floor().hasSurface()||world.getDarkness(t.x,t.y)>=3f||t.build!=null&&t.team()!=teams[side])
                throw new IllegalStateException("Unbuildable landing footprint");
        }
    }
    int mask(){return (teams[0].core()!=null?1:0)|(teams[1].core()!=null?2:0);}
    String detail(){
        StringBuilder s=new StringBuilder("mask="+mask()+" size="+world.width()+"x"+world.height()+" waves="+state.rules.waves);
        for(Team t:teams){
            Building c=t.core();
            s.append(" ").append(t.name).append("=").append(c==null?"-":c.tileX()+","+c.tileY()).append(" buildings=").append(t.data().buildings.size);
        }
        s.append(" game=").append(state.isGame()).append(" paused=").append(state.isPaused()).append(" env=").append(state.rules.env);
        for(Player p:Groups.player)s.append(" ").append(p.team().name).append("/alive=").append(!p.dead()).append("/unit=").append(p.unit().id).append("/timer=").append(p.deathTimer);
        return s.toString();
    }
    Object command(Object[] args){
        String op=(String)args[0];int side=(Integer)args[1];Team t=teams[side];
        if(op.equals("war-info"))return detail();
        if(op.equals("war-mask"))return mask();
        if(op.equals("war-tech")){setTech(side,(String)args[2]);return null;}
        if(op.equals("war-land")){
            if(t.core()!=null)return false;
            Tile spot=free(teams[1-side]);if(spot==null)return false;
            land(spot,side,(String)args[2]);
            if(args.length>3)give(t,(Map<String,Integer>)args[3]);
            for(Player p:Groups.player)if(p.con!=null){Call.worldDataBegin(p.con);netServer.sendWorldData(p);}
            return true;
        }
        if(t.core()==null)return false;
        if(op.equals("war-size")){
            int n=0;for(Building c:t.cores())n=Math.max(n,c.block.size);
            return n;
        }
        if(op.equals("war-stock")){
            Map<String,Integer> sums=new LinkedHashMap<>();t.items().each((i,n)->{if(n>0)sums.put(i.name,n);});
            return sums;
        }
        Map<String,Integer> cost=(Map<String,Integer>)args[2];
        if(op.equals("war-give")){give(t,cost);return true;}
        if(!op.equals("war-pay"))throw new IllegalArgumentException(op);
        for(Map.Entry<String,Integer> e:cost.entrySet())if(e.getValue()<0||t.items().get(content.item(e.getKey()))<e.getValue())return false;
        cost.forEach((n,v)->t.items().remove(content.item(n),v));
        return true;
    }
    void give(Team t,Map<String,Integer> vals){vals.forEach((n,v)->t.items().add(content.item(n),v));}
}
