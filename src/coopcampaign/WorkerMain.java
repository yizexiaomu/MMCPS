package coopcampaign;

import java.io.*;
import java.lang.management.ManagementFactory;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Entry point only for a disposable JVM. The reader owns stdin, the main thread alone runs the world. */
public final class WorkerMain {
    private final BlockingQueue<Object[]> requests = new SynchronousQueue<>();
    private final BlockingQueue<Object[]> events = new ArrayBlockingQueue<>(16384);
    private final DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(FileDescriptor.in),65536));
    private final DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(FileDescriptor.out),65536));
    private final Path root;
    private volatile boolean closing;
    private volatile boolean overflow;
    private WorkerMain(Path root){this.root=root;}

    private static String identity(Class<?> c)throws Exception{
        return WorkerWire.hash(Paths.get(c.getProtectionDomain().getCodeSource().getLocation().toURI()));
    }
    private void readRequests(){
        boolean initialized=false;
        try{
            while(true){
                Object[] request=(Object[])WorkerWire.read(in);
                if("init".equals(request[0])){
                    if(initialized)throw new IOException("Duplicate sector initialization");
                    WorkerWire.bootstrap(in,root);
                    initialized=true;
                    request[1]=(Consumer<Object[]>)m->{
                        if(!events.offer(m))overflow=true;
                    };
                    request[2]=root.toString();request[6]=root.resolve("live.msav").toString();
                }
                requests.put(request);
                if("shutdown".equals(request[0]))return;
            }
        }catch(Throwable t){
            if(!closing){
                if(!(t instanceof EOFException))t.printStackTrace(System.err);
                // A lost pipe revokes this JVM's lease, including when the simulation thread is stalled.
                Runtime.getRuntime().halt(71);
            }
        }
    }
    private void serve()throws Exception{
        out.writeInt(WorkerWire.magic);
        out.writeUTF(identity(WorkerMain.class));out.writeUTF(identity(mindustry.Vars.class));
        out.writeUTF(ManagementFactory.getRuntimeMXBean().getName().split("@")[0]);
        out.writeLong(Runtime.getRuntime().maxMemory());out.flush();
        Thread reader=new Thread(this::readRequests,"mmcps-parent");
        reader.setDaemon(true);reader.start();
        Thread.currentThread().setName("mmcps-world");
        Lane lane=new Lane();
        while(true){
            Object[] request=requests.take();
            String op=(String)request[0];
            closing=op.equals("shutdown");
            Object result;
            try{
                result=lane.apply(request);
            }catch(RuntimeException ex){
                ex.printStackTrace(System.err);
                out.writeByte(WorkerWire.error);WorkerWire.write(out,ex.toString());out.flush();
                if(closing)return;
                continue;
            }
            if(overflow)throw new IOException("Worker output limit");
            for(Object[] event;(event=events.poll())!=null;){
                out.writeByte(WorkerWire.event);WorkerWire.write(out,event);
            }
            out.writeByte(WorkerWire.ok);WorkerWire.write(out,result);
            if(op.equals("tick")){
                Runtime vm=Runtime.getRuntime();
                out.writeLong(vm.totalMemory()-vm.freeMemory());
            }
            if(op.equals("save"))WorkerWire.sendFile(out,root.resolve("live.msav"));
            out.flush();
            if(closing)return;
        }
    }
    public static void main(String[] args){
        if(args.length!=1 || !args[0].equals("--stdio"))throw new IllegalArgumentException("Expected --stdio");
        System.setOut(System.err);
        System.setIn(new ByteArrayInputStream(new byte[0]));
        Path dir=null;int status=0;
        try{
            dir=Files.createTempDirectory("mmcps-sector-");
            new WorkerMain(dir).serve();
        }catch(Throwable t){status=70;t.printStackTrace(System.err);}
        finally{
            if(dir!=null)try(java.util.stream.Stream<Path> paths=Files.walk(dir)){
                paths.sorted(Comparator.reverseOrder()).forEach(p->{try{Files.deleteIfExists(p);}catch(IOException ignored){}});
            }catch(IOException ignored){}
        }
        // Mods can leave non-daemon threads behind. This process never owns authoritative saves.
        Runtime.getRuntime().halt(status);
    }
}