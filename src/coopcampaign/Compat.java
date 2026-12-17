package coopcampaign;

import arc.*;
import arc.files.Fi;
import arc.func.Cons;
import arc.struct.*;
import arc.util.Reflect;
import mindustry.core.World;
import mindustry.ctype.UnlockableContent;
import mindustry.game.*;
import mindustry.game.Teams.BlockPlan;
import mindustry.game.EventType.GameOverEvent;
import mindustry.gen.Building;
import mindustry.io.SaveIO;
import mindustry.maps.generators.PlanetGenerator;
import mindustry.server.ServerControl;
import mindustry.type.*;
import mindustry.world.*;
import java.lang.reflect.*;
import java.util.function.BooleanSupplier;
import static mindustry.Vars.*;

/**
 * Bridge to the installed engine. Optional APIs are resolved once, by signature.
 * Missing features take the previous engine's path. Exceptions inside an existing
 * engine method must propagate to the save/travel recovery code.
 */
final class Compat {
    private Compat(){}
    // Build 140 alone uses a separate server flag. GameState.set(paused) is
    // ignored while networking on that build, and snapshots send this flag.
    private static final Field serverPaused=field(mindustry.core.GameState.class,"serverPaused");
    static void pause(boolean paused){
        if(serverPaused!=null)set(serverPaused,state,paused);
        state.set(paused?mindustry.core.GameState.State.paused:mindustry.core.GameState.State.playing);
    }
    static boolean playing(){return state.isPlaying() && !state.isPaused();}
    private static Field field(Class<?> c,String key){
        if(c==null) return null;
        try{return c.getField(key);}catch(NoSuchFieldException absent){return null;}
    }
    private static Method method(Class<?> c,String key,Class<?>... params){
        if(c==null) return null;
        try{return c.getMethod(key,params);}catch(NoSuchMethodException absent){return null;}
    }
    private static Object run(Method m,Object obj,Object... args){
        try{return m.invoke(obj,args);}
        catch(InvocationTargetException e){
            Throwable cause=e.getCause();
            if(cause instanceof RuntimeException) throw (RuntimeException)cause;
            if(cause instanceof Error) throw (Error)cause;
            throw new IllegalStateException(m.getName(),cause);
        }catch(ReflectiveOperationException e){throw new IllegalStateException(e);}
    }
    private static Object get(Field f,Object obj){
        try{return f.get(obj);}catch(IllegalAccessException e){throw new IllegalStateException(e);}
    }
    private static void set(Field f,Object obj,Object val){
        try{f.set(obj,val);}catch(IllegalAccessException e){throw new IllegalStateException(e);}
    }
    private static final Field rulePlanet=field(Rules.class,"planet"), attempts=field(SectorInfo.class,"attempts"),
        requireUnlock=field(SectorPreset.class,"requireUnlock"), showHidden=field(SectorPreset.class,"showHidden"),
        campaigns=field(Planet.class,"campaignRules"), gameOverHandler=field(ServerControl.class,"gameOverListener"),
        block=field(BlockPlan.class,"block"), researched=field(Rules.class,"researched");
    private static final Class<?> options=campaigns==null?null:campaigns.getType();
    private static final Field legacyPads=field(options,"legacyLaunchPads");
    private static final Field rateCache=field(SectorInfo.class,"importRateCache");
    static void imports(Sector s,float[] values){
        if(rateCache==null)return;
        float[] cache=(float[])get(rateCache,s.info);
        if(cache==null||cache.length!=values.length)set(rateCache,s.info,values.clone());
        else System.arraycopy(values,0,cache,0,values.length);
    }
    static void padMode(Planet p,boolean legacy){
        if(legacyPads!=null)set(legacyPads,get(campaigns,p),legacy);
    }
    static boolean legacyPads(Planet p){return legacyPads==null||(boolean)get(legacyPads,get(campaigns,p));}
    private static final Field difficulty=field(options,"difficulty"), clear=field(options,"clearSectorOnLose"),
        hiddenItems=field(Planet.class,"hiddenItems");
    private static final Method onPlanet=method(Item.class,"isOnPlanet",Planet.class),
        shielded=method(Sector.class,"isShielded"), frozen=method(Sector.class,"isFrozen"),
        candidate=method(PlanetGenerator.class,"findLaunchCandidate",Sector.class,Sector.class),
        context=method(World.class,"makeSectorContext",Sector.class),
        prepSector=method(SectorInfo.class,"prepare",Sector.class), prepOld=method(SectorInfo.class,"prepare"),
        refresh=method(SectorInfo.class,"refreshImportRates",Planet.class),
        saveRules=method(Planet.class,"saveRules"), stats=method(Planet.class,"stats"),
        saveStats=method(Planet.class,"saveStats"), matches=method(SectorInfo.class,"sectorDataMatches",Sector.class),
        oldLoad=method(World.class,"loadSector",Sector.class,int.class,boolean.class),
        valid=method(Build.class,"validPlace",Block.class,Team.class,int.class,int.class,int.class,boolean.class,boolean.class);
    private static final Field playtime=stats==null?null:field(stats.getReturnType(),"playtime");
    private static final boolean stringResearch=researched.getGenericType().getTypeName().contains("java.lang.String");
    @SuppressWarnings({"rawtypes","unchecked"})
    static void markResearched(UnlockableContent content){
        ObjectSet set=state.rules.researched;
        set.add(stringResearch?content.name:content);
    }
    static void setPlanet(Planet planet){if(rulePlanet!=null)set(rulePlanet,state.rules,planet);}
    static void prepare(Sector s){
        if(prepSector!=null) run(prepSector,s.info,s);
        else run(prepOld,s.info);
        s.saveInfo();
    }
    static void restore(Fi file,Sector s){
        if(context==null) SaveIO.load(file);
        else SaveIO.load(file,(WorldContext)run(context,world,s));
    }
    static boolean visited(Sector s){
        return attempts==null ? Core.settings.getBool("coop-visited-"+s.planet.name+"-"+s.id,false) : (int)get(attempts,s.info)>0;
    }
    static void attempt(Sector s){
        if(attempts!=null)set(attempts,s.info,1+(int)get(attempts,s.info));
        else Core.settings.put("coop-visited-"+s.planet.name+"-"+s.id,true);
    }
    static void refresh(Sector s){if(refresh!=null)run(refresh,s.info,s.planet);}
    static boolean requiresUnlock(SectorPreset preset){return requireUnlock==null || (boolean)get(requireUnlock,preset);}
    static boolean visible(SectorPreset preset){return requiresUnlock(preset) || showHidden!=null && (boolean)get(showHidden,preset);}
    static boolean shielded(Sector s){return shielded!=null && (boolean)run(shielded,s);}
    static boolean frozen(Sector s){return frozen!=null && (boolean)run(frozen,s);}
    @SuppressWarnings("unchecked")
    static boolean allowed(Item item,Planet planet){
        if(onPlanet!=null)return (boolean)run(onPlanet,item,planet);
        return hiddenItems==null || !((Seq<Item>)get(hiddenItems,planet)).contains(item);
    }
    static Sector origin(Sector dest,Sector from){
        if(candidate!=null)return (Sector)run(candidate,dest.planet.generator,dest,from);
        // Before PlanetGenerator.findLaunchCandidate this logic lived in the desktop dialog.
        if(from!=null && (from.isAttacked() || !from.hasBase()))from=null;
        if(!dest.allowLaunchLoadout() && dest.preset!=null){
            ItemSeq req=new ItemSeq();
            for(ItemStack stack:dest.preset.generator.map.rules().loadout) if(allowed(stack.item,dest.planet))req.add(stack);
            if(from!=null && from.items().has(req))return from;
            return dest.planet.sectors.min(s -> s.hasBase() && !s.isAttacked() && s.items().has(req),s->s.tile.v.dst2(dest.tile.v));
        }
        if(from!=null && (dest.preset!=null || dest.near().contains(from)))return from;
        Sector near=dest.near().find(s->s.hasBase() && !s.isAttacked());
        if(near!=null || dest.preset==null)return near;
        return dest.planet.sectors.min(s->s.hasBase() && !s.isAttacked(),s->s.tile.v.dst2(dest.tile.v));
    }
    static void played(Planet p,long elapsed){
        if(playtime==null)return;
        Object data=run(stats,p);
        set(playtime,data,((Number)get(playtime,data)).longValue()+elapsed);
    }
    static void saveStats(Planet p){if(saveStats!=null)run(saveStats,p);}
    static String level(Planet p){
        return difficulty==null?"原版默认":((Enum<?>)get(difficulty,get(campaigns,p))).name();
    }
    @SuppressWarnings({"unchecked","rawtypes"})
    static boolean difficulty(Planet p,String key){
        if(difficulty==null || saveRules==null)return false;
        Object choice=Enum.valueOf((Class)difficulty.getType(),key);
        set(difficulty,get(campaigns,p),choice);
        run(saveRules,p);
        p.applyRules(state.rules);
        return true;
    }
    static boolean matches(Sector s){return matches==null || (boolean)run(matches,s.info,s);}
    static boolean clearOnLoss(Sector s){return clear!=null && (boolean)get(clear,get(campaigns,s.planet));}
    static void regenerate(Sector sector,int pos){
        if(oldLoad!=null){run(oldLoad,world,sector,pos,true);return;}
        try{
            Class<?> param=Class.forName("mindustry.world.WorldParams");
            Object obj=param.getConstructor().newInstance();
            set(param.getField("corePositionOverride"),obj,pos);
            run(World.class.getMethod("loadSector",Sector.class,param),world,sector,obj);
        }catch(ReflectiveOperationException e){throw new IllegalStateException(e);}
    }
    static Block block(BlockPlan plan){
        Object b=get(block,plan);
        return b instanceof Number?content.block(((Number)b).intValue()):(Block)b;
    }
    static boolean canPlace(Building b,Team team){
        if(valid!=null)return (boolean)run(valid,null,b.block,team,b.tileX(),b.tileY(),b.rotation,false,false);
        return Build.validPlace(b.block,team,b.tileX(),b.tileY(),b.rotation,false);
    }
    @SuppressWarnings("unchecked")
    static void gameOver(ServerControl control,BooleanSupplier running,Cons<GameOverEvent> campaign){
        if(gameOverHandler!=null){
            Cons<GameOverEvent> normal=(Cons<GameOverEvent>)get(gameOverHandler,control);
            Cons<GameOverEvent> dispatch=e->{if(running.getAsBoolean())campaign.get(e);else normal.get(e);};
            set(gameOverHandler,control,dispatch);
            return;
        }
        // Earliest dedicated builds register a capturing lambda directly. Keep all other listeners.
        ObjectMap<Object,Seq<Cons<GameOverEvent>>> map=Reflect.get(Events.class,"events");
        Seq<Cons<GameOverEvent>> listeners=map.get(GameOverEvent.class);
        for(int i=0;listeners!=null && i<listeners.size;i++){
            Cons<GameOverEvent> original=listeners.get(i);
            if(!original.getClass().getName().startsWith(ServerControl.class.getName()+"$"))continue;
            listeners.set(i,e->{ if(running.getAsBoolean())campaign.get(e);else original.get(e); });
            return;
        }
        throw new IllegalStateException("No stock ServerControl game-over handler found");
    }
}
