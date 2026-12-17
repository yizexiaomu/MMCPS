package coopcampaign;

import arc.Core;
import arc.util.*;
import mindustry.Vars;
import mindustry.game.*;
import mindustry.gen.*;
import mindustry.io.SaveIO;
import mindustry.net.*;
import mindustry.type.*;
import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import static mindustry.Vars.*;
import static coopcampaign.CampaignServer.*;

/** One class loader and one serial executor per additional live sector. No subprocess or extra port. */
final class Room implements AutoCloseable{
    final Sector sector;
    final String name;
    final URLClassLoader loader;
    final ScheduledThreadPoolExecutor executor;
    // Worker publishes immutable samples. Only the coordinator touches clients or the campaign Sector.
    private final java.util.concurrent.atomic.AtomicInteger inputs=new java.util.concurrent.atomic.AtomicInteger();
    private final java.util.concurrent.atomic.AtomicInteger outgoing=new java.util.concurrent.atomic.AtomicInteger();
    private final Queue<Object[]> cargo=new ConcurrentLinkedQueue<>();
    private volatile Object[] sample;
    Map<String,Float> exports,imports;
    private Map<String,Integer> preview=Collections.emptyMap();
    private volatile Object[] timing;
    private volatile boolean closed,held;
    private volatile Throwable failure;
    private volatile long heartbeat;
    private static final long period=1_000_000_000L/60;
    private void emit(Object[] m){
        if(closed)return;
        if(m[0].equals("freight")){cargo.add(m);return;}
        if(outgoing.incrementAndGet()>16384){outgoing.decrementAndGet();failure=new IOException("Outbound queue limit");return;}
        out.add(m);
    }
    void collect(Freight f){for(Object[] m;(m=cargo.poll())!=null;)f.record(sector,(Integer)m[1],(String)m[2],(Integer)m[3]);}
    private int holds;
    void hold(){if(holds++==0)held=true;}
    void fence(){if(!failed)call("fence");}
    void release(){if(--holds==0)held=false;}
    void time(String clock,float rate){Object[] v=timing;if(v==null || !clock.equals(v[1]) || (Float)v[2]!=rate)timing=new Object[]{"tick",clock,rate};}
    void runAsync(String clock,float rate){
        time(clock,rate);heartbeat=System.nanoTime();
        executor.execute(this::step);
    }
    private void step(){
        if(closed||failure!=null)return;
        long start=System.nanoTime();
        try{
            if(!held){
                Object[] t=timing;
                Object[] v=(Object[])entry.apply(new Object[]{"tick",1f,t[1],t[2]});
                sample=v;
            }
            heartbeat=System.nanoTime();
            if(!closed)executor.schedule(this::step,Math.max(0,period-(heartbeat-start)),TimeUnit.NANOSECONDS);
        }catch(Throwable x){if(!closed)failure=x;}
    }
    // The coordinator holds this worker at a fence. A pre-landing sample may never undo an accepted landing.
    int refreshMask(){
        if(!held)throw new IllegalStateException("Unfenced ownership refresh");
        mask=(Integer)call("war-mask",0);
        sample=null;
        return mask;
    }
    void observe(){
        if(failed||closed||timing==null)return;
        if(failure!=null || !held && System.nanoTime()-heartbeat>12_000_000_000L){
            failed=true;Log.err("Sector @ stopped: @",name,failure==null?"heartbeat timeout":failure);return;
        }
        Object[] v=sample;if(v==null)return;
        tick=((Number)v[0]).doubleValue();wave=(Integer)v[1];players=(Integer)v[2];paused=(Boolean)v[3];
        lost=(Boolean)v[4];thread=(String)v[5];mask=(Integer)v[6];preview=(Map<String,Integer>)v[7];assault=(Integer)v[8];exports=(Map<String,Float>)v[9];
    }
    final Queue<Object[]> out=new ConcurrentLinkedQueue<>();
    final Path work,stage;
    final Function<Object[],Object> entry;
    final Map<Long,NetConnection> clients=new HashMap<>();
    final CampaignServer campaign;
    Saves.SaveSlot hidden;
    double tick;
    int wave,players,mask,assault;
    boolean paused=true,lost,failed,keep;
    String thread="?";
    @SuppressWarnings("unchecked")
    Room(CampaignServer campaign,Sector s) throws Exception{
        this.campaign=campaign;sector=s;name=Parallel.key(s);
        URL game=Vars.class.getProtectionDomain().getCodeSource().getLocation();
        URL plugin=mods.locateMod("coop-campaign-server").file.file().toURI().toURL();
        loader=new URLClassLoader(new URL[]{plugin,game},ClassLoader.getSystemClassLoader().getParent());
        work=Files.createTempDirectory(dataDirectory.child("campaign-workers").file().toPath(),s.planet.name+"-"+s.id+"-");
        stage=work.resolve("live.msav");
        executor=new ScheduledThreadPoolExecutor(1,r->{
            Thread t=new Thread(r,"campaign-"+name);t.setDaemon(true);t.setContextClassLoader(loader);return t;
        });
        executor.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
        try{
            entry=executor.submit(()->(Function<Object[],Object>)loader.loadClass("coopcampaign.Lane").getConstructor().newInstance()).get(25,TimeUnit.SECONDS);
        }catch(Exception e){executor.shutdownNow();loader.close();throw e;}
    }
    void start(Launch l) throws Exception{
        Map<String,Object> seed=new HashMap<>();
        for(String k:Core.settings.keys()){
            if(k.equals(metaKey()) || k.endsWith("-unlocked") || k.endsWith("-campaign-rules") || k.equals("locale")){
                Object value=Core.settings.get(k,null);
                if(value instanceof byte[])value=((byte[])value).clone();
                if(value!=null)seed.put(k,value);
            }
        }
        if(sector.save!=null){
            arc.files.Fi src=campaign.file(sector);
            if(!src.exists())src=SaveIO.backupFileFor(src);
            Files.copy(src.file().toPath(),stage);
        }
        Map<String,Integer> cargo=new HashMap<>();
        l.cargo.each((it,n)->{if(n>0)cargo.put(it.name,n);});
        call("init",(Consumer<Object[]>)this::emit,work.toString(),seed,sector.planet.name,sector.id,stage.toString(),
            l.from==null?-1:l.from.id,cargo,state.rules.tags.get("coop-atlas-160"),state.rules.tags.get("coop-clock-160"));
        call("pad-mode",Compat.legacyPads(sector.planet));
    }
    void battle(Path existing,boolean npc,long seed,boolean first,int side,String core,String left,String right)throws IOException{
        if(Files.isRegularFile(existing))Files.copy(existing,stage);
        call("init",(Consumer<Object[]>)this::emit,work.toString(),Collections.emptyMap(),sector.planet.name,sector.id,stage.toString(),
            -1,Collections.emptyMap(),"0","1,0,admin",npc,seed,first,side,core,left,right);
        mask=(Integer)call("war-mask",0);
    }
    String metaKey(){return sector.planet.name+"-s-"+sector.id+"-info";}
    Object call(Object... a){
        try{return executor.submit(()->entry.apply(a)).get(35,TimeUnit.SECONDS);}
        catch(Exception e){if(e instanceof TimeoutException)failed=true;throw new IllegalStateException("Sector "+name+" / "+a[0],e);}
    }
    void queue(Object... a){
        if(failed)return;
        if(closed)return;
        boolean input=a[0].equals("input");
        if(input && inputs.incrementAndGet()>2048){
            inputs.decrementAndGet();
            NetConnection peer=clients.get((Long)a[1]);
            if(peer!=null)peer.close();
            return;
        }
        executor.execute(()->{try{if(!closed)entry.apply(a);}catch(Throwable t){emit(new Object[]{"error",t});}finally{if(input)inputs.decrementAndGet();}});
    }
    ItemSeq displayStock(){
        ItemSeq stock=new ItemSeq();
        preview.forEach((name,value)->{Item i=content.item(name);if(i!=null)stock.set(i,value);});
        return stock;
    }
    ItemSeq stock(){
        ItemSeq items=new ItemSeq();
        if(!failed && !lost)((Map<String,Integer>)call("items")).forEach((n,k)->{Item i=content.item(n);if(i!=null)items.set(i,k);});
        return items;
    }
    void debit(Item i,int n){
        if(!Boolean.TRUE.equals(call("take",i.name,n)))throw new IllegalStateException("Live inventory changed");
    }
    void prepareSave() throws IOException{
        if(failed)throw new IOException("Cannot overwrite save from failed sector "+name);
        Object meta=call("save");
        if(!(meta instanceof byte[] || meta instanceof String) || !SaveIO.isSaveValid(new arc.files.Fi(stage.toFile())))
            throw new IOException("Invalid staged save "+name);
        Core.settings.put(metaKey(),meta);
        sector.loadInfo();
        campaign.bindSlot(sector);
        if(lost)sector.info.hasCore=false;
        sector.saveInfo();
    }
    void stageSave(Path generation)throws IOException{
        prepareSave();
        Files.copy(stage,generation.resolve(campaign.file(sector).name()));
    }
    void commit() throws IOException{
        prepareSave();
        Path target=campaign.file(sector).file().toPath();
        Path temp=Files.createTempFile(target.getParent(),"coop-",".tmp");
        try{
            Files.copy(stage,temp,StandardCopyOption.REPLACE_EXISTING);
            if(Files.isRegularFile(target))Files.copy(target,SaveIO.backupFileFor(campaign.file(sector)).file().toPath(),StandardCopyOption.REPLACE_EXISTING);
            try{Files.move(temp,target,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
            catch(AtomicMoveNotSupportedException ex){Files.move(temp,target,StandardCopyOption.REPLACE_EXISTING);}
        }finally{Files.deleteIfExists(temp);}
    }
    void drain(Parallel owner){
        for(Object[] msg;(msg=out.poll())!=null;){
            outgoing.decrementAndGet();
            String op=(String)msg[0];
            if(op.equals("raid")){
                if(owner.game.war.exp.allowed(sector,(Integer)msg[1]))
                    owner.game.war.exp.notifyTeam((Integer)msg[1],"#"+sector.id+" · "+msg[2]);
                continue;
            }
            if(op.equals("unlock")){owner.unlock((String)msg[1]);continue;}
            if(op.equals("capture")||op.equals("lost")){owner.saveSoon=true;continue;}
            if(op.equals("error")){Log.err((Throwable)msg[1]);continue;}
            NetConnection con=clients.get((Long)msg[1]);
            if(con==null||!con.isConnected()||con.kicked)continue;
            if(op.equals("send"))con.send(ByteBuffer.wrap((byte[])msg[2]),(Boolean)msg[3]);
            if(op.equals("world")){
                Packets.WorldStream ws=new Packets.WorldStream();
                ws.stream=new ByteArrayInputStream((byte[])msg[2]);con.sendStream(ws);
            }
            if(op.equals("command"))owner.forward(con,(String)msg[2]);
            if(op.equals("close"))con.close();
        }
    }
    @Override public void close(){
        if(closed)return;
        closed=true;held=true;
        try{if(!failed)call("shutdown");else executor.submit(()->entry.apply(new Object[]{"shutdown"})).get(750,TimeUnit.MILLISECONDS);}catch(Throwable t){Log.err(t);keep=true;}
        executor.shutdownNow();
        try{if(!executor.awaitTermination(2,TimeUnit.SECONDS)){keep=true;Log.err("Sector executor still stopping: @",name);return;}}catch(InterruptedException x){Thread.currentThread().interrupt();keep=true;return;}
        try{loader.close();}catch(IOException e){Log.err(e);}
        clients.clear();out.clear();
        if(failed || keep)Log.warn("Retaining sector recovery data in @",work);
        if(!failed && !keep && work.getParent().equals(dataDirectory.child("campaign-workers").file().toPath())){
            try(java.util.stream.Stream<Path> stream=Files.walk(work)){
                stream.sorted(Comparator.reverseOrder()).forEach(p->{try{Files.deleteIfExists(p);}catch(IOException ignored){}});
            }catch(IOException ignored){}
        }
    }
}
