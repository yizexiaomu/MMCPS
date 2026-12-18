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

/** A serial executor drives either an isolated loader or a separate JVM. The host owns all public sockets. */
final class Room implements AutoCloseable{
    final Sector sector;
    final String name;
    final URLClassLoader loader;
    final WorkerPlan plan;
    final WorkerLink link;
    String runtime(){return link==null?"多线程":link.stats();}
    double heapMiB(){return link==null?-1:link.used/1048576d;}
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
    private long due;
    volatile Thread worker;
    volatile int target=60;
    volatile boolean background;
    long emptySince=Time.millis();
    boolean wasOccupied,fighting;
    double load,tps,average;
    private volatile String metric="…";
    String performance(){
        return runtime()+" · "+metric+" · Q "+inputs.get()+"/"+outgoing.get()+" · "+Math.max(0,(System.nanoTime()-heartbeat)/1_000_000L)+" ms";
    }

    private void emit(Object[] m){
        if(closed)return;
        if(m[0].equals("freight")){cargo.add(m);return;}
        if(outgoing.incrementAndGet()>16384){outgoing.decrementAndGet();failure=new IOException("Outbound queue limit");return;}
        out.add(m);
    }
    boolean prepared(long id){
        if(failure!=null||failed||closed||link!=null&&link.dead())return false;
        for(Object[] msg:out)if("world".equals(msg[0])&&Long.valueOf(id).equals(msg[1])&&((byte[])msg[2]).length>0)return true;
        return false;
    }
    boolean hasCargo(){return !cargo.isEmpty();}
    void collect(Freight f){for(Object[] m;(m=cargo.poll())!=null;)f.record(sector,(Integer)m[1],(String)m[2],(Integer)m[3]);}
    private int holds;
    void hold(){if(holds++==0)held=true;}
    void fence(){if(failed)throw new IllegalStateException("Offline "+name);call("fence");}
    void release(){if(--holds==0)held=false;}
    void time(String clock,float rate){Object[] v=timing;if(v==null || !clock.equals(v[1]) || (Float)v[2]!=rate)timing=new Object[]{"tick",clock,rate};}
    void runAsync(String clock,float rate){
        time(clock,rate);emptySince=Time.millis();heartbeat=due=System.nanoTime();
        executor.execute(this::step);
    }
    private void step(){
        if(closed||failure!=null)return;
        long start=System.nanoTime();
        try{
            if(!held){
                Object[] t=timing;
                Object[] v=(Object[])entry.apply(new Object[]{"tick",1f,t[1],t[2],background});
                sample=v;metric=(String)v[10];
            }
            heartbeat=System.nanoTime();
            // Accumulate deadlines, not OS wake-up latency. Drop long stalls rather
            // than replaying seconds of simulation in a burst after a save or GC.
            long period=1_000_000_000L/Math.max(1,target);
            due+=period;
            if(held||heartbeat-due>period*2L)due=heartbeat+Math.max(0,period-(heartbeat-start));
            if(!closed)executor.schedule(this::step,Math.max(0,due-heartbeat),TimeUnit.NANOSECONDS);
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
        if(failure!=null || link!=null&&link.dead() || !held && System.nanoTime()-heartbeat>12_000_000_000L){
            failed=true;Log.err("Sector @ stopped: @",name,failure!=null?failure:link!=null&&link.dead()?"process exited":"heartbeat timeout");return;
        }
        Object[] v=sample;if(v==null)return;
        fighting=(Boolean)v[11];load=(Double)v[12];tps=(Double)v[13];average=(Double)v[14];
        tick=((Number)v[0]).doubleValue();wave=(Integer)v[1];players=(Integer)v[2];paused=(Boolean)v[3];
        lost=(Boolean)v[4];thread=(String)v[5];mask=(Integer)v[6];preview=(Map<String,Integer>)v[7];assault=(Integer)v[8];exports=(Map<String,Float>)v[9];
    }
    final Queue<Object[]> out=new ConcurrentLinkedQueue<>();
    final Path work,stage;
    final String fingerprint;
    final Function<Object[],Object> entry;
    final Map<Long,NetConnection> clients=new HashMap<>();
    final CampaignServer campaign;
    Saves.SaveSlot hidden;
    double tick;
    int wave,players,mask,assault;
    boolean paused=true,lost,failed,keep;
    long lastSnapshot=Time.millis();
    String thread="?";
    Room(CampaignServer campaign,Sector s) throws Exception{this(campaign,s,WorkerPlan.current());}
    @SuppressWarnings("unchecked")
    Room(CampaignServer campaign,Sector s,WorkerPlan policy) throws Exception{
        plan=policy;
        this.campaign=campaign;sector=s;name=Parallel.key(s);
        URL game=Vars.class.getProtectionDomain().getCodeSource().getLocation();
        URL plugin=mods.locateMod("coop-campaign-server").file.file().toURI().toURL();
        work=Files.createTempDirectory(dataDirectory.child("campaign-workers").file().toPath(),s.planet.name+"-"+s.id+"-");
        stage=work.resolve("live.msav");
        fingerprint=ModProfile.stage(work);
        link=plan.process?new WorkerLink(plan,work,Paths.get(plugin.toURI()),Paths.get(game.toURI()),this::emit):null;
        loader=plan.process?null:new URLClassLoader(new URL[]{plugin,game},ClassLoader.getSystemClassLoader().getParent());
        executor=new ScheduledThreadPoolExecutor(1,r->{
            Thread t=new Thread(r,"campaign-"+name);worker=t;t.setDaemon(true);if(loader!=null)t.setContextClassLoader(loader);return t;
        });
        executor.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
        if(link!=null){entry=link;return;}
        try{
            entry=executor.submit(()->(Function<Object[],Object>)loader.loadClass("coopcampaign.Lane").getConstructor().newInstance()).get(25,TimeUnit.SECONDS);
        }catch(Exception e){executor.shutdownNow();loader.close();throw e;}
    }
    void start(Launch l) throws Exception{await(startAsync(l),"init");}
    Future<Object> startAsync(Launch l)throws Exception{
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
        Object[] args={"init",(Consumer<Object[]>)this::emit,work.toString(),seed,sector.planet.name,sector.id,stage.toString(),
            l.from==null?-1:l.from.id,cargo,state.rules.tags.get("coop-atlas-160"),state.rules.tags.get("coop-clock-160")};
        boolean legacy=Compat.legacyPads(sector.planet);
        String selectedCore=l.schematic==null?"":l.schematic.findCore().name;
        String names=ModProfile.planets();
        return executor.submit(()->{
            entry.apply(new Object[]{"profile",fingerprint,names});
            entry.apply(new Object[]{"schematic",selectedCore});
            entry.apply(args);return entry.apply(new Object[]{"pad-mode",legacy});
        });
    }
    void battle(Path existing,boolean npc,long seed,boolean first,int side,String core,String left,String right)throws IOException{
        await(battleAsync(existing,npc,seed,first,side,core,left,right),"init");
        mask=(Integer)call("war-mask",0);
    }
    Future<Object> battleAsync(Path existing,boolean npc,long seed,boolean first,int side,String core,String left,String right)throws IOException{
        if(Files.isRegularFile(existing))Files.copy(existing,stage);
        Object[] args={"init",(Consumer<Object[]>)this::emit,work.toString(),Collections.emptyMap(),sector.planet.name,sector.id,stage.toString(),
            -1,Collections.emptyMap(),"0","1,0,admin",npc,seed,first,side,core,left,right};
        String epoch=campaign.war.epoch;
        return executor.submit(()->{
            entry.apply(new Object[]{"profile",fingerprint,"serpulo",epoch});return entry.apply(args);
        });
    }
    String metaKey(){return sector.planet.name+"-s-"+sector.id+"-info";}
    Future<Object> submit(Object... a){return executor.submit(()->entry.apply(a));}
    Object call(Object... a){
        if(failed||closed&&!"shutdown".equals(a[0]))throw new IllegalStateException("Offline "+name);
        return await(submit(a),(String)a[0]);
    }
    Object await(Future<Object> future,String op){
        try{return future.get(op.equals("fence")?2:link!=null&&op.equals("shutdown")?3:35,TimeUnit.SECONDS);}
        catch(Exception e){
            if(e instanceof TimeoutException || link!=null&&link.dead()){
                failed=true;
                if(link!=null)link.terminate();
            }
            if(e instanceof InterruptedException)Thread.currentThread().interrupt();
            throw new IllegalStateException("Sector "+name+" / "+op,e);
        }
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
        executor.execute(()->{try{if(!closed)entry.apply(a);}catch(Throwable t){if(link!=null&&link.dead())failure=t;else emit(new Object[]{"error",t});}finally{if(input)inputs.decrementAndGet();}});
    }
    boolean contributes(mindustry.content.TechTree.TechNode node){
        if(sample==null)return true;
        for(int i=0;i<node.requirements.length;i++){
            ItemStack need=node.requirements[i];
            if(node.finishedRequirements[i].amount<need.amount&&preview.getOrDefault(need.item.name,0)>0)return true;
        }
        return false;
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
    // Accept the worker's post-transaction inventory before releasing the fence.
    // Otherwise the previous frame can hide a refund until the next periodic sample.
    private boolean transact(Object... args){
        if(!held)throw new IllegalStateException("Unfenced inventory change "+name);
        Object value=call(args);
        if(!(value instanceof Map))return false;
        preview=(Map<String,Integer>)value;
        sample=null;
        return true;
    }
    void debit(Item i,int n){
        if(!transact("take",i.name,n))throw new IllegalStateException("Live inventory changed");
    }
    private Map<String,Integer> amounts(ItemSeq cost){
        Map<String,Integer> amounts=new LinkedHashMap<>();
        cost.each((item,n)->{if(n>0)amounts.put(item.name,n);});
        return amounts;
    }
    boolean charge(ItemSeq cost){return transact("charge",amounts(cost));}
    void refund(ItemSeq cost){
        if(failed)return;
        try{if(!transact("refund",amounts(cost)))failed=true;}
        catch(RuntimeException e){failed=true;Log.err(e);}
    }
    void applyMeta(Object meta)throws IOException{
        if(!(meta instanceof byte[] || meta instanceof String) || !GroupSave.valid(stage))
            throw new IOException("Invalid staged save "+name);
        Core.settings.put(metaKey(),meta);
        sector.loadInfo();
        campaign.bindSlot(sector);
        if(lost)sector.info.hasCore=false;
        sector.saveInfo();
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
            if(op.equals("chat")&&con.player!=null){
                Operations ops=campaign.ops;
                ops.ordinary(con.player,(String)msg[2],true);
            }
            if(op.equals("command"))owner.forward(con,(String)msg[2]);
            if(op.equals("close"))con.close();
        }
    }
    // Do not wait on the application thread for a stalled executor. Never stop a
    // Java thread forcibly. This loader has private files and cannot publish again.
    void quarantine(){
        if(closed)return;
        closed=true;held=true;
        out.clear();cargo.clear();
        if(link!=null){
            link.terminate();executor.shutdownNow();
            Log.warn("Quarantined process @, retaining @",name,work);
            return;
        }
        executor.execute(()->{
            try{entry.apply(new Object[]{"shutdown"});}catch(Throwable ignored){}
            try{loader.close();}catch(IOException ignored){}
        });
        executor.shutdown();
        Log.warn("Quarantined sector @, retaining @",name,work);
    }
    @Override public void close(){
        if(closed)return;
        if(failed){quarantine();return;}
        closed=true;held=true;
        try{call("shutdown");}catch(Throwable t){Log.err(t);keep=true;}
        if(link!=null)link.finish();
        executor.shutdownNow();
        try{if(!executor.awaitTermination(2,TimeUnit.SECONDS)){keep=true;Log.err("Sector executor still stopping: @",name);return;}}catch(InterruptedException x){Thread.currentThread().interrupt();keep=true;return;}
        if(loader!=null)try{loader.close();}catch(IOException e){Log.err(e);}
        clients.clear();out.clear();
        if(failed || keep)Log.warn("Retaining sector recovery data in @",work);
        if(!failed && !keep && work.getParent().equals(dataDirectory.child("campaign-workers").file().toPath())){
            try(java.util.stream.Stream<Path> stream=Files.walk(work)){
                stream.sorted(Comparator.reverseOrder()).forEach(p->{try{Files.deleteIfExists(p);}catch(IOException ignored){}});
            }catch(IOException ignored){}
        }
    }
}
