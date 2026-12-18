package coopcampaign;

import arc.*;
import arc.assets.AssetManager;
import arc.backend.headless.HeadlessApplication;
import arc.files.Fi;
import arc.func.Cons;
import arc.util.*;
import arc.util.io.Reads;
import mindustry.Vars;
import mindustry.content.TechTree;
import mindustry.core.*;
import mindustry.ctype.UnlockableContent;
import mindustry.game.*;
import mindustry.game.EventType.*;
import mindustry.gen.*;
import mindustry.io.SaveIO;
import mindustry.net.*;
import mindustry.type.*;
import mindustry.ui.*;
import java.io.*;
import java.nio.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import static mindustry.Vars.*;

/** Loaded once per sector in a private engine class loader or worker JVM. Only JDK values cross the boundary. */
public final class Lane implements Function<Object[],Object>{
    private final Map<Long,Peer> peers=new LinkedHashMap<>();
    private final ArcNetProvider.PacketSerializer serializer=new ArcNetProvider.PacketSerializer();
    private final ByteBuffer encoded=ByteBuffer.allocate(65536);
    private Consumer<Object[]> output;
    private Sector sector;
    private Battle war;
    private Fi slot;
    private Boot app;
    private boolean publishing;
    private float frameDelta=1f, movementRate=1f;
    private int sampled;
    private FutureTask<String> profileTask;
    private final SectorMeter meter=new SectorMeter();
    private final PadNetwork.View pads=new PadNetwork.View();
    private Map<String,Float> rates=Collections.emptyMap();
    private Map<String,Integer> snapshot=Collections.emptyMap();
    private final Set<String> granted=new HashSet<>();
    private final Map<String,UnlockableContent> byName=new HashMap<>();
    private String key,profile="",planets,epoch,selectedCore="";

    static final class Boot extends HeadlessApplication{
        Boot(){super(new ApplicationListener(){});}
        @Override protected void initialize(){} // the sector executor is the sole owner of frames and teardown
        void before(){runnables.run();graphics.updateTime();graphics.incrementFrameId();defaultUpdate();}
    }
    final class Wire implements Net.NetProvider{
        public void connectClient(String ip,int port,Runnable success){throw new UnsupportedOperationException();}
        public void sendClient(Object obj,boolean tcp){}
        public void disconnectClient(){}
        public void discoverServers(Cons<Host> found,Runnable done){done.run();}
        public void pingHost(String ip,int port,Cons<Host> yes,Cons<Exception> no){}
        public void hostServer(int ignored){} // the primary server owns the only socket
        public Iterable<? extends NetConnection> getConnections(){return peers.values();}
        public void closeServer(){}
    }
    final class Peer extends NetConnection{
        final long token;
        String language="auto";
        boolean build;
        Peer(String address,long token){super(address);this.token=token;}
        @Override public void send(Object packet,boolean reliable){
            if(hasDisconnected)return;
            synchronized(encoded){
                encoded.clear();serializer.write(encoded,packet);
                output.accept(new Object[]{"send",token,Arrays.copyOf(encoded.array(),encoded.position()),reliable});
            }
        }
        @Override public void sendStream(Streamable stream){
            if(!(stream instanceof Packets.WorldStream)){super.sendStream(stream);return;}
            try{
                ByteArrayOutputStream b=new ByteArrayOutputStream();
                byte[] tmp=new byte[8192];int n;
                while((n=stream.stream.read(tmp))!=-1)b.write(tmp,0,n);
                output.accept(new Object[]{"world",token,b.toByteArray()});
            }catch(IOException e){throw new UncheckedIOException(e);}
        }
        @Override public void close(){output.accept(new Object[]{"close",token});}
    }
    private void add(Object[] a){
        long token=(Long)a[1];
        Peer con=new Peer((String)a[2],token);
        Player p=Player.create();
        p.con=con;con.player=p;
        con.uuid=(String)a[3];con.usid=(String)a[4];con.mobile=(Boolean)a[5];
        p.name=(String)a[6];p.locale=(String)a[7];p.color.set((Integer)a[8]);p.admin=(Boolean)a[9];
        con.hasBegunConnecting=true;
        con.connectTime=Time.millis()-1000;
        con.language=(String)a[a.length-1];con.build=(Boolean)a[a.length-2];
        p.team(war==null?state.rules.defaultTeam:war.teams[(Integer)a[10]]);
        peers.put(token,con);
        netServer.sendWorldData(p);
    }
    private void remove(long token){
        Peer c=peers.remove(token);
        if(c==null)return;
        Player p=c.player;
        c.hasDisconnected=true;
        if(p.isAdded()){
            Unit u=p.unit();
            if(u!=null && u.spawnedByCore && !u.dead)Call.unitDespawn(u);
            p.clearUnit();p.remove();Call.playerDisconnect(p.id);
        }
    }
    private void receive(Object[] a){
        Peer c=peers.get((Long)a[1]);
        if(c==null||c.kicked||c.hasDisconnected)return;
        byte[] data=(byte[])a[3];
        Packet packet=Net.newPacket((Byte)a[2]);
        packet.read(new Reads(new DataInputStream(new ByteArrayInputStream(data))),data.length);
        net.handleServerReceived(c,packet);
    }
    private void init(Object[] a) throws Exception{
        output=(Consumer<Object[]>)a[1];
        platform=new Platform(){};
        net=new Net(new Wire());
        app=new Boot();
        Core.settings.setDataDirectory(new Fi((String)a[2]));
        loadLocales=false;headless=true;
        Vars.loadSettings();
        Map<String,Object> seed=(Map<String,Object>)a[3];
        for(Map.Entry<String,Object> e:seed.entrySet())Core.settings.put(e.getKey(),e.getValue());
        Vars.init();
        try{UI.class.getMethod("loadColors").invoke(null);}catch(NoSuchMethodException older){}
        try{Fonts.class.getMethod("loadContentIconsHeadless").invoke(null);}catch(NoSuchMethodException older){}
        new CampaignPlugin();
        content.createBaseContent();
        if(!profile.isEmpty()){mods.loadScripts();content.createModContent();}
        content.init();
        if(mods.hasContentErrors())throw new IOException("Content errors in private sector");
        bases.load();
        Core.assets=new AssetManager();
        logic=new Logic();
        netServer=new NetServer();
        netServer.init();
        netServer.admins.addActionFilter(a1->a1.player==null||!(a1.player.con instanceof Peer)||
            Permissions.pass(((Enum<?>)a1.type).name(),((Peer)a1.player.con).build));
        CampaignClock.movement(()->movementRate);
        Time.setDeltaProvider(()->frameDelta);
        if(!profile.isEmpty())mods.eachClass(m->m.init());
        Events.fire(new ServerLoadEvent());
        if(!profile.isEmpty()&&!profile.equals(ModProfile.signature()))throw new IOException("Mod content or packet ID mismatch");
        sector=content.planet((String)a[4]).sectors.get((Integer)a[5]);
        key=sector.planet.name+"-s-"+sector.id+"-info";
        slot=new Fi((String)a[6]);
        Saves saves=new Saves();
        if(a.length>11){
            war=new Battle(sector,(Boolean)a[11],(Long)a[12]);
            war.init(slot,(Boolean)a[13],(Integer)a[14],(String)a[15],(String)a[16],(String)a[17]);
            state.rules.tags.put(CampaignAtlas.channel,epoch);
            state.rules.tags.put("coop-atlas-planets","serpulo");
            register();
            net.host(0);Compat.pause(true);app.before();return;
        }
        if(slot.exists())sector.save=saves.new SaveSlot(slot);
        for(TechTree.TechNode node:TechTree.all)byName.put(node.content.name,node.content);
        for(Item i:content.items())byName.put(i.name,i);
        Events.on(UnlockEvent.class,e->{
            if(sector!=null && state.rules!=null)Compat.markResearched(e.content);
            if(!publishing && granted.add(e.content.name))output.accept(new Object[]{"unlock",e.content.name});
        });
        Events.on(TurnEvent.class,e->pads.apply(sector));
        Events.on(LaunchItemEvent.class,e->{
            if(!Compat.legacyPads(sector.planet))return;
            Sector dest=sector.info.destination;
            if(dest!=null && dest!=sector && e.stack.amount>0){
                output.accept(new Object[]{"freight",dest.id,e.stack.item.name,e.stack.amount});
            }
        });
        Events.on(GameOverEvent.class,e->output.accept(new Object[]{"lost"}));
        Events.on(SectorCaptureEvent.class,e->output.accept(new Object[]{"capture"}));
        register();
        universe.clearLoadoutInfo();
        if(sector.hasBase()){
            Compat.restore(slot,sector);Compat.pause(false);
            if(state.rules.defaultTeam.core()==null)throw new IOException("Sector has no core");
            state.rules.sector=sector;state.rules.cloudColor=sector.planet.landCloudColor;
        }else{
            int origin=(Integer)a[7];
            Sector from=origin<0?sector:sector.planet.sectors.get(origin);
            if(origin>=0){
                Schematic loadout=sector.planet.generator.defaultLoadout;
                if(selectedCore.equals("core-foundation"))loadout=mindustry.content.Loadouts.basicFoundation;
                if(selectedCore.equals("core-nucleus"))loadout=mindustry.content.Loadouts.basicNucleus;
                ItemSeq cargo=new ItemSeq();
                ((Map<String,Integer>)a[8]).forEach((n,k)->cargo.add(content.item(n),k));
                universe.updateLoadout(loadout.findCore(),loadout);universe.updateLaunchResources(cargo);
            }
            Landing.generate(sector,slot);
            state.rules.sector=sector;sector.info.origin=from;sector.info.destination=from;
            Compat.attempt(sector);logic.play();
            if(state.rules.defaultTeam.core()==null)throw new IOException("Generator created no core");
            if(sector.preset!=null)sector.preset.quietUnlock();
            sector.planet.unlockedOnLand.each(c->c.unlock());
            Events.fire(new SectorLaunchEvent(sector));Events.fire(Trigger.newGame);
        }
        if(sector.save==null)sector.save=saves.new SaveSlot(slot);
        sector.info.hasCore=true;
        Compat.setPlanet(sector.planet);
        state.rules.tags.put(CampaignServer.tag,"1");
        state.rules.tags.put("coop-atlas-160",(String)a[9]);
        state.rules.tags.put("coop-atlas-planets",planets);
        state.rules.tags.put("coop-multi","1");
        state.rules.tags.put("coop-panel","1");
        state.rules.tags.put("coop-clock-160",(String)a[10]);
        state.rules.researched.clear();
        for(TechTree.TechNode n:TechTree.all)if(n.content.unlocked()){Compat.markResearched(n.content);granted.add(n.content.name);}
        if(sector.preset!=null)output.accept(new Object[]{"unlock",sector.preset.name});
        net.host(0);
        Compat.pause(true);
        app.before();
    }
    private void register(){
        netServer.admins.addChatFilter((player,text)->{
            if(!(player.con instanceof Peer))return text;
            output.accept(new Object[]{"chat",((Peer)player.con).token,text});return null;
        });
        Events.on(PlayerConnectionConfirmed.class,e->{
            if(e.player.con instanceof Peer)Call.clientPacketReliable(e.player.con,"coop-language",((Peer)e.player.con).language);
        });
        for(String cmd:new String[]{"campops","campprocess","camplife","campbackup","campchat","campmsg","campwho","campmove","camprole","campmods","camplaunch","war","lang","campperf","campsettings","campsave","campdifficulty","multi","joinsector","tech","research","techperm","speed","speedperm","planetmap","sectors","campaign","sector","camproute"}){
            netServer.clientCommands.<Player>register(cmd,"[args...]","战役控制",(args,p)->{
                if(p.con instanceof Peer)output.accept(new Object[]{"command",((Peer)p.con).token,"/"+cmd+(args.length==0?"":" "+args[0])});
            });
        }
    }
    private void unlock(String name){
        UnlockableContent item=byName.get(name);
        if(item==null||!granted.add(name))return;
        publishing=true;
        try{item.unlock();Compat.markResearched(item);}finally{publishing=false;}
    }
    private Object[] tick(Object[] a){
        long started=System.nanoTime();
        frameDelta=(Float)a[1];
        String clock=(String)a[2];
        boolean pause=clock.contains(",1,") || (peers.isEmpty()&&!(Boolean)a[4]&&(war==null||!war.beach.active())) || state.gameOver;
        if(!clock.equals(state.rules.tags.get("coop-clock-160"))){
            state.rules.tags.put("coop-clock-160",clock);
            Call.clientPacketReliable("coop-clock-160",clock);
        }
        app.before();
        if(!state.gameOver && pause!=state.isPaused())Compat.pause(pause);
        if(!profile.isEmpty())for(ApplicationListener listener:Core.app.getListeners())listener.update();
        float scale=movementRate=(Float)a[3];
        int steps=pause?1:Math.max(1,(int)Math.ceil(scale));
        for(int i=0;i<steps;i++){
            Time.delta=frameDelta*scale/steps;
            double before=state.tick;
            asyncCore.begin();
            try{logic.update();}finally{asyncCore.end();}
            if(!pause&&!state.gameOver){
                state.tick=before+Time.delta;
                if(war!=null&&war.beach.active()){
                    war.beach.tick();
                    if(war.beach.signal==0&&war.beach.age%300==0)
                        output.accept(new Object[]{"raid",war.beach.side,war.beach.progress()});
                }
            }
            if(state.gameOver)break;
        }
        if(war==null && !pause && state.rules.defaultTeam.core()!=null)
            state.rules.defaultTeam.items().each((i,n)->{if(n>0&&!i.unlocked())i.unlock();});
        // Early builds overwrite serverPaused on every PvP snapshot, even after an explicit pause.
        if(war!=null&&war.legacyPause){
            state.rules.pvp=false;
            try{netServer.update();}finally{state.rules.pvp=true;}
        }else netServer.update();
        if(war==null && sampled++%12==0){
            refreshedInventory();
            if(!Compat.legacyPads(sector.planet))rates=PadNetwork.exports(sector);
        }
        long now=System.nanoTime();meter.frame(now,now-started);
        return new Object[]{state.tick,state.wave,Groups.player.size(),state.isPaused(),state.gameOver,Thread.currentThread().getName(),war==null?0:war.mask(),snapshot,war==null?0:war.beach.signal,rates,meter.text(),state.rules.waves||state.rules.attackMode,meter.load,meter.tps,meter.average};
    }
    private Map<String,Integer> refreshedInventory(){
        snapshot=Collections.unmodifiableMap(inventory());
        return snapshot;
    }
    private Map<String,Integer> inventory(){
        Map<String,Integer> items=new LinkedHashMap<>();
        if(!state.gameOver && state.rules.defaultTeam.core()!=null)state.rules.defaultTeam.items().each((i,n)->{if(n>0)items.put(i.name,n);});
        return items;
    }
    private Object save(){
        if(war!=null){war.beach.save(slot);return "";}
        sector.info.waves=state.rules.waves;sector.info.attack=state.rules.attackMode;
        SaveIO.save(slot);
        sector.saveInfo();
        Core.settings.forceSave();
        return Core.settings.get(key,null);
    }
    private void shutdown(){
        try{logic.reset();}catch(Throwable ignored){}
        try{net.dispose();}catch(Throwable ignored){}
        for(Object o:new Object[]{asyncCore,pathfinder,controlPath,Vars.class,net,Core.settings,arc.Settings.class}){
            if(o==null)continue;
            Class<?> c=o instanceof Class?(Class<?>)o:o.getClass();
            for(java.lang.reflect.Field f:c.getDeclaredFields()){
                if(!ExecutorService.class.isAssignableFrom(f.getType()))continue;
                try{
                    f.setAccessible(true);
                    ExecutorService ex=(ExecutorService)f.get(o instanceof Class?Core.settings:o);
                    if(ex!=null){
                        ex.shutdown();
                        if(!ex.awaitTermination(500,TimeUnit.MILLISECONDS))ex.shutdownNow();
                    }
                }catch(Exception ignored){}
            }
        }
        try{if(Core.assets!=null)Core.assets.dispose();}catch(Throwable ignored){}
        for(ApplicationListener l:Core.app.getListeners())try{l.dispose();}catch(Throwable ignored){}
        if(mods!=null)for(mindustry.mod.Mods.LoadedMod m:mods.list())try{
            if(m.loader instanceof Closeable)((Closeable)m.loader).close();
            m.dispose();
        }catch(Throwable ignored){}
    }
    @Override public Object apply(Object[] a){
        try{
            switch((String)a[0]){
                case "profile-begin":{
                    Thread owner=Thread.currentThread();
                    profileTask=new FutureTask<>(()->Telemetry.sampleThread(owner,(String)a[1],(Map<String,String>)a[2]));
                    Thread sampling=new Thread(profileTask,"mmcps-jvm-profiler");
                    sampling.setDaemon(true);sampling.start();return null;
                }
                case "profile-result":return profileTask!=null&&profileTask.isDone()?profileTask.get():null;
                case "profile":profile=(String)a[1];planets=(String)a[2];epoch=a.length>3?(String)a[3]:null;return null;
                case "fence":return null;
                case "pad-mode":Compat.padMode(sector.planet,(Boolean)a[1]);
                    state.rules.tags.put(PadNetwork.channel,(Boolean)a[1]?"legacy":"1");return null;
                case "imports":pads.replace(sector,(Map<String,Float>)a[1]);return null;
                case "route":sector.info.destination=sector.planet.sectors.get((Integer)a[1]);return null;
                case "credit":return Freight.credit(content.item((String)a[1]),(Integer)a[2]);
                case "init":init(a);return null;
                case "join":add(a);return null;
                case "leave":remove((Long)a[1]);return null;
                case "input":receive(a);return null;
                case "build-access":{Peer c=peers.get((Long)a[1]);if(c!=null)c.build=(Boolean)a[2];return null;}
                case "admin":{Peer c=peers.get((Long)a[1]);if(c!=null)c.player.admin=(Boolean)a[2];return null;}
                case "tick":return tick(a);
                case "unlock":unlock((String)a[1]);return null;
                case "save":return save();
                case "items":return inventory();
                case "schematic":selectedCore=(String)a[1];return null;
                case "refund":
                case "charge":{
                    boolean refund=a[0].equals("refund");
                    if(state.gameOver||state.rules.defaultTeam.core()==null||!refund&&(state.rules.waves||state.rules.attackMode))return false;
                    Map<String,Integer> amounts=(Map<String,Integer>)a[1];
                    for(Map.Entry<String,Integer> e:amounts.entrySet()){
                        Item i=content.item(e.getKey());
                        if(i==null||e.getValue()<=0)return false;
                        int stock=state.rules.defaultTeam.items().get(i);
                        if((refund?state.rules.defaultTeam.core().storageCapacity-stock:stock)<e.getValue())return false;
                    }
                    amounts.forEach((name,n)->{
                        if(refund)state.rules.defaultTeam.items().add(content.item(name),n);
                        else state.rules.defaultTeam.items().remove(content.item(name),n);
                    });
                    return refreshedInventory();
                }
                case "take":{
                    Item item=content.item((String)a[1]);int amount=(Integer)a[2];
                    if(item==null||state.gameOver||state.rules.defaultTeam.core()==null||state.rules.defaultTeam.items().get(item)<amount)return false;
                    state.rules.defaultTeam.items().remove(item,amount);return refreshedInventory();
                }
                case "shutdown":shutdown();return null;
                default:if(war!=null&&((String)a[0]).startsWith("war-"))return war.command(a);throw new IllegalArgumentException("Unknown worker request");
            }
        }catch(Exception ex){throw new IllegalStateException(ex);}
    }
}

