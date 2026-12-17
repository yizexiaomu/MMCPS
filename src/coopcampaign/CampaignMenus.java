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
                if(option < 0 || option >= page.actions.size() || !server.running() || !server.multi.present(p) || p.con == null || p.con != page.con) return;
                if(Time.millis() - page.time > 120000){ p.sendMessage("菜单已过期，请重新打开。"); return; }
                try{ page.actions.get(option).run(); }
                catch(Throwable t){ Log.err(t); p.sendMessage("操作失败，请联系服主查看日志。"); }
            });
        }
    }
    void clear(){ open.clear(); }
    void forget(Player p){ open.remove(p); }
    private boolean ok(Player p){
        if(!server.running()){ p.sendMessage("本服当前未运行战役。"); return false; }
        return true;
    }
    private boolean allowed(Player p){
        if(!ok(p)) return false;
        if(!tech.canView(p)){ p.sendMessage("当前无权使用科研菜单。"); return false; }
        return true;
    }
    void register(CommandHandler h){
        h.<Player>register("tech","[node...]","共享科技树，可按中文名或内部名查看节点。",(a,p) -> {
            if(!allowed(p)) return;
            TechNode n = a.length == 0 ? tech.root() : tech.find(a[0]);
            if(n == null) p.sendMessage("当前星球未找到该科技。"); else tree(p,n,0,"");
        });
        h.<Player>register("research","<node...>","向指定科技投入现有材料，可分次投入。",(a,p) -> {
            if(ok(p)) p.sendMessage(tech.spend(p,tech.find(a[0])));
        });
        h.<Player>register("techperm","[policy] [player...]","管理员设置科研权限。",(a,p) -> {
            if(!p.admin){ p.sendMessage("仅管理员可修改科研权限。"); return; }
            String message = tech.permissions(a);
            Log.info("Campaign permissions by @: @",p.plainName(),message);
            p.sendMessage(message);
        });
        h.<Player>register("sectors","查看本星球区块，管理员可切换。",(a,p) -> { if(ok(p)) sectors(p,0); });
        h.<Player>register("camproute","[destination] [source]","查看运输目的地，管理员可重定向发射台。",(a,p) -> {
            if(a.length > 0 && !p.admin){ p.sendMessage("仅管理员可修改运输路线。"); return; }
            p.sendMessage(server.route(a));
        });
        h.<Player>register("sector","<sector> [cargo...]","管理员带全员切换区块。",(a,p) -> {
            if(!ok(p)) return;
            if(!p.admin){ p.sendMessage("仅管理员可切换区块。"); return; }
            p.sendMessage(server.go(server.resolve(server.view().planet,a[0]),text(a,1)));
        });
        h.<Player>register("campaign","[planet] [sector]","战况和科研权限。管理员可切换星球。",(a,p) -> {
            if(a.length > 0){
                if(!p.admin){ p.sendMessage("仅管理员可切换星球。"); return; }
                if(ok(p)) p.sendMessage(server.select(a));
                return;
            }
            if(ok(p)) p.sendMessage(server.status() + "\n你的编号 #" + p.id + "  ·  " +
                (tech.canSpend(p) ? "可投入科研" : tech.canView(p) ? "只读" : "科研菜单未授权"));
        });
    }
    void parallel(Player p){
        if(!ok(p))return;
        Parallel h=server.multi;
        Page page=new Page(p);
        if(h.enabled){
            for(Sector s:h.list()){
                if(s==h.sector(p) || !h.usable(s))continue;
                page.add("[accent]前往 "+place(s)+(s==h.home()?"（主区）":""),()->{
                    if(fresh(page,false))p.sendMessage(h.command(p,new String[]{"join",Parallel.key(s)}));
                });
            }
        }
        if(p.admin){
            if(!h.enabled)page.add("[accent]开启并行模式",()->{
                if(fresh(page,true)){p.sendMessage(h.command(p,new String[]{"on"}));parallel(p);}
            });
            else{
                page.pair("开放区块",()->{if(fresh(page,true))planets(p);},"更换主区",()->{if(fresh(page,true))choose(p,"home");});
                page.add("[orange]关闭并行并集合",()->{if(fresh(page,true))choose(p,"off");});
            }
            page.add("区块上限 · "+h.max,()->{if(fresh(page,true))limit(p);});
        }
        page.add("刷新状态",()->parallel(p));
        StringBuilder summary=new StringBuilder("已开放 "+h.list().size()+" / "+h.max+"   ·   在线 "+h.count()+" 人");
        for(Sector s:h.list())summary.append("\n").append(s==h.home()?"[accent]主区[]  ":"").append(place(s)).append("   ").append(h.population(s)).append(" 人 · ").append(h.health(s));
        page.show("并行区块",h.enabled?summary+"\n前往只移动自己。":
            "并行模式已关闭。\n当前区块 · "+place(h.home())+"\n"+(p.admin?"开启后当前区块成为主区。":"需由服主或管理员开启。"));
    }
    private static String place(Sector s){return s.planet.localizedName+" · "+label(s);}
    private boolean fresh(Page page,boolean admin){
        if(admin && !page.p.admin){page.p.sendMessage("只有服主或管理员可以修改并行设置。");return false;}
        if(page.revision!=server.multi.revision){page.p.sendMessage("并行设置已变化，请重新选择。");parallel(page.p);return false;}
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
        page.p.sendMessage(server.multi.command(page.p,new String[]{"limit",Integer.toString(n)}));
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
            p.sendMessage(result);
            if(h.enabled)parallel(p);
        });
        page.add("取消并返回",()->parallel(p));
        page.show(off?"关闭并行并集合":"更换主区","[accent]"+place(s)+"[]\n"+(off?
            "将保存全部区块并把全员带到这里。":"新加入和重连的玩家会到这里。在线玩家留在原地。"));
    }
    private final class Page{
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
            Call.menu(p.con,id,title,body,rows.toArray(new String[0][]));
        }
    }
    private <T> void list(Page page,List<T> values,int index,java.util.function.Function<T,String> name,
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
        if(n == tech.root()) page.add("[accent]查看满足前置的科技",() -> ready(p,0));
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
            (room==null?s.items():room.stock()).each((item,amount) -> { if(amount > 0) msg.append("\n").append(item.localizedName).append("  ").append(amount); });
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
            if(server.multi.usable(s)){
                if(s!=server.multi.sector(p))page.add("[accent]仅自己前往",()->{if(fresh(page,false))p.sendMessage(server.multi.join(p,s));});
                if(p.admin){
                    if(s!=server.multi.home())page.add("设为主区",()->{if(fresh(page,true))confirm(p,s,"home");});
                    page.add("[orange]关闭并集合到这里",()->{if(fresh(page,true))confirm(p,s,"off");});
                }
            }else if(p.admin && !server.multi.live(s) && launch.error==null)page.add("[accent]开放并行区块",()->{
                if(!fresh(page,true) || !server.multi.enabled)return;
                if(server.plan(s,"").from!=launch.from){p.sendMessage("发射基地已变化，请重新选择。");return;}
                p.sendMessage(server.multi.command(p,new String[]{"open",Parallel.key(s)}));
                if(index>=0)parallel(p);
            });
        }else if(p.admin && launch.error == null && state.getSector() != s){
            page.add("[orange]确认全员切换",() -> {
                if(!fresh(page,true) || !ok(p) || state.gameOver) return;
                CampaignServer.Launch now = server.plan(s,"");
                if(now.from != launch.from){ p.sendMessage("发射基地已变化，请重新选择。"); return; }
                p.sendMessage(server.go(s,""));
            });
        }
        if(index >= 0) page.add("返回区块列表",() -> sectors(p,s.planet,index));
        page.show(s.planet.localizedName+" · "+label(s),msg.toString());
    }
}
