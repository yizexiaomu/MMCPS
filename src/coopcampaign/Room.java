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
    final ExecutorService executor;
    final Queue<Object[]> out=new ConcurrentLinkedQueue<>();
    final Path work,stage;
    final Function<Object[],Object> entry;
    final Map<Long,NetConnection> clients=new HashMap<>();
    final CampaignServer campaign;
    Future<Object> frame;
    Saves.SaveSlot hidden;
    double tick;
    int wave,players;
    boolean paused=true,lost,failed,keep;
    String thread="?";
    int queued;
    @SuppressWarnings("unchecked")
    Room(CampaignServer campaign,Sector s) throws Exception{
        this.campaign=campaign;sector=s;name=Parallel.key(s);
        URL game=Vars.class.getProtectionDomain().getCodeSource().getLocation();
        URL plugin=mods.locateMod("coop-campaign-server").file.file().toURI().toURL();
        loader=new URLClassLoader(new URL[]{plugin,game},ClassLoader.getSystemClassLoader().getParent());
        work=Files.createTempDirectory(dataDirectory.child("campaign-workers").file().toPath(),s.planet.name+"-"+s.id+"-");
        stage=work.resolve("live.msav");
        executor=Executors.newSingleThreadExecutor(r->{
            Thread t=new Thread(r,"campaign-"+name);t.setDaemon(true);t.setContextClassLoader(loader);return t;
        });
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
        call("init",(Consumer<Object[]>)out::add,work.toString(),seed,sector.planet.name,sector.id,stage.toString(),
            l.from==null?-1:l.from.id,cargo,state.rules.tags.get("coop-atlas-160"),state.rules.tags.get("coop-clock-160"));
    }
    String metaKey(){return sector.planet.name+"-s-"+sector.id+"-info";}
    Object call(Object... a){
        try{return executor.submit(()->entry.apply(a)).get(35,TimeUnit.SECONDS);}
        catch(Exception e){if(e instanceof TimeoutException)failed=true;throw new IllegalStateException("Sector "+name+" / "+a[0],e);}
    }
    void queue(Object... a){
        if(failed)return;
        if(++queued>2048 && a[0].equals("input")){
            NetConnection peer=clients.get((Long)a[1]);
            if(peer!=null)peer.close();
            return;
        }
        executor.execute(()->{try{entry.apply(a);}catch(Throwable t){out.add(new Object[]{"error",t});}});
    }
    void begin(){
        if(failed)return;
        queued=0;
        frame=executor.submit(()->entry.apply(new Object[]{"tick",delta,clock,rate}));
    }
    float delta,rate;
    String clock;
    void finish(){
        if(frame==null)return;
        try{
            Object[] v=(Object[])frame.get(10,TimeUnit.SECONDS);
            tick=((Number)v[0]).doubleValue();wave=(Integer)v[1];players=(Integer)v[2];paused=(Boolean)v[3];
            lost=(Boolean)v[4];thread=(String)v[5];
        }catch(Exception e){failed=true;Log.err(e);}finally{frame=null;}
    }
    ItemSeq stock(){
        ItemSeq items=new ItemSeq();
        if(!failed && !lost)((Map<String,Integer>)call("items")).forEach((n,k)->{Item i=content.item(n);if(i!=null)items.set(i,k);});
        return items;
    }
    void debit(Item i,int n){
        if(!Boolean.TRUE.equals(call("take",i.name,n)))throw new IllegalStateException("Live inventory changed");
    }
    void commit() throws IOException{
        if(failed)throw new IOException("Cannot overwrite save from failed sector "+name);
        Object meta=call("save");
        if(!(meta instanceof byte[] || meta instanceof String) || !SaveIO.isSaveValid(new arc.files.Fi(stage.toFile())))
            throw new IOException("Invalid staged save "+name);
        Path target=campaign.file(sector).file().toPath();
        Path temp=Files.createTempFile(target.getParent(),"coop-",".tmp");
        try{
            Files.copy(stage,temp,StandardCopyOption.REPLACE_EXISTING);
            if(Files.isRegularFile(target))Files.copy(target,SaveIO.backupFileFor(campaign.file(sector)).file().toPath(),StandardCopyOption.REPLACE_EXISTING);
            try{Files.move(temp,target,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
            catch(AtomicMoveNotSupportedException ex){Files.move(temp,target,StandardCopyOption.REPLACE_EXISTING);}
        }finally{Files.deleteIfExists(temp);}
        Core.settings.put(metaKey(),meta);
        sector.loadInfo();
        campaign.bindSlot(sector);
        if(lost)sector.info.hasCore=false;
        sector.saveInfo();
    }
    void drain(Parallel owner){
        for(Object[] msg;(msg=out.poll())!=null;){
            String op=(String)msg[0];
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
        try{if(!failed)call("shutdown");else executor.submit(()->entry.apply(new Object[]{"shutdown"})).get(750,TimeUnit.MILLISECONDS);}catch(Throwable t){Log.err(t);keep=true;}
        executor.shutdownNow();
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
