package coopcampaign;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;

/** One private request stream per Room. Only its serial executor calls apply; the supervisor can kill it independently. */
final class WorkerLink implements Function<Object[],Object> {
    final WorkerPlan plan;
    private final Path work,plugin,game;
    private final Consumer<Object[]> emit;
    private volatile Process process;
    private volatile boolean closed;
    private DataInputStream in;
    private DataOutputStream out;
    volatile long used,limit;
    volatile String pid="?";

    WorkerLink(WorkerPlan plan, Path work, Path plugin, Path game, Consumer<Object[]> emit){
        this.plan=plan;this.work=work.toAbsolutePath();this.plugin=plugin;this.game=game;this.emit=emit;
    }
    private void start()throws IOException{
        List<String> cmd=new ArrayList<>();
        boolean local=plan.node.equals("local");
        if(local){
            String java=File.separatorChar=='\\'?"java.exe":"java";
            cmd.add(Paths.get(System.getProperty("java.home"),"bin",java).toString());
            cmd.add("-Djava.io.tmpdir="+work);
        }else{
            // Operators choose preconfigured SSH aliases at startup. No player-supplied hosts, keys or shell fragments.
            cmd.add("ssh");
            String config=System.getProperty("mmcps.sshConfig","");
            if(!config.isEmpty())Collections.addAll(cmd,"-F",config);
            Collections.addAll(cmd,"-T","-o","BatchMode=yes","-o","StrictHostKeyChecking=yes","-o","ConnectTimeout=5",
                "-o","ServerAliveInterval=5","-o","ServerAliveCountMax=2",plan.node,
                "cd mmcps && exec java");
        }
        Collections.addAll(cmd,"-Dfile.encoding=UTF-8","-XX:ActiveProcessorCount=2","-XX:+ExitOnOutOfMemoryError",
            "-Xms32m","-Xmx"+plan.heap+"m","-cp",local?plugin+File.pathSeparator+game:"worker.jar:server.jar",
            "coopcampaign.WorkerMain","--stdio");
        ProcessBuilder builder=new ProcessBuilder(cmd).directory(work.toFile()).redirectError(work.resolve("worker.log").toFile());
        synchronized(this){
            if(closed)throw new IOException("Worker retired");
            process=builder.start();
        }
        in=new DataInputStream(new BufferedInputStream(process.getInputStream(),65536));
        out=new DataOutputStream(new BufferedOutputStream(process.getOutputStream(),65536));
        if(in.readInt()!=WorkerWire.magic || !in.readUTF().equals(WorkerWire.hash(plugin)) || !in.readUTF().equals(WorkerWire.hash(game)))
            throw new IOException("Worker protocol or JAR mismatch on "+plan.node);
        pid=in.readUTF();limit=in.readLong();
        if(limit<=0 || limit>(plan.heap+16L)*1048576)throw new IOException("Unexpected JVM heap limit "+limit);
    }
    boolean dead(){Process p=process;return closed || p!=null&&!p.isAlive();}
    String stats(){return plan.node+" · PID "+pid+" · JVM "+(used>>20)+"/"+(limit>>20)+" MiB";}
    @Override public Object apply(Object[] args){
        String op=(String)args[0];
        try{
            if(closed)throw new EOFException("Worker retired");
            if(process==null){
                if(op.equals("shutdown")){closed=true;return null;}
                start();
            }
            if(op.equals("init")){
                Object[] init=args.clone();
                init[1]=init[2]=init[6]=null;
                WorkerWire.write(out,init);
                WorkerWire.seed(out,work);
            }else WorkerWire.write(out,args);
            out.flush();
            for(int count=0;count<=16384;count++){
                int status=in.readUnsignedByte();
                Object value=WorkerWire.read(in);
                if(status==WorkerWire.event){emit.accept((Object[])value);continue;}
                if(status==WorkerWire.error)throw new IllegalStateException("Worker rejected "+op+": "+value);
                if(status!=WorkerWire.ok)throw new IOException("Invalid worker reply");
                if(op.equals("tick"))used=in.readLong();
                if(op.equals("save"))WorkerWire.receiveFile(in,work.resolve("live.msav"));
                return value;
            }
            throw new IOException("Event limit exceeded");
        }catch(IOException e){
            terminate();
            throw new UncheckedIOException("Worker "+pid+" / "+op+"; see "+work.resolve("worker.log"),e);
        }
    }
    synchronized void terminate(){
        closed=true;
        if(process!=null && process.isAlive())process.destroyForcibly();
    }
    void finish(){
        try{if(process!=null)process.waitFor(2,TimeUnit.SECONDS);}
        catch(InterruptedException ex){Thread.currentThread().interrupt();}
        finally{terminate();}
    }
}