package coopcampaign;

import arc.struct.Seq;
import mindustry.ctype.*;
import mindustry.mod.*;
import mindustry.net.Net;
import mindustry.type.*;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import static mindustry.Vars.*;

/** Portable worker bootstrap. Only names, file bytes and primitive data cross
 * the engine boundary. Server administration plugins stay on the public host. */
final class ModProfile{
    static boolean local(Mods.LoadedMod m){
        return m.enabled()&&!m.name.equals("coop-campaign-server")&&!(m.main instanceof Plugin);
    }
    static String signature(){
        try{
            MessageDigest hash=MessageDigest.getInstance("SHA-256");
            try(DataOutputStream out=new DataOutputStream(new DigestOutputStream(new OutputStream(){
                public void write(int b){}
                public void write(byte[] b,int off,int n){}
            },hash))){
                TreeSet<String> versions=new TreeSet<>();
                for(Mods.LoadedMod m:mods.list())if(local(m))versions.add(m.name+":"+m.meta.version);
                for(String v:versions)out.writeUTF(v);
                for(Seq<Content> group:content.getContentMap()){
                    out.writeInt(group.size);
                    for(Content c:group){
                        out.writeInt(c.id);
                        if(c instanceof MappableContent)out.writeUTF(((MappableContent)c).name);
                    }
                }
                for(Planet p:content.planets()){out.writeUTF(p.name);out.writeInt(p.sectors.size);}
                // Packet IDs are indices in the engine's registry.
                java.lang.reflect.Field field=Net.class.getDeclaredField("packetClasses");field.setAccessible(true);
                for(Object c:(Seq<?>)field.get(null))out.writeUTF(((Class<?>)c).getName());
            }
            return Base64.getEncoder().encodeToString(hash.digest());
        }catch(Exception e){throw new IllegalStateException("Cannot verify content IDs",e);}
    }
    static String stage(Path root)throws IOException{
        int count=0;
        for(Mods.LoadedMod m:mods.list()){
            if(!local(m))continue;
            Path src=m.file.file().toPath().toAbsolutePath().normalize();
            Path dest=Files.createDirectories(root.resolve("mods")).resolve(src.getFileName());
            if(Files.isDirectory(src)){
                try(java.util.stream.Stream<Path> paths=Files.walk(src)){
                    Iterator<Path> it=paths.iterator();
                    while(it.hasNext()){
                        Path p=it.next(),out=dest.resolve(src.relativize(p));
                        if(Files.isSymbolicLink(p))throw new IOException("Linked mod file "+m.name);
                        if(Files.isDirectory(p))Files.createDirectories(out);else Files.copy(p,out);
                    }
                }
            }else Files.copy(src,dest);
            count++;
        }
        return count==0?"":signature();
    }
    static boolean missingContent(arc.files.Fi file){
        String[] expected=mindustry.io.SaveIO.getMeta(file).mods;
        if(expected==null)return false;
        for(String id:expected){
            int end=id.lastIndexOf(':');
            String name=end<0?id:id.substring(0,end);
            Mods.LoadedMod installed=mods.locateMod(name);
            if(installed==null||!installed.enabled()){
                arc.util.Log.err("Required mod missing from campaign: @",name);
                return true;
            }
        }
        return false;
    }
    static String planets(){
        StringJoiner names=new StringJoiner(",");
        for(Planet p:CampaignServer.planets)names.add(p.name);
        return names.toString();
    }
    static boolean safe(Planet p){
        return p.name.matches("[\\p{L}\\p{N}_+().-]+")&&p.sectors.size>0&&p.generator!=null&&p.hasGrid()
            &&p.startSector>=0&&p.startSector<p.sectors.size&&p.accessible;
    }
}
