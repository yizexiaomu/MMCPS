package coopcampaign;

import arc.Core;
import java.util.*;

/** An immutable launch policy. Recovery repeats the failed room's policy even after a default changes. */
final class WorkerPlan {
    static final String prefix="mmcps-worker-";
    static final Set<String> nodes;
    static {
        Set<String> allowed=new LinkedHashSet<>();
        allowed.add("local");
        for(String alias:System.getProperty("mmcps.nodes","").split(","))
            if(alias.matches("[a-zA-Z0-9][a-zA-Z0-9_.-]{0,62}"))allowed.add(alias);
        nodes=Collections.unmodifiableSet(allowed);
    }
    final boolean process;
    final int heap;
    final String node;
    WorkerPlan(boolean process,int heap,String node){
        if(heap<256||heap>8192||!nodes.contains(node))throw new IllegalArgumentException("Invalid JVM settings");
        this.process=process;this.heap=heap;this.node=node;
    }
    static WorkerPlan current(){
        String node=Core.settings.getString(prefix+"node","local");
        return new WorkerPlan(Core.settings.getBool(prefix+"process",false),
            Math.max(256,Math.min(8192,Core.settings.getInt(prefix+"heap",768))),nodes.contains(node)?node:"local");
    }
    String label(){return process?"独立进程 · "+node+" · "+heap+" MiB":"多线程";}
}