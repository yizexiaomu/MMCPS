package coopcampaign;

import arc.Core;
import arc.files.Fi;
import mindustry.type.*;
import mindustry.io.SaveIO;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import static mindustry.Vars.*;

/** Write a complete generation first. A surviving ready directory is replayed on startup. */
final class GroupSave{
    final Path dir,ready;
    long commits;
    GroupSave(Path root) throws IOException{
        dir=root;Files.createDirectories(dir);ready=root.resolve(".ready");
    }
    static void replace(Path from,Path to)throws IOException{
        try{Files.move(from,to,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
        catch(AtomicMoveNotSupportedException ex){Files.move(from,to,StandardCopyOption.REPLACE_EXISTING);}
    }
    static void clear(Path d)throws IOException{
        if(!Files.exists(d))return;
        try(DirectoryStream<Path> list=Files.newDirectoryStream(d)){for(Path p:list)Files.delete(p);}
        Files.delete(d);
    }
    Path start()throws IOException{
        recover();return Files.createTempDirectory(dir,".next-");
    }
    private static String hash(Path p)throws IOException{
        try{
            java.security.MessageDigest md=java.security.MessageDigest.getInstance("SHA-256");
            try(InputStream in=Files.newInputStream(p)){
                byte[] bytes=new byte[32768];int n;
                while((n=in.read(bytes))>0)md.update(bytes,0,n);
            }
            return Base64.getEncoder().encodeToString(md.digest());
        }catch(java.security.NoSuchAlgorithmException ex){throw new IOException(ex);}
    }
    static boolean valid(Path file){
        if(!Files.isRegularFile(file))return false;
        try(DataInputStream input=new DataInputStream(new java.util.zip.InflaterInputStream(Files.newInputStream(file)))){
            return SaveIO.isSaveValid(input);
        }catch(IOException ex){return false;}
    }
    private void install(Path from,Path to)throws IOException{
        Path tmp=Files.createTempFile(to.getParent(),".install-",".tmp");
        try{
            Files.copy(from,tmp,StandardCopyOption.REPLACE_EXISTING);
            try(java.nio.channels.FileChannel ch=java.nio.channels.FileChannel.open(tmp,StandardOpenOption.WRITE)){ch.force(true);}
            replace(tmp,to);
        }finally{Files.deleteIfExists(tmp);}
    }
    // The mirror is a second copy of the SAME transaction, never a previous balance.
    boolean repair(Path target)throws IOException{
        Path replica=dir.resolve(".mirror").resolve(target.getFileName());
        Path check=replica.resolveSibling(replica.getFileName()+".sha");
        if(!Files.isRegularFile(check))return false;
        String expected=new String(Files.readAllBytes(check),"UTF-8");
        if(Files.isRegularFile(target)&&expected.equals(hash(target)))return false;
        if(!Files.isRegularFile(replica)||!expected.equals(hash(replica))||!valid(replica))
            throw new IOException("No matching replica for "+target.getFileName());
        if(Files.isRegularFile(target))Files.copy(target,dir.resolve(".damaged-"+UUID.randomUUID()));
        install(replica,target);
        arc.util.Log.warn("Recovered sector replica @",target.getFileName());
        return true;
    }
    private static boolean world(String name){return name.matches("[\\p{L}\\p{N}_ .+()-]+-[0-9]+\\.msav");}
    private static void check(Path d)throws IOException{
        try(DirectoryStream<Path> files=Files.newDirectoryStream(d)){
            for(Path f:files){
                String name=f.getFileName().toString();
                if(!Files.isRegularFile(f,LinkOption.NOFOLLOW_LINKS) ||
                   !(name.equals("match.properties")||name.equals("campaign.meta")||world(name)&&valid(f)))
                    throw new IOException("Invalid transaction file "+name);
            }
        }
    }
    void publish(Path d)throws IOException{
        if(!d.getParent().equals(dir)||!d.getFileName().toString().startsWith(".next-"))throw new IOException("Invalid stage");
        check(d);
        try(DirectoryStream<Path> list=Files.newDirectoryStream(d)){
            for(Path p:list)try(java.nio.channels.FileChannel c=java.nio.channels.FileChannel.open(p,StandardOpenOption.WRITE)){c.force(true);}
        }
        replace(d,ready);commits++;replay();
    }
    boolean recover()throws IOException{
        if(!Files.exists(ready))return false;
        check(ready);
        return replay();
    }
    private boolean replay()throws IOException{
        try(DirectoryStream<Path> list=Files.newDirectoryStream(ready)){
            for(Path p:list){
                String n=p.getFileName().toString();
                Path target=dir.resolve(n);
                if(world(n)){
                    String digest=hash(p);
                    if(valid(target)&&!digest.equals(hash(target)))
                        install(target,SaveIO.backupFileFor(new Fi(target.toFile())).file().toPath());
                    Path mirror=Files.createDirectories(dir.resolve(".mirror"));
                    install(p,mirror.resolve(n));
                    Path tmp=Files.createTempFile(mirror,"check-",".tmp");
                    try{Files.write(tmp,digest.getBytes("UTF-8"));replace(tmp,mirror.resolve(n+".sha"));}
                    finally{Files.deleteIfExists(tmp);}
                }
                install(p,target);
            }
        }
        Path meta=ready.resolve("campaign.meta");
        if(Files.exists(meta)){
            try(DataInputStream in=new DataInputStream(new BufferedInputStream(Files.newInputStream(meta)))){
                while(in.readBoolean()){
                    String k=in.readUTF();int t=in.readByte();
                    if(!relevant(k))throw new IOException("Unexpected metadata");
                    if(t==1)Core.settings.put(k,in.readInt());
                    else if(t==2)Core.settings.put(k,in.readBoolean());
                    else{
                        int size=in.readInt();if(size<0||size>64000000)throw new IOException("Bad metadata length");
                        byte[] data=new byte[size];in.readFully(data);
                        if(t==3)Core.settings.put(k,data);else Core.settings.put(k,new String(data,"UTF-8"));
                    }
                }
            }
            Core.settings.forceSave();
        }
        Path done=dir.resolve(".done-"+UUID.randomUUID());
        replace(ready,done);
        try{clear(done);}catch(IOException ex){arc.util.Log.warn("Cleanup deferred: @",done);}
        return true;
    }
    private boolean relevant(String k){
        return k.equals(Freight.key)||k.endsWith("-unlocked")||k.startsWith("req-")||
            k.startsWith("coop-visited-")||k.matches(".+-s-[0-9]+-info")||k.endsWith("-last-sector")||k.equals("coop-last-planet");
    }
    void metadata(Path d)throws IOException{metadata(d,null);}
    void metadata(Path d,String only)throws IOException{
        try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(d.resolve("campaign.meta"))))){
            for(String k:Core.settings.keys()){
                if(!relevant(k)||(only!=null&&!only.equals(k)))continue;
                Object val=Core.settings.get(k,null);
                if(val==null)continue;
                out.writeBoolean(true);out.writeUTF(k);
                if(val instanceof Integer){out.writeByte(1);out.writeInt((Integer)val);}
                else if(val instanceof Boolean){out.writeByte(2);out.writeBoolean((Boolean)val);}
                else if(val instanceof byte[] || val instanceof String){
                    byte[] bytes=val instanceof byte[]?(byte[])val:val.toString().getBytes("UTF-8");
                    out.writeByte(val instanceof byte[]?3:4);out.writeInt(bytes.length);out.write(bytes);
                }else throw new IOException("Unexpected campaign setting: "+k);
            }
            out.writeBoolean(false);
        }
    }
}
