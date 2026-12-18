package coopcampaign;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;

/** Private, versioned stdio protocol. No object deserialization, engine references or peer-chosen save paths. */
final class WorkerWire {
    static final int magic = 0x4d530104;
    static final int event = 1, ok = 2, error = 3;
    static final int maxBytes = 64 * 1024 * 1024, maxEntries = 65536;
    static final long maxFile = 512L << 20, maxTransfer = 2L << 30;

    static void write(DataOutputStream out, Object o) throws IOException {
        if(o == null) out.writeByte(0);
        else if(o instanceof String){
            out.writeByte(1);
            bytes(out, ((String)o).getBytes(StandardCharsets.UTF_8));
        }else if(o instanceof byte[]){
            out.writeByte(2);
            bytes(out, (byte[])o);
        }else if(o instanceof Integer){out.writeByte(3); out.writeInt((Integer)o);}
        else if(o instanceof Long){out.writeByte(4); out.writeLong((Long)o);}
        else if(o instanceof Boolean){out.writeByte(5); out.writeBoolean((Boolean)o);}
        else if(o instanceof Float){out.writeByte(6); out.writeFloat((Float)o);}
        else if(o instanceof Double){out.writeByte(7); out.writeDouble((Double)o);}
        else if(o instanceof Byte){out.writeByte(8); out.writeByte((Byte)o);}
        else if(o instanceof Object[]){
            Object[] a = (Object[])o;
            out.writeByte(9); out.writeInt(bound(a.length, maxEntries));
            for(Object v : a) write(out, v);
        }else if(o instanceof Map){
            Map<?,?> m = (Map<?,?>)o;
            out.writeByte(10); out.writeInt(bound(m.size(), maxEntries));
            for(Map.Entry<?,?> e : m.entrySet()){
                out.writeUTF((String)e.getKey()); write(out, e.getValue());
            }
        }else if(o instanceof List){
            List<?> list = (List<?>)o;
            out.writeByte(11); out.writeInt(bound(list.size(), maxEntries));
            for(Object v : list) write(out, v);
        }else throw new IOException("Unsupported worker value " + o.getClass());
    }
    private static int bound(int n, int limit) throws IOException {
        if(n < 0 || n > limit) throw new IOException("Invalid worker field length " + n);
        return n;
    }
    private static void bytes(DataOutputStream out, byte[] b) throws IOException {
        out.writeInt(bound(b.length, maxBytes)); out.write(b);
    }
    static Object read(DataInputStream in) throws IOException {return read(in, 0);}
    private static Object read(DataInputStream in, int depth) throws IOException {
        if(depth > 8) throw new IOException("Worker nesting limit");
        int kind = in.readUnsignedByte();
        switch(kind){
            case 0: return null;
            case 1: case 2:
                byte[] b = new byte[bound(in.readInt(), maxBytes)];
                in.readFully(b);
                return kind == 1 ? new String(b, StandardCharsets.UTF_8) : b;
            case 3: return in.readInt();
            case 4: return in.readLong();
            case 5: return in.readBoolean();
            case 6: return in.readFloat();
            case 7: return in.readDouble();
            case 8: return in.readByte();
            case 9: case 11:
                Object[] a = new Object[bound(in.readInt(), maxEntries)];
                for(int i=0;i<a.length;i++) a[i] = read(in, depth+1);
                return kind == 9 ? a : new ArrayList<>(Arrays.asList(a));
            case 10:
                Map<String,Object> m = new LinkedHashMap<>();
                for(int n=bound(in.readInt(), maxEntries);n>0;n--) m.put(in.readUTF(), read(in, depth+1));
                return m;
            default: throw new IOException("Unknown worker type " + kind);
        }
    }

    // Both local and remote JVMs use the same streamed snapshots, never a shared save directory.
    private static MessageDigest digest() throws IOException {
        try{return MessageDigest.getInstance("SHA-256");}
        catch(NoSuchAlgorithmException e){throw new IOException(e);}
    }
    static String hash(Path p) throws IOException {
        MessageDigest d=digest();
        try(InputStream stream=Files.newInputStream(p)){
            byte[] b=new byte[65536];
            for(int n;(n=stream.read(b))!=-1;) d.update(b,0,n);
        }
        return Base64.getEncoder().encodeToString(d.digest());
    }
    static long sendFile(DataOutputStream out, Path from) throws IOException {
        long size=Files.size(from);
        if(size>maxFile || !Files.isRegularFile(from,LinkOption.NOFOLLOW_LINKS)) throw new IOException("Invalid worker file "+from);
        out.writeLong(size);
        MessageDigest d=digest();
        try(InputStream source=Files.newInputStream(from)){
            copy(source,out,size,d);
        }
        out.write(d.digest());
        return size;
    }
    static long receiveFile(DataInputStream in, Path to) throws IOException {
        long size=in.readLong();
        if(size<0 || size>maxFile) throw new IOException("Invalid worker file size");
        Path tmp=Files.createTempFile(Files.createDirectories(to.getParent()),".transfer-",".tmp");
        try{
            MessageDigest d=digest();
            try(OutputStream file=Files.newOutputStream(tmp)){copy(in,file,size,d);}
            byte[] expected=new byte[32];in.readFully(expected);
            if(!MessageDigest.isEqual(expected,d.digest())) throw new IOException("Worker file digest mismatch");
            Files.move(tmp,to,StandardCopyOption.REPLACE_EXISTING);
        }finally{Files.deleteIfExists(tmp);}
        return size;
    }
    private static void copy(InputStream in,OutputStream out,long remaining,MessageDigest d)throws IOException{
        byte[] buf=new byte[65536];
        while(remaining>0){
            int n=in.read(buf,0,(int)Math.min(remaining,buf.length));
            if(n<0)throw new EOFException("Incomplete worker file");
            out.write(buf,0,n);d.update(buf,0,n);remaining-=n;
        }
    }
    static void seed(DataOutputStream out, Path root) throws IOException {
        long total=0;int count=0;
        Path stage=root.resolve("live.msav");
        out.writeBoolean(Files.isRegularFile(stage));
        if(Files.isRegularFile(stage))sendFile(out,stage);
        Path mods=root.resolve("mods");
        if(Files.isDirectory(mods))try(java.util.stream.Stream<Path> paths=Files.walk(mods)){
            Iterator<Path> it=paths.iterator();
            while(it.hasNext()){
                Path p=it.next();
                if(Files.isDirectory(p))continue;
                if(++count>maxEntries || (total+=Files.size(p))>maxTransfer)throw new IOException("Worker mod set exceeds limits");
                out.writeUTF(mods.relativize(p).toString().replace(File.separatorChar,'/'));
                sendFile(out,p);
            }
        }
        out.writeUTF("");
    }
    static void bootstrap(DataInputStream in,Path root)throws IOException{
        if(in.readBoolean())receiveFile(in,root.resolve("live.msav"));
        Path mods=root.resolve("mods");
        long total=0;int count=0;
        for(String path;!(path=in.readUTF()).isEmpty();){
            Path dest=mods.resolve(path).normalize();
            if(!dest.startsWith(mods)||dest.equals(mods)||path.contains("\\")||path.contains(":")||++count>maxEntries)
                throw new IOException("Invalid mod path");
            if((total+=receiveFile(in,dest))>maxTransfer)throw new IOException("Oversized worker bootstrap");
        }
    }
}