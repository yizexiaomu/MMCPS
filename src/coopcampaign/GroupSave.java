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
    void publish(Path d)throws IOException{
        if(!d.getParent().equals(dir)||!d.getFileName().toString().startsWith(".next-"))throw new IOException("Invalid stage");
        try(DirectoryStream<Path> list=Files.newDirectoryStream(d)){
            for(Path p:list)try(java.nio.channels.FileChannel c=java.nio.channels.FileChannel.open(p,StandardOpenOption.WRITE)){c.force(true);}
        }
        replace(d,ready);recover();
    }
    boolean recover()throws IOException{
        if(!Files.exists(ready))return false;
        try(DirectoryStream<Path> list=Files.newDirectoryStream(ready)){
            for(Path p:list){
                String n=p.getFileName().toString();
                if(!n.matches("[a-zA-Z0-9_-]+\\.(msav|properties|meta)"))throw new IOException("Unexpected campaign file");
                Path target=dir.resolve(n);
                Path temp=Files.createTempFile(dir,".install-",".tmp");
                try{
                    Files.copy(p,temp,StandardCopyOption.REPLACE_EXISTING);
                    if(n.endsWith(".msav")){
                        if(!SaveIO.isSaveValid(new Fi(temp.toFile())))throw new IOException("Invalid world "+n);
                        if(Files.exists(target))Files.copy(target,SaveIO.backupFileFor(new Fi(target.toFile())).file().toPath(),StandardCopyOption.REPLACE_EXISTING);
                    }
                    replace(temp,target);
                }finally{Files.deleteIfExists(temp);}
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
        replace(ready,done);clear(done);return true;
    }
    private boolean relevant(String k){
        return k.equals(Freight.key)||k.endsWith("-unlocked")||k.startsWith("req-")||
            k.startsWith("coop-visited-")||k.matches("(serpulo|erekir)-s-[0-9]+-info")||k.endsWith("-last-sector")||k.equals("coop-last-planet");
    }
    void metadata(Path d)throws IOException{
        try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(d.resolve("campaign.meta"))))){
            for(String k:Core.settings.keys()){
                if(!relevant(k))continue;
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
