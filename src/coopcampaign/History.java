package coopcampaign;

import arc.Core;
import arc.util.*;
import mindustry.type.*;
import mindustry.gen.Player;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import static mindustry.Vars.*;

/** Each immutable generation holds one world and exactly its own SectorInfo.
 * The normal ready/mirror installer is the only path back to live state. */
final class History{
    final CampaignServer g;
    final Path root;
    int interval=Core.settings.getInt("coop-history-minutes",15);
    int retain=Core.settings.getInt("coop-history-retain",8);
    long next;
    final Deque<Sector> pending=new ArrayDeque<>();
    long nextWrite;
    History(CampaignServer game){
        g=game;root=g.saves.dir.resolve(".history");schedule();
    }
    void schedule(){next=Time.millis()+interval*60000L;pending.clear();}
    String settings(){return "区块备份 · interval "+interval+" min · keep "+retain;}
    Path folder(Sector s){return root.resolve(g.file(s).name());}
    String key(Sector s){return s.planet.name+"-s-"+s.id+"-info";}
    List<String> list(Sector s)throws IOException{
        List<String> result=new ArrayList<>();
        if(Files.isDirectory(folder(s)))try(DirectoryStream<Path> dirs=Files.newDirectoryStream(folder(s))){
            for(Path p:dirs)if(Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS)&&p.getFileName().toString().matches("[0-9]{13}"))result.add(p.getFileName().toString());
        }
        result.sort(Collections.reverseOrder());return result;
    }
    String label(String id){
        return new java.text.SimpleDateFormat("MM-dd HH:mm:ss").format(new Date(Long.parseLong(id)))+" · "+id;
    }
    void tick(long now){
        if(!g.running()||g.multi.inFrame||interval==0||state.gameOver)return;
        if(now>=next&&pending.isEmpty()){
            schedule();
            for(Planet p:CampaignServer.planets)for(Sector s:p.sectors)if(s.hasBase())pending.add(s);
        }
        if(pending.isEmpty()||now<nextWrite)return;
        nextWrite=now+1000;
        Sector s=pending.remove();
        if(s.hasBase())try{backup(s,true);}catch(Exception e){Log.err("Scheduled sector backup failed @",Parallel.key(s));Log.err(e);}
    }
    String backup(Sector s,boolean prune)throws IOException{
        Room r=g.multi.rooms.get(s);
        if(!g.running()||g.multi.inFrame||state.gameOver||s.save==null||r!=null&&(r.failed||r.lost))throw new IOException("Sector not available");
        if(r!=null?!g.saveRoom(r):s==state.getSector()&&!g.checkpointSafe(Collections.emptyList()))throw new IOException("Checkpoint failed");
        g.saves.recover();
        Path file=g.file(s).file().toPath();
        g.saves.repair(file);
        if(!GroupSave.valid(file)||!Core.settings.has(key(s)))throw new IOException("Missing map or sector info");
        Path home=Files.createDirectories(folder(s)),temp=Files.createTempDirectory(home,".new-");
        long n=System.currentTimeMillis();while(Files.exists(home.resolve(""+n)))n++;
        String id=Long.toString(n);
        try{
            Files.copy(file,temp.resolve("world.msav"));
            g.saves.metadata(temp,key(s));
            Properties info=new Properties();
            info.setProperty("sector",Parallel.key(s));info.setProperty("build",mindustry.core.Version.buildString());
            info.setProperty("mods",ModProfile.signature());
            for(String name:Arrays.asList("world.msav","campaign.meta"))info.setProperty(name,GroupSave.hash(temp.resolve(name)));
            try(OutputStream out=Files.newOutputStream(temp.resolve("snapshot.properties"))){info.store(out,"Coop Campaign");}
            GroupSave.replace(temp,home.resolve(id));
        }finally{GroupSave.clear(temp);}
        if(prune)trim(s);
        Log.info("History saved @ @",Parallel.key(s),id);
        return id;
    }
    void trim(Sector s)throws IOException{
        List<String> all=list(s);
        for(int i=retain;i<all.size();i++){
            Path p=folder(s).resolve(all.get(i));
            if(Files.isRegularFile(p.resolve("snapshot.properties")))GroupSave.clear(p);
        }
    }
    void validate(Sector s,Path dir)throws IOException{
        Properties info=new Properties();
        try(InputStream in=Files.newInputStream(dir.resolve("snapshot.properties"))){info.load(in);}
        for(String n:Arrays.asList("world.msav","campaign.meta"))if(!GroupSave.hash(dir.resolve(n)).equals(info.getProperty(n)))throw new IOException("Backup checksum mismatch");
        if(!Parallel.key(s).equals(info.getProperty("sector"))||!mindustry.core.Version.buildString().equals(info.getProperty("build"))||
           !ModProfile.signature().equals(info.getProperty("mods"))||!GroupSave.valid(dir.resolve("world.msav")))throw new IOException("Backup environment mismatch");
        try(DataInputStream in=new DataInputStream(Files.newInputStream(dir.resolve("campaign.meta")))){
            if(!in.readBoolean()||!key(s).equals(in.readUTF()))throw new IOException("Wrong sector info");
            int type=in.readByte(),n=in.readInt();
            if((type!=3&&type!=4)||n<1||n>64000000||in.skipBytes(n)!=n||in.readBoolean()||in.read()!=-1)throw new IOException("Incomplete sector info");
        }
    }
    String restore(Sector s,String id)throws IOException{
        if(!list(s).contains(id))return "未找到该历史版本。";
        Room r=g.multi.rooms.get(s);
        if(!g.running()||state.gameOver||g.multi.inFrame||s.save==null||g.multi.population(s)>0&&g.multi.live(s)||
           r!=null&&(r.failed||r.lost||r.hasCargo())||g.freight.involved(s))return "回档前请撤离该区玩家并结清在途物资。";
        Path dir=folder(s).resolve(id);
        validate(s,dir);
        long before;
        String rescue;
        try(SectorBatch lock=new SectorBatch(r==null?Collections.emptyList():Collections.singleton(r))){
            rescue=backup(s,false);
            if(g.freight.involved(s))return "回档前请撤离该区玩家并结清在途物资。";
            Path stage=g.saves.start();
            before=g.saves.commits;
            try{
                Files.copy(dir.resolve("world.msav"),stage.resolve(g.file(s).name()));
                Files.copy(dir.resolve("campaign.meta"),stage.resolve("campaign.meta"));
                validate(s,dir);
                g.saves.publish(stage);
                s.loadInfo();g.bindSlot(s);Compat.refresh(s);
                if(r!=null){r.close();r.failed=true;}
                g.multi.revision++;g.multi.ratesDirty=true;
            }catch(Exception e){
                if(before!=g.saves.commits)g.suspend("Interrupted rollback. Restart for transaction replay.");
                throw e;
            }finally{GroupSave.clear(stage);}
        }
        if(s==state.getSector())g.reloadPrimary();
        else if(r!=null)g.multi.recovery.reloadBackup(r);
        trim(s);
        return "已提交区块回档 "+Parallel.key(s)+" · "+id+" · 回档前备份 "+rescue;
    }
    String command(Player p,String[] a)throws IOException{
        if(a.length==0||a[0].equals("status"))return settings();
        if(a.length==2&&(a[0].equals("interval")||a[0].equals("keep"))){
            int n=Strings.parseInt(a[1],-1);
            if(a[0].equals("interval")&&n>=0&&n<=1440){interval=n;Core.settings.put("coop-history-minutes",n);schedule();}
            else if(a[0].equals("keep")&&n>=2&&n<=100){retain=n;Core.settings.put("coop-history-retain",n);}
            else return "interval 0..1440 · keep 2..100";
            Core.settings.forceSave();return settings();
        }
        if(a.length>=3){
            Sector s=g.ops.sector(a[1],a[2]);if(s==null)return "找不到目标区块。";
            if(a[0].equals("save"))return "已备份 "+Parallel.key(s)+" · "+backup(s,true);
            if(a[0].equals("list")){
                StringBuilder b=new StringBuilder(settings()+" · "+Parallel.key(s));
                for(String id:list(s))b.append("\n").append(label(id));return b.toString();
            }
            if(a[0].equals("restore")){
                if(!Permissions.can(p,"restore"))return Permissions.denied;
                if(a.length!=5||!"confirm".equals(a[4]))return "仅回退本区地图与库存，共享科研和其他区块不会回退。确认请在指令末尾加 confirm。";
                return restore(s,a[3]);
            }
        }
        return "campbackup save/list <planet> <id> | restore <planet> <id> <version> confirm | interval <min> | keep <count>";
    }
}
