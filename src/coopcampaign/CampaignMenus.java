package coopcampaign;

import arc.util.*;
import mindustry.content.TechTree;
import mindustry.content.TechTree.TechNode;
import mindustry.gen.*;
import mindustry.type.*;
import mindustry.ui.Menus;
import java.util.*;
import static mindustry.Vars.*;
import static coopcampaign.CampaignServer.*;

/** Standard client menus. A response consumes one short-lived per-connection menu. */
final class CampaignMenus{
    private final CampaignServer server;
    private final Research tech;
    private final Map<Player,Page> open = new IdentityHashMap<>();
    private final int[] ids = new int[32];
    private int next;
    CampaignMenus(CampaignServer server, Research tech){
        this.server = server;
        this.tech = tech;
        for(int i=0;i<ids.length;i++){
            final int index = i;
            ids[i] = Menus.registerMenu((p,option) -> {
                Page page = open.get(p);
                if(page == null || page.id != ids[index]) return;
                open.remove(p);
                if(option < 0 || option >= page.actions.size() || page.match!=server.war.active || !server.multi.present(p) || p.con == null || p.con != page.con) return;
                if(Time.millis() - page.time > 120000){ Lang.send(p,"菜单已过期，请重新打开。"); return; }
                try{ page.actions.get(option).run(); }
                catch(Throwable t){ Log.err(t); Lang.send(p,"操作失败，请联系服主查看日志。"); }
            });
        }
    }
    void clear(){ open.clear(); }
    void forget(Player p){ open.remove(p); }
    private boolean ok(Player p){
        if(!server.running()){ Lang.send(p,"本服当前未运行战役。"); return false; }
        return true;
    }
    private boolean allowed(Player p){
        if(!ok(p)) return false;
        if(!tech.canView(p)){ Lang.send(p,"当前无权使用科研菜单。"); return false; }
        return true;
    }
    void register(CommandHandler h){
        h.<Player>register("campsettings","战役设置 / Campaign settings",(a,p)->{
            if(server.war.active)server.war.menu.show(p,"");
            else if(ok(p))settings(p,"");
        });
        h.<Player>register("campsave","Save campaign",(a,p)->{
            if(!Permissions.can(p,"save")){Lang.send(p,"仅管理员可以保存战役。");return;}
            if(ok(p))Lang.send(p,server.checkpointSafe()?"Campaign saved":"战役存档失败。");
        });
        h.<Player>register("campdifficulty","<level>","战役难度 / Difficulty",(a,p)->Lang.send(p,Permissions.can(p,"sector")?server.difficulty(a[0]):"仅管理员可以修改难度。"));
        h.<Player>register("tech","[node...]","共享科技树，可按中文名或内部名查看节点。",(a,p) -> {
            if(server.war.active){server.war.menu.tree(p,0);return;}
            if(!allowed(p)) return;
            TechNode n = a.length == 0 ? tech.root() : tech.find(a[0]);
            if(n == null) Lang.send(p,"当前星球未找到该科技。"); else tree(p,n,0,"");
        });
        h.<Player>register("research","<node...>","向指定科技投入现有材料，可分次投入。",(a,p) -> {
            if(server.war.active){Lang.send(p,server.war.command(p,"research "+a[0]));return;}
            if(ok(p)) Lang.send(p,tech.spend(p,tech.find(a[0])));
        });
        h.<Player>register("techperm","[policy] [player...]","管理员设置科研权限。",(a,p) -> {
            if(!Permissions.manages(p)){ Lang.send(p,"仅管理员可修改科研权限。"); return; }
            String message = tech.permissions(a);
            Log.info("Campaign permissions by @: @",p.plainName(),message);
            Lang.send(p,message);
        });
        h.<Player>register("sectors","查看本星球区块，管理员可切换。",(a,p) -> { if(ok(p)) sectors(p,0); });
        h.<Player>register("camproute","[destination] [source]","查看运输目的地，管理员可重定向发射台。",(a,p) -> {
            if(a.length==1&&a[0].equals("menu")&&ok(p)){routes(p,null,0);return;}
            if(a.length > 0 && !a[0].equals("status") && !Permissions.can(p,"route")){ Lang.send(p,"仅管理员可修改运输路线。"); return; }
            if(a.length==2&&"select".equals(a[0])&&ok(p)){
                Sector here=server.multi.sector(p);Item item=content.item(a[1]);
                if(item!=null&&!Compat.legacyPads(here.planet))confirmGather(p,here,item,server.freight.pads.redirectable(here,item.name),0);
                return;
            }
            Lang.send(p,server.route(a));
        });
        h.<Player>register("sector","<sector> [cargo...]","管理员带全员切换区块。",(a,p) -> {
            if(!ok(p)) return;
            if(!Permissions.can(p,"sector")){ Lang.send(p,"仅管理员可切换区块。"); return; }
            Lang.send(p,server.go(server.resolve(server.view().planet,a[0]),text(a,1)));
        });
        h.<Player>register("campaign","[planet] [sector]","战况和科研权限。管理员可切换星球。",(a,p) -> {
            if(a.length > 0){
                if(!Permissions.can(p,"sector")){ Lang.send(p,"仅管理员可切换星球。"); return; }
                if(ok(p)) Lang.send(p,server.select(a));
                return;
            }
            if(ok(p)) Lang.send(p,server.status() + "\n你的编号 #" + p.id + "  ·  " +
                (tech.canSpend(p) ? "可投入科研" : tech.canView(p) ? "只读" : "科研菜单未授权"));
        });
    }
    private void settings(Player p,String notice){
        if(!ok(p))return;
        Page page=new Page(p);
        page.pair("并行区块",()->parallel(p),"运输路线",()->routes(p,null,0));
        page.add("服务器管理",()->server.ops.ui.home(p,""));
        page.pair("全服速度",()->options(p,"speed",java.util.Arrays.asList(coopclock.Speeds.rates),0),"赛普罗 PvP",()->server.war.menu.show(p,""));
        if(Permissions.manages(p)){
            page.pair("科研权限",()->options(p,"techperm",Arrays.asList("all","view","admin","grant","revoke","reset","clear"),0),
                "调速权限",()->options(p,"speedperm",Arrays.asList("admin","all"),0));
            page.pair("战役难度",()->options(p,"campdifficulty",Arrays.asList("casual","easy","normal","hard","eradication"),0),
                "保存",()->{if(Permissions.manages(p))settings(p,server.checkpointSafe()?"Campaign saved":"战役存档失败。");});
            if(server.multi.enabled)page.add("区块暂停与继续",()->toggle(p,0));
        }
        page.pair("中文",()->settings(p,Lang.change(p,"zh")),"English",()->settings(p,Lang.change(p,"en")));
        page.add("自动选择语言",()->settings(p,Lang.change(p,"auto")));
        page.show("战役设置",notice+"\n科研策略 "+tech.policy()+" · "+CampaignClock.rate());
    }
    private void options(Player p,String op,List<String> values,int pos){
        Page page=new Page(p);
        list(page,values,pos,x->x,x->{
            if(!Permissions.manages(p)&&!op.equals("speed"))return;
            if(op.equals("techperm")&&Arrays.asList("grant","revoke","reset").contains(x)){playerChoice(p,x,0);return;}
            if(op.equals("techperm")&&x.equals("clear")){
                Page confirm=new Page(p);
                confirm.add("确认",()->{if(Permissions.manages(p))settings(p,tech.permissions(new String[]{"clear"}));});
                confirm.add("返回",()->settings(p,""));confirm.show("科研权限","clear");return;
            }
            String[] a={x};
            settings(p,op.equals("techperm")?tech.permissions(a):op.equals("speedperm")?server.clock.permissions(a):
                op.equals("speed")?server.clock.command(p,a):server.difficulty(x));
        },i->options(p,op,values,i));
        if(op.equals("speed"))page.pair("暂停",()->settings(p,server.clock.command(p,new String[]{"pause"})),
                "继续",()->settings(p,server.clock.command(p,new String[]{"resume"})));
        page.add("返回",()->settings(p,""));page.show("战役设置","/"+op);
    }
    private void playerChoice(Player p,String op,int pos){
        Page page=new Page(p);List<Player> list=server.multi.players();list.removeIf(x->x.admin);
        list(page,list,pos,x->x.plainName()+" #"+x.id,x->{
            if(Permissions.manages(p)&&server.multi.present(x))settings(p,tech.permissions(new String[]{op,"#"+x.id}));
        },i->playerChoice(p,op,i));
        page.add("返回",()->settings(p,""));page.show("科研权限",op);
    }
    private void toggle(Player p,int pos){
        Parallel h=server.multi;Page page=new Page(p);
        list(page,h.list(),pos,s->(h.stopped.contains(s)?"继续 ":"暂停 ")+place(s),s->{
            if(fresh(page,true))settings(p,h.command(p,new String[]{h.stopped.contains(s)?"resume":"pause",Parallel.key(s)}));
        },i->toggle(p,i));
        page.add("返回",()->settings(p,""));page.show("区块暂停与继续","/multi pause | resume");
    }
    private void routes(Player p,Sector source,int pos){
        if(!ok(p))return;
        Sector here=server.multi.sector(p);
        Page page=new Page(p);List<Sector> list=new ArrayList<>();
        for(Sector s:here.planet.sectors)if(s.hasBase()&&s!=source)list.add(s);
        if(Permissions.can(p,"route")){
            if(source==null&&!Compat.legacyPads(here.planet))
                page.add("[accent]按物品汇入当前区块",()->{if(routeFresh(page)&&server.multi.sector(p)==here)gather(p,here,0);});
            list(page,list,pos,CampaignServer::label,s->{
                if(!routeFresh(page)||server.multi.sector(p)!=here)return;
                if(source==null)routes(p,s,0);
                else settings(p,server.route(new String[]{""+s.id,""+source.id}));
            },i->routes(p,source,i));
            if(source!=null)page.add("停运",()->{if(routeFresh(page)&&server.multi.sector(p)==here)settings(p,server.route(new String[]{"off",""+source.id}));});
        }
        page.add("返回",()->settings(p,""));
        page.show("运输路线",(source==null?"发射基地":label(source)+" →")+"\n"+server.route(new String[0])+"\n"+server.route(new String[]{"status"}));
    }
    private void gather(Player p,Sector here,int pos){
        if(!ok(p)||!Permissions.can(p,"route")||server.multi.sector(p)!=here)return;
        PadNetwork pads=server.freight.pads;
        Page page=new Page(p);
        Map<Item,List<Sector>> choices=new LinkedHashMap<>();
        for(Item item:content.items()){
            List<Sector> from=pads.redirectable(here,item.name);
            if(!from.isEmpty())choices.put(item,from);
        }
        list(page,new ArrayList<>(choices.keySet()),pos,i->i.localizedName+" × "+choices.get(i).size(),i->{
            if(!routeFresh(page)||server.multi.sector(p)!=here)return;
            confirmGather(p,here,i,choices.get(i),pos);
        },n->gather(p,here,n));
        page.add("返回",()->routes(p,null,0));
        page.show("按物品汇入当前区块",choices.isEmpty()?"没有可改线的出口基地。":label(here)+" · /camproute gather copper");
    }
    private void confirmGather(Player p,Sector here,Item i,List<Sector> sources,int pos){
        if(!Permissions.can(p,"route")||server.multi.sector(p)!=here)return;
        if(sources.isEmpty()){Lang.send(p,"没有可改线的出口基地。");return;}
        PadNetwork pads=server.freight.pads;
        Page confirm=new Page(p);
        confirm.add("确认改线",()->{
            if(!routeFresh(confirm)||server.multi.sector(p)!=here)return;
            if(!sources.equals(pads.redirectable(here,i.name))){gather(p,here,pos);return;}
            settings(p,pads.gather(here,i.name));
        });
        confirm.add("取消并返回",()->gather(p,here,pos));
        confirm.show("按物品汇入当前区块",i.localizedName+" × "+sources.size()+" → "+label(here)+"\n将同时改动这些基地的全部出口物品。");
    }
    private boolean routeFresh(Page page){return Permissions.can(page.p,"route")&&fresh(page,false);}
    void parallel(Player p){
        if(!ok(p))return;
        Parallel h=server.multi;
        Page page=new Page(p);
        if(h.enabled){
            if(!h.life.sleeping.isEmpty())page.add("休眠区块",()->server.ops.ui.dormant(p,0));
            for(Sector s:h.list()){
                if(s==h.sector(p) || !h.usable(s))continue;
                page.add("[accent]前往 "+place(s)+(s==h.home()?"（主区）":""),()->{
                    if(fresh(page,false))Lang.send(p,h.command(p,new String[]{"join",Parallel.key(s)}));
                });
            }
        }
        if(Permissions.can(p,"sector")){
            if(!h.enabled)page.add("[accent]开启并行模式",()->{
                if(fresh(page,true)){Lang.send(p,h.command(p,new String[]{"on"}));parallel(p);}
            });
            else{
                page.pair("开放区块",()->{if(fresh(page,true))planets(p);},"更换主区",()->{if(fresh(page,true))choose(p,"home");});
                page.add("[orange]关闭并行并集合",()->{if(fresh(page,true))choose(p,"off");});
            }
            page.add("区块上限 · "+h.max,()->{if(fresh(page,true))limit(p);});
        }
        if(Permissions.can(p,"perf"))page.add("区块性能",()->h.monitor.panel(p,""));
        page.add("刷新状态",()->parallel(p));
        page.add("战役设置",()->settings(p,""));
        page.add("服务器管理",()->server.ops.ui.home(p,""));
        StringBuilder summary=new StringBuilder("已开放 "+h.list().size()+" / "+h.max+"   ·   在线 "+h.count()+" 人");
        for(Sector s:h.list())summary.append("\n").append(s==h.home()?"[accent]主区[]  ":"").append(place(s)).append("   ").append(h.population(s)).append(" 人 · ").append(h.health(s));
        page.show("并行区块",h.enabled?summary+"\n前往只移动自己。":
            "并行模式已关闭。\n当前区块 · "+place(h.home())+"\n"+(Permissions.can(p,"sector")?"开启后当前区块成为主区。":"需由服主或管理员开启。"));
    }
    private static String place(Sector s){return s.planet.localizedName+" · "+label(s);}
    private boolean fresh(Page page,boolean admin){
        if(admin && !Permissions.can(page.p,"sector")){Lang.send(page.p,"只有服主或管理员可以修改并行设置。");return false;}
        if(page.revision!=server.multi.revision){Lang.send(page.p,"并行设置已变化，请重新选择。");parallel(page.p);return false;}
        return true;
    }
    private void limit(Player p){
        Parallel h=server.multi;
        Page page=new Page(p);
        List<Integer> values=new ArrayList<>();
        for(int i=Math.max(2,h.list().size());i<=h.ceiling;i++)values.add(i);
        for(int i=0;i<values.size();i+=2){
            int n=values.get(i);
            if(i+1<values.size())page.pair(n+" 个区块",()->setLimit(page,n),(n+1)+" 个区块",()->setLimit(page,n+1));
            else page.add(n+" 个区块",()->setLimit(page,n));
        }
        page.add("返回并行区块",()->parallel(p));
        page.show("并行区块上限","当前上限 "+h.max+"，含主区。调整后会保存到服务端。\n同时运行的区块越多，占用的内存越大。");
    }
    private void setLimit(Page page,int n){
        if(!fresh(page,true))return;
        Lang.send(page.p,server.multi.command(page.p,new String[]{"limit",Integer.toString(n)}));
        parallel(page.p);
    }
    private void choose(Player p,String action){
        Parallel h=server.multi;
        boolean off=action.equals("off");
        Page page=new Page(p);
        for(Sector s:h.list()){
            if(!h.usable(s) || !off && s==h.home())continue;
            page.add((s==h.home()?"[accent]主区 · ":"")+place(s),()->{if(fresh(page,true))confirm(p,s,action);});
        }
        page.add("返回并行区块",()->parallel(p));
        page.show(off?"选择集合区块":"选择新主区",off?"请选择全员集合地点，下一步确认关闭。":
            "当前主区 · "+place(h.home())+"\n"+(h.list().size()<2?"请先开放另一个区块。":"更换主区不会移动在线玩家。"));
    }
    private void confirm(Player p,Sector s,String action){
        Parallel h=server.multi;
        Page page=new Page(p);
        boolean off=action.equals("off");
        page.add(off?"[orange]确认关闭并集合":"[accent]确认设为主区",()->{
            if(!fresh(page,true) || !h.enabled || !h.usable(s))return;
            String result=h.command(p,new String[]{action,Parallel.key(s)});
            Lang.send(p,result);
            if(h.enabled)parallel(p);
        });
        page.add("取消并返回",()->parallel(p));
        page.show(off?"关闭并行并集合":"更换主区","[accent]"+place(s)+"[]\n"+(off?
            "将保存全部区块并把全员带到这里。":"新加入和重连的玩家会到这里。在线玩家留在原地。"));
    }
    final class Page{
        final boolean match=server.war.active;
        final Player p;
        final mindustry.net.NetConnection con;
        final int id = ids[next++ & (ids.length-1)];
        final long time = Time.millis();
        final long revision = server.multi.revision;
        final ArrayList<Runnable> actions = new ArrayList<>();
        final ArrayList<String[]> rows = new ArrayList<>();
        Page(Player p){ this.p=p; this.con=p.con; }
        void add(String name,Runnable run){ rows.add(new String[]{name}); actions.add(run); }
        void pair(String a,Runnable x,String b,Runnable y){ rows.add(new String[]{a,b}); actions.add(x); actions.add(y); }
        void show(String title,String body){
            add("[lightgray]关闭",() -> {});
            open.put(p,this);
            for(String[] row:rows)for(int i=0;i<row.length;i++)row[i]=Lang.text(p,row[i]);
            Call.menu(p.con,id,Lang.text(p,title),Lang.text(p,body),rows.toArray(new String[0][]));
        }
    }
    <T> void list(Page page,List<T> values,int index,java.util.function.Function<T,String> name,
                          java.util.function.Consumer<T> choose,java.util.function.IntConsumer flip){
        int count = Math.max(1,(values.size()+7)/8);
        int pos = Math.max(0,Math.min(index,count-1));
        int end = Math.min(values.size(),(pos+1)*8);
        for(int i=pos*8;i<end;i+=2){
            T a = values.get(i);
            if(i+1 < end){
                T b = values.get(i+1);
                page.pair(name.apply(a),() -> choose.accept(a),name.apply(b),() -> choose.accept(b));
            }else page.add(name.apply(a),() -> choose.accept(a));
        }
        if(count > 1) page.pair("上一页 " + (pos+1)+"/"+count,() -> flip.accept((pos+count-1)%count),
            "下一页",() -> flip.accept((pos+1)%count));
    }
    private void tree(Player p,TechNode n,int index,String notice){
        if(!allowed(p) || !tech.belongs(n)) return;
        Page page = new Page(p);
        if(tech.canSpend(p) && n.content.locked() && tech.ready(n)){
            page.add("[accent]确认投入现有材料",() -> {
                if(!allowed(p)) return;
                String result = tech.spend(p,n);
                tree(p,n,index,result);
            });
        }
        if(n == tech.root()){
            page.add("[accent]查看满足前置的科技",() -> ready(p,0));
            for(TechNode other:TechTree.roots)if(other!=n&&tech.belongs(other))
                page.add(other.content.localizedName,()->tree(p,other,0,""));
        }
        if(n != tech.root() && n.parent == null) page.add("科技树首页",() -> tree(p,tech.root(),0,""));
        List<TechNode> children = new ArrayList<>();
        for(TechNode child : n.children) if(tech.belongs(child)) children.add(child);
        list(page,children,index,k -> k.content.localizedName+" "+tech.icon(k),
            k -> tree(p,k,0,""),i -> tree(p,n,i,""));
        if(n.parent != null) page.pair("返回上级",() -> tree(p,n.parent,0,""),"科技树首页",() -> tree(p,tech.root(),0,""));
        page.show("[accent]共享科技树 · "+server.view().planet.localizedName,
            (notice.isEmpty() ? "" : notice+"\n") + tech.detail(n) + "\n[lightgray]" +
            (tech.canSpend(p) ? "投入会消耗共享库存，材料不足时保留进度。" : "只读模式。") + "[]");
    }
    private void ready(Player p,int index){
        if(!allowed(p)) return;
        Page page = new Page(p);
        List<TechNode> nodes = new ArrayList<>();
        for(TechNode n : TechTree.all) if(tech.belongs(n) && n.content.locked() && tech.ready(n)) nodes.add(n);
        list(page,nodes,index,n -> n.content.localizedName,n -> tree(p,n,0,""),i -> ready(p,i));
        page.add("科技树首页",() -> tree(p,tech.root(),0,""));
        page.show("满足前置的科技","共 " + nodes.size() + " 项，点选查看费用与库存。");
    }
    void planets(Player p){
        if(!ok(p)) return;
        Page page = new Page(p);
        for(Planet planet : CampaignServer.planets){
            page.add(planet.localizedName+" · 基地 "+planet.sectors.count(Sector::hasBase), () -> sectors(p,planet,0));
        }
        page.add("并行区块",()->parallel(p));
        page.show("[accent]星球地图[]","当前位置  "+server.view().planet.localizedName+" · "+label(server.view())+"\n选择星球浏览区块。并行模式下可进入已开放区块。");
    }
    private void sectors(Player p,int index){ sectors(p,server.view().planet,index); }
    private void sectors(Player p,Planet planet,int index){
        if(!ok(p)) return;
        Page page = new Page(p);
        List<Sector> list = new ArrayList<>();
        for(Sector s : planet.sectors)
            if(s.hasBase() || s.preset != null && Compat.requiresUnlock(s.preset) || server.available(s)) list.add(s);
        list.sort(Comparator.comparingInt(s -> s.hasBase() ? 0 : server.available(s) ? 1 : 2));
        list(page,list,index,s -> (s.hasBase() ? "[green]" : server.available(s) ? "[accent]" : "[gray]")+label(s),
            s -> reviewTravel(p,s,index),i -> sectors(p,planet,i));
        page.add("返回星球列表",() -> planets(p));
        page.show("[accent]联机战役 · "+planet.localizedName,"[green]已有基地[]   [accent]可选[]   [gray]未开放[]\n仅管理员可开放或合并区块。");
    }
    void reviewTravel(Player p,Sector s,int index){
        if(!ok(p)) return;
        Page page = new Page(p);
        CampaignServer.Launch launch = server.plan(s,"");
        StringBuilder msg = new StringBuilder(server.reason(s));
        if(s.hasBase()){
            Room room=server.multi.rooms.get(s);
            msg.append("\n第 ").append(room!=null?room.wave:s == state.getSector() ? state.wave : s.info.wave).append(" 波");
            if(s.info.destination != null && s.info.destination != s) msg.append("\n运输至 ").append(label(s.info.destination));
            msg.append("\n基地库存");
            (room==null?s.items():room.displayStock()).each((item,amount) -> { if(amount > 0) msg.append("\n").append(item.localizedName).append("  ").append(amount); });
        }
        if(s.preset != null && s.preset.techNode != null && s.preset.locked()){
            for(mindustry.game.Objectives.Objective goal : s.preset.techNode.objectives)
                if(goal instanceof mindustry.game.Objectives.SectorComplete && !goal.complete())
                    msg.append("\n需要占领 ").append(((mindustry.game.Objectives.SectorComplete)goal).preset.localizedName);
        }
        if(launch.from != null){
            msg.append("\n发射基地  ").append(label(launch.from)).append("\n发射消耗");
            launch.cost.each((item,num) -> msg.append("\n").append(item.localizedName).append(" × ").append(num));
        }
        if(launch.error != null && !launch.error.equals(server.reason(s))) msg.append("\n").append(launch.error);
        if(server.multi.enabled){
            if(server.multi.life.sleeping.contains(s)){
                page.add("[accent]唤醒并前往",()->{if(fresh(page,false)&&Permissions.can(p,"travel"))Lang.send(p,server.multi.join(p,s));});
            }else if(server.multi.usable(s)){
                if(s!=server.multi.sector(p))page.add("[accent]仅自己前往",()->{if(fresh(page,false)&&Permissions.can(p,"travel"))Lang.send(p,server.multi.join(p,s));});
                if(Permissions.can(p,"sector")){
                    if(s!=server.multi.home())page.add("设为主区",()->{if(fresh(page,true))confirm(p,s,"home");});
                    page.add("[orange]关闭并集合到这里",()->{if(fresh(page,true))confirm(p,s,"off");});
                }
            }else if(Permissions.can(p,"sector") && !server.multi.live(s) && launch.error==null)page.add("[accent]开放并行区块",()->{
                if(!fresh(page,true) || !server.multi.enabled)return;
                if(server.plan(s,"").from!=launch.from){Lang.send(p,"发射基地已变化，请重新选择。");return;}
                Lang.send(p,server.multi.command(p,new String[]{"open",Parallel.key(s)}));
                if(index>=0)parallel(p);
            });
        }else if(Permissions.can(p,"sector") && launch.error == null && state.getSector() != s){
            page.add("[orange]确认全员切换",() -> {
                if(!fresh(page,true) || !ok(p) || state.gameOver) return;
                CampaignServer.Launch now = server.plan(s,"");
                if(now.from != launch.from){ Lang.send(p,"发射基地已变化，请重新选择。"); return; }
                Lang.send(p,server.go(s,""));
            });
        }
        if(server.multi.enabled&&Permissions.can(p,"sector")&&!server.multi.life.allowed(s)&&!s.hasBase())
            page.add("选择发射基地",()->server.ops.ui.sources(p,s,0));
        if(index >= 0) page.add("返回区块列表",() -> sectors(p,s.planet,index));
        page.show(s.planet.localizedName+" · "+label(s),msg.toString());
    }
}
