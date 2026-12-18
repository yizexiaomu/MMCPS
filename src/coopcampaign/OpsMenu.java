package coopcampaign;

import arc.util.*;
import mindustry.gen.Player;
import mindustry.type.*;
import java.util.*;
import java.util.function.*;
import coopcampaign.CampaignMenus.Page;
import static coopcampaign.Permissions.can;
import static coopcampaign.Parallel.key;
import static mindustry.Vars.*;

/** Every management callback rechecks authorization and uses the console command implementation. */
final class OpsMenu{
    final Operations ops;
    final CampaignServer g;
    final Parallel h;
    final CampaignMenus menus;
    OpsMenu(Operations o){ops=o;g=o.g;h=o.h;menus=g.menus;}
    Page page(Player p){return menus.new Page(p);}
    void back(Page page){page.add("返回管理菜单",()->home(page.p,""));}
    void home(Player p,String msg){
        Page page=page(p);
        page.pair("在线玩家",()->players(p,0),"聊天频道",()->channels(p));
        if(can(p,"perf"))page.pair("区块性能",()->h.monitor.panel(p,""),"历史曲线",()->metrics(p,0));
        if(!g.war.active&&g.running()){
            if(can(p,"life"))page.add("区块调度",()->life(p,""));
            if(can(p,"backup"))page.add("历史存档",()->archives(p,""));
            if(h.enabled){
                page.add("休眠区块",()->dormant(p,0));
                if(can(p,"sector"))page.add("跨区发射",()->destinations(p,0));
            }
        }
        if(can(p,"process"))page.add("分区进程管理",()->process(p,""));
        if(can(p,"mods"))page.add("模组诊断",()->diagnose(p));
        if(Permissions.manages(p))page.add("权限组管理",()->groups(p,0));
        page.add("返回",()->{if(g.war.active)g.war.menu.show(p,"");else if(g.running())menus.parallel(p);});
        page.show("MMCPS · 服务器管理",msg+"\n"+ops.run(p,"camprole","")+"\n"+Telemetry.memory());
    }
    void process(Player p,String notice){
        if(!can(p,"process"))return;
        Page page=page(p);
        page.pair("默认多线程",()->process(p,ops.run(p,"campprocess","mode thread")),
            "默认独立进程",()->process(p,ops.run(p,"campprocess","mode process")));
        page.pair("子进程堆上限",()->workerOptions(p,true,0),"默认节点",()->workerOptions(p,false,0));
        page.add("热重启与迁移",()->workers(p,0));
        page.add("刷新状态",()->process(p,""));back(page);
        page.show("分区进程管理",notice+"\n"+WorkerControl.status(g)+"\n默认设置仅影响新分区。");
    }
    void workerOptions(Player p,boolean heap,int start){
        if(!can(p,"process"))return;
        Page page=page(p);
        List<String> values=heap?Arrays.asList("256","384","512","768","1024","1536","2048","3072","4096","6144","8192"):new ArrayList<>(WorkerPlan.nodes);
        menus.list(page,values,start,v->v+(heap?" MiB":""),v->process(p,ops.run(p,"campprocess",(heap?"heap ":"node ")+v)),n->workerOptions(p,heap,n));
        page.add("返回",()->process(p,""));page.show(heap?"子进程堆上限":"默认节点","/campprocess "+(heap?"heap 256..8192":"node <alias>"));
    }
    void workers(Player p,int start){
        if(!can(p,"process"))return;
        Page page=page(p);
        menus.list(page,new ArrayList<>(h.monitor.rooms().values()),start,r->r.name+" · "+r.plan.label(),r->workerAction(p,r,0),n->workers(p,n));
        page.add("返回",()->process(p,""));page.show("热重启与迁移","只能选择已开放的额外分区或对战区块。");
    }
    void workerAction(Player p,Room r,int start){
        if(!can(p,"process"))return;
        Page page=page(p);
        page.pair("热重启",()->confirmWorker(p,r,"restart "+r.name),"迁移到多线程",()->confirmWorker(p,r,"migrate "+r.name+" thread"));
        menus.list(page,new ArrayList<>(WorkerPlan.nodes),start,node->"迁移到独立进程 · "+node,
            node->confirmWorker(p,r,"migrate "+r.name+" process "+node),n->workerAction(p,r,n));
        page.add("返回",()->workers(p,0));page.show("热重启与迁移",r.name+" · "+r.runtime());
    }
    void confirmWorker(Player p,Room r,String action){
        if(!can(p,"process"))return;
        Page page=page(p);
        page.add("确认",()->{
            if(!can(p,"process"))return;
            String message=page.revision==h.revision&&h.monitor.rooms().get(r.sector)==r?ops.run(p,"campprocess",action):"区块状态已变化。";
            Lang.send(p,message);
        });
        page.add("取消并返回",()->workers(p,0));
        page.show("热重启与迁移","/campprocess "+action+"\n先保存再切换，区内玩家会重新加载地图。");
    }
    void diagnose(Player p){
        if(!can(p,"mods"))return;
        Page page=page(p);back(page);page.show("模组诊断",ops.run(p,"campmods",""));
    }
    void channels(Player p){
        Page page=page(p);
        for(String c:new String[]{"global","local","team"})page.add(c.equals("global")?"全服":c.equals("local")?"本区":"队伍",()->home(p,ops.run(p,"campchat",c)));
        page.add("私聊",()->players(p,0));back(page);
        page.show("聊天频道",ops.run(p,"campchat","")+"\n/campmsg #ID <message>");
    }
    void players(Player p,int pos){
        Page page=page(p);menus.list(page,h.players(),pos,q->q.plainName()+" · "+ops.place(p,q),q->player(p,q),i->players(p,i));
        back(page);page.show("在线玩家","/campwho · "+h.count());
    }
    void player(Player p,Player q){
        if(!h.present(q)){players(p,0);return;}
        Page page=page(p);
        if(p!=q&&can(p,"chat"))page.add("下一条消息私聊",()->{
            if(can(p,"chat")&&h.present(q)){
                ops.direct.put(p,q);Lang.send(p,"下一条普通消息仅发给 "+q.plainName()+" · /campchat local");
            }
        });
        if(can(p,"move")){
            page.pair("传送到玩家",()->home(p,ops.move(p,p,ops.at(q))),"召回到我这里",()->home(p,ops.move(p,q,ops.at(p))));
            page.add("传送到区块",()->move(p,q,0));
        }
        if(Permissions.manages(p))page.add("设置权限组",()->assign(p,q,0));
        page.add("返回在线玩家",()->players(p,0));back(page);
        page.show(q.plainName()+" #"+q.id,ops.place(p,q)+" · "+Permissions.role(q)+"\n/campmsg #"+q.id+" <message>");
    }
    void move(Player p,Player q,int pos){
        if(!can(p,"move")||!h.present(q))return;
        Page page=page(p);
        List<Sector> list=new ArrayList<>();
        if(g.war.active){
            for(Sector s:g.war.owners.keySet())if(g.war.mayJoin(s,g.war.side(q)))list.add(s);
        }else if(h.enabled){list.addAll(h.list());list.addAll(h.life.sleeping);}
        menus.list(page,list,pos,Parallel::key,s->home(p,ops.move(p,q,s)),i->move(p,q,i));
        back(page);page.show("传送到区块",q.plainName());
    }
    void assign(Player p,Player q,int pos){
        if(!Permissions.manages(p)||!h.present(q))return;
        Page page=page(p);
        List<String> names=ops.roles.names();names.remove("owner");
        if(!Permissions.role(p).equals("owner"))names.retainAll(Arrays.asList("builder","player","visitor"));
        menus.list(page,names,pos,x->x,x->{
            Page confirm=page(p);
            confirm.add("确认",()->home(p,ops.roles.assign(p,q,x)));back(confirm);
            confirm.show("设置权限组",q.plainName()+" → "+x+"\n"+Permissions.grants(x));
        },i->assign(p,q,i));back(page);page.show("设置权限组",q.plainName()+" · "+Permissions.role(q));
    }
    void groups(Player p,int pos){
        if(!Permissions.manages(p))return;
        Page page=page(p);
        menus.list(page,ops.roles.names(),pos,x->x,x->group(p,x,0),i->groups(p,i));
        if(Permissions.role(p).equals("owner"))page.add("新建自定义组",()->{
            int id=1;while(Permissions.hasRole("custom"+id))id++;
            String name="custom"+id;ops.run(p,"camprole","define "+name+" travel,chat");group(p,name,0);
        });
        page.add("设置玩家权限",()->players(p,0));back(page);
        page.show("权限组管理","camprole define <group> travel,chat,build");
    }
    void group(Player p,String group,int pos){
        if(!Permissions.manages(p))return;
        Page page=page(p);
        if(!Permissions.builtin.contains(group)&&Permissions.role(p).equals("owner")){
            menus.list(page,Permissions.caps,pos,k->(Arrays.asList(Permissions.grants(group).split(",")).contains(k)?"[green]+ []":"– ")+k,k->{
                if(!Permissions.role(p).equals("owner"))return;
                Set<String> values=new LinkedHashSet<>(Arrays.asList(Permissions.grants(group).split(",")));values.remove("");
                if(!values.remove(k))values.add(k);
                ops.run(p,"camprole","define "+group+" "+(values.isEmpty()?"none":String.join(",",values)));group(p,group,pos);
            },i->group(p,group,i));
        }
        page.add("返回",()->groups(p,0));page.show("权限组 · "+group,Permissions.grants(group));
    }
    void dormant(Player p,int pos){
        if(!h.enabled)return;
        Page page=page(p);
        menus.list(page,new ArrayList<>(h.life.sleeping),pos,Parallel::key,s->{
            if(can(p,"travel")&&h.life.sleeping.contains(s))Lang.send(p,h.join(p,s));
        },i->dormant(p,i));
        back(page);page.show("休眠区块","唤醒并前往 · "+h.life.sleeping.size());
    }
    void life(Player p,String notice){
        if(!can(p,"life")||g.war.active)return;
        Page page=page(p);
        page.pair("空区休眠时间",()->setting(p,"idle",new int[]{0,30,60,120,300,600,1800,3600}),
            "战斗宽限时间",()->setting(p,"combat",new int[]{0,30,60,120,180,300,600}));
        String adaptive=h.life.adaptive?"off":"on";
        page.add("自动调度 → "+adaptive,()->life(p,ops.run(p,"camplife","adaptive "+adaptive)));
        if(h.enabled)page.add("常驻与休眠",()->worlds(p,0));
        back(page);page.show("区块调度",notice+"\n"+h.life.status());
    }
    void setting(Player p,String op,int[] values){setting(p,op,values,0);}
    void setting(Player p,String op,int[] values,int pos){
        if(g.war.active||!can(p,op.equals("idle")||op.equals("combat")?"life":"backup"))return;
        Page page=page(p);boolean life=op.equals("idle")||op.equals("combat");
        List<Integer> list=new ArrayList<>();for(int i:values)list.add(i);
        menus.list(page,list,pos,i->i==0?"关闭":i+(life?" s":op.equals("interval")?" min":""),i->{
            String result=ops.run(p,life?"camplife":"campbackup",op+" "+i);
            if(life)life(p,result);else archives(p,result);
        },i->setting(p,op,values,i));back(page);page.show(op,life?"s":op.equals("interval")?"min":"keep");
    }
    void worlds(Player p,int pos){
        if(!can(p,"life")||!h.enabled)return;
        Page page=page(p);List<Sector> list=h.list();list.addAll(h.life.sleeping);
        menus.list(page,list,pos,s->key(s)+(h.life.sleeping.contains(s)?" · 休眠":" · "+h.health(s)),s->world(p,s),i->worlds(p,i));
        back(page);page.show("常驻与休眠","camplife");
    }
    void world(Player p,Sector s){
        if(!can(p,"life")||!h.enabled)return;
        Page page=page(p);String k=key(s);
        if(h.life.sleeping.contains(s))page.add("唤醒",()->life(p,ops.run(p,"camplife","wake "+k)));
        else if(s!=state.getSector())page.add("立即休眠",()->life(p,ops.run(p,"camplife","sleep "+k)));
        if(h.life.pin(s)>0)page.add("取消常驻",()->life(p,ops.run(p,"camplife","unpin "+k)));
        List<Integer> rates=s==state.getSector()?Arrays.asList(60):Arrays.asList(5,10,15,20,30,45,60);
        menus.list(page,rates,0,i->"常驻 "+i+" TPS",i->life(p,ops.run(p,"camplife","pin "+k+" "+i)),i->{});
        back(page);page.show("常驻与休眠",k+" · "+h.life.pin(s)+" TPS");
    }
    void archives(Player p,String msg){
        if(!can(p,"backup")||g.war.active)return;
        Page page=page(p);
        page.add("选择备份区块",()->bases(p,0));
        page.pair("备份间隔",()->setting(p,"interval",new int[]{0,1,5,10,15,30,60,120}),
            "保留版本数",()->setting(p,"keep",new int[]{2,4,8,12,24,48,80,100}));
        back(page);page.show("历史存档",msg+"\n"+ops.history.settings());
    }
    void bases(Player p,int pos){
        if(!can(p,"backup")||!g.running())return;
        Page page=page(p);List<Sector> list=new ArrayList<>();
        for(Planet pl:CampaignServer.planets)for(Sector s:pl.sectors)if(s.save!=null)list.add(s);
        menus.list(page,list,pos,Parallel::key,s->versions(p,s,0,""),i->bases(p,i));
        back(page);page.show("选择备份区块","campbackup");
    }
    void versions(Player p,Sector s,int pos,String notice){
        if(!can(p,"backup")||!g.running())return;
        Page page=page(p);
        page.add("立即备份",()->versions(p,s,0,ops.run(p,"campbackup","save "+key(s))));
        try{
            menus.list(page,ops.history.list(s),pos,id->ops.history.label(id).split(" · ")[0],id->{
                if(!can(p,"restore")){Lang.send(p,Permissions.denied);return;}
                Page confirm=page(p);
                confirm.add("[orange]确认回档",()->home(p,ops.run(p,"campbackup","restore "+key(s)+" "+id+" confirm")));
                confirm.add("取消并返回",()->versions(p,s,pos,""));
                confirm.show("单区回档",key(s)+" · "+ops.history.label(id)+"\n仅回退本区地图与库存，共享科研和其他区块不会回退。");
            },i->versions(p,s,i,""));
        }catch(Exception e){notice="读取备份失败。";}
        back(page);page.show("历史存档 · "+key(s),notice+"\n选择版本查看回档确认。");
    }
    void metrics(Player p,int pos){
        if(!can(p,"perf"))return;
        Page page=page(p);menus.list(page,h.monitor.list(),pos,Parallel::key,s->metrics(p,s),i->metrics(p,i));
        back(page);page.show("历史曲线",Telemetry.memory());
    }
    void metrics(Player p,Sector s){
        if(!can(p,"perf"))return;
        Page page=page(p);Telemetry t=h.monitor.metrics;
        page.pair("刷新状态",()->metrics(p,s),"助手曲线",()->t.graph(p,s));
        page.pair("采样 10 秒",()->{if(can(p,"perf"))h.monitor.panel(p,t.start(s));},"热点采样结果",()->h.monitor.panel(p,t.result));
        back(page);page.show("历史曲线",t.trend(s));
    }
    void destinations(Player p,int pos){
        if(!can(p,"sector")||!h.enabled)return;
        Page page=page(p);List<Sector> list=new ArrayList<>();
        for(Sector from:h.list())for(Sector s:from.planet.sectors)if(!s.hasBase()&&!h.live(s)&&!list.contains(s)&&g.available(s))list.add(s);
        menus.list(page,list,pos,s->s.planet.localizedName+" · "+CampaignServer.label(s),s->sources(p,s,0),i->destinations(p,i));
        back(page);page.show("跨区发射","选择目标区块");
    }
    void sources(Player p,Sector dest,int pos){
        if(!can(p,"sector")||!h.enabled)return;
        Page page=page(p);List<Sector> list=new ArrayList<>();
        for(Sector s:h.list())if(s.planet==dest.planet&&s!=dest&&s.hasBase())list.add(s);
        menus.list(page,list,pos,Parallel::key,from->launch(p,from,dest,"",0),i->sources(p,dest,i));
        back(page);page.show("选择发射基地","→ "+key(dest));
    }
    void launch(Player p,Sector from,Sector dest,String cargo,int pos){
        if(!can(p,"sector")||!h.enabled)return;
        Page page=page(p);CampaignServer.Launch plan=g.plan(dest,cargo,from);
        StringBuilder summary=new StringBuilder(key(from)+" → "+key(dest)+"\n"+cargo+"\n");
        if(plan.error==null){
            plan.cost.each((i,n)->{if(n>0)summary.append(i.localizedName).append(" × ").append(n).append("  ");});
            page.add("[accent]确认发射",()->{
                if(page.revision!=h.revision){home(p,"并行设置已变化，请重新选择。");return;}
                home(p,ops.run(p,"camplaunch",key(from)+" "+dest.id+" "+cargo));
            });
        }else summary.append(plan.error);
        if(dest.allowLaunchSchematics()&&dest.planet==mindustry.content.Planets.serpulo){
            page.pair("core=foundation",()->launch(p,from,dest,"core=foundation",0),"core=nucleus",()->launch(p,from,dest,"core=nucleus",0));
        }
        if(dest.allowLaunchLoadout()){
            List<Item> items=new ArrayList<>();ItemSeq stock=g.stock(from);
            for(Item item:content.items())if(item.unlocked()&&stock.get(item)>0&&Compat.allowed(item,dest.planet))items.add(item);
            menus.list(page,items,pos,i->i.localizedName+" +100",i->{
                Map<String,Integer> load=new LinkedHashMap<>();
                for(String word:cargo.split(" "))if(word.contains("=")&&!word.startsWith("core="))load.put(word.split("=")[0],Strings.parseInt(word.split("=")[1],0));
                load.merge(i.name,100,Integer::sum);
                StringBuilder b=new StringBuilder(cargo.startsWith("core=")?cargo.split(" ")[0]:"");
                load.forEach((k,n)->b.append(" ").append(k).append("=").append(n));
                launch(p,from,dest,b.toString().trim(),pos);
            },i->launch(p,from,dest,cargo,i));
        }
        page.add("重置载荷",()->launch(p,from,dest,"",0));page.add("返回",()->sources(p,dest,0));
        page.show("跨区发射",summary.toString());
    }
}
