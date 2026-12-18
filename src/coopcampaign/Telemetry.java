package coopcampaign;

import arc.util.*;
import mindustry.gen.*;
import mindustry.mod.Mods;
import mindustry.type.*;
import java.util.*;
import static mindustry.Vars.*;

/** No game object is read on the sampler thread. Only a selected Java thread's stack is sampled. */
final class Telemetry{
    final Monitor monitor;
    final Map<Sector,Deque<double[]>> history=new HashMap<>();
    long next;
    String epoch="";
    Thread host;
    volatile String result="暂无采样。";
    volatile boolean running;
    Telemetry(Monitor m){monitor=m;}
    static String memory(){
        Runtime vm=Runtime.getRuntime();
        return "JVM · "+(vm.totalMemory()-vm.freeMemory())/1048576+" / "+vm.maxMemory()/1048576+" MiB";
    }
    void sample(long now){
        host=Thread.currentThread();
        String current=monitor.hub.game.war.active?monitor.hub.game.war.epoch:"coop";
        if(!current.equals(epoch)){epoch=current;history.clear();next=0;}
        if(now<next)return;
        next=now+1000;
        Runtime vm=Runtime.getRuntime();double used=(vm.totalMemory()-vm.freeMemory())/1048576d;
        for(Sector s:monitor.list()){
            Room r=monitor.rooms().get(s);
            double tps=r==null?monitor.primary.tps:r.tps,ms=r==null?monitor.primary.average:r.average;
            Deque<double[]> q=history.computeIfAbsent(s,k->new ArrayDeque<>());
            q.add(new double[]{r!=null&&r.failed?0:tps,ms,used});
            while(q.size()>120)q.remove();
        }
    }
    static String value(double v){return String.format(Locale.ROOT,"%.2f",v);}
    String trend(Sector s){
        Deque<double[]> q=history.get(s);if(q==null||q.isEmpty())return "暂无采样。";
        StringBuilder b=new StringBuilder(Parallel.key(s)+" · "+q.size()+" s · "+memory());
        String[] tags={"TPS","ms","MiB"};
        for(int i=0;i<3;i++){
            double peak=1;for(double[] v:q)peak=Math.max(peak,v[i]);
            b.append("\n").append(tags[i]).append(" · ").append(value(q.getLast()[i])).append(" / ").append(value(peak)).append("\n");
            int skip=q.size()-36;
            for(double[] v:q)if(skip--<=0)b.append("._:-=+*#%@".charAt(Math.min(9,(int)(v[i]/peak*9))));
        }
        return b.toString();
    }
    void graph(Player p,Sector s){
        if(!Permissions.can(p,"perf"))return;
        Deque<double[]> q=history.get(s);
        if(q==null||q.isEmpty()){Lang.send(p,"暂无采样。");return;}
        StringBuilder b=new StringBuilder(Parallel.key(s));
        for(double[] row:q)b.append(';').append(value(row[0])).append(',').append(value(row[1])).append(',').append((int)row[2]);
        Call.clientPacketReliable(p.con,"mmcps-graph",b.toString());
    }
    static void hit(Map<String,Integer> tally,String key){if(key!=null)tally.merge(key,1,Integer::sum);}
    static String top(Map<String,Integer> counts){
        List<String> keys=new ArrayList<>(counts.keySet());keys.sort(Comparator.comparingInt(k->-counts.get(k)));
        StringBuilder out=new StringBuilder();
        for(int i=0;i<Math.min(keys.size(),5);i++){
            String k=keys.get(i);out.append("\n").append(k).append(" · ").append(counts.get(k));
        }
        return out.length()==0?" —":out.toString();
    }
    String start(Sector s){
        if(running)return result;
        if(!monitor.list().contains(s))return "目标分区未开放。";
        Room r=monitor.rooms().get(s);
        final Thread target=r==null?host:r.worker;
        if(target==null||!target.isAlive())return "目标区块暂不可用。";
        Map<String,String> lookup=new TreeMap<>(Comparator.comparingInt(String::length).reversed().thenComparing(Comparator.naturalOrder()));
        for(Mods.LoadedMod m:mods.list())if(m.enabled()&&!m.name.equals("coop-campaign-server")&&m.main!=null&&m.main.getClass().getPackage()!=null){
            String path=m.main.getClass().getPackage().getName();
            if(!path.isEmpty()&&!path.startsWith("mindustry.")&&!path.startsWith("arc."))lookup.put(path+".",m.name);
        }
        String name=Parallel.key(s);
        result="正在采样 "+name+" · 10 s";running=true;
        Thread sampler=new Thread(()->{
            Map<String,Integer> buildings=new HashMap<>(),mods=new HashMap<>();
            int active=0,total=0;
            try{
                long end=System.nanoTime()+10_000_000_000L;
                while(System.nanoTime()<end&&target.isAlive()){
                    Thread.sleep(4);
                    total++;
                    if(target.getState()!=Thread.State.RUNNABLE)continue;
                    StackTraceElement[] stack=target.getStackTrace();
                    active++;
                    String b=null,m=null;
                    for(StackTraceElement frame:stack){
                        String c=frame.getClassName();
                        if(b==null&&(c.startsWith("mindustry.world.blocks.")&&c.contains("$")||frame.getMethodName().equals("updateTile")))
                            b=c.substring(c.lastIndexOf('.')+1);
                        if(m==null&&c.startsWith("rhino."))m="JS / Rhino";
                        if(m==null)for(Map.Entry<String,String> e:lookup.entrySet())if(c.startsWith(e.getKey())){m=e.getValue();break;}
                    }
                    hit(buildings,b);hit(mods,m);
                }
                result=name+" · RUNNABLE "+active+"/"+total+"\n建筑热点 · "+top(buildings)+"\n模组热点 · "+top(mods)+"\n按调用栈命中次数估计，空白表示未命中。";
                String report=result;arc.Core.app.post(()->Log.info("@",Lang.console(report)));
            }catch(Exception ex){result="采样失败 · "+ex.getClass().getSimpleName();}
            finally{running=false;}
        },"mmcps-profiler");
        sampler.setDaemon(true);sampler.start();return result;
    }
}
