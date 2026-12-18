package coopcampaign;

import arc.util.*;
import mindustry.gen.Player;
import mindustry.type.*;
import java.util.*;
import static mindustry.Vars.*;

/** Admin-only, including menu callbacks and console equivalents. */
final class Monitor{
    final SectorMeter primary=new SectorMeter();
    final Parallel hub;
    final Telemetry metrics=new Telemetry(this);
    void sample(long now){metrics.sample(now);}
    Monitor(Parallel h,CommandHandler console){
        hub=h;
        console.register("campperf","[action...]","Sector performance | save/retry <planet> <id>",a->Log.info("@",Lang.console(command(null,String.join(" ",a)))));
        netServer.clientCommands.<Player>register("campperf","[action...]","区块性能与恢复",(a,p)->{
            if(a.length==0&&Permissions.can(p,"perf"))panel(p,"");
            else Lang.send(p,command(p,String.join(" ",a)));
        });
    }
    Map<Sector,Room> rooms(){return hub.game.war.active?hub.game.war.rooms:hub.rooms;}
    String line(Sector s){
        Room r=rooms().get(s);
        if(r==null)return !hub.game.war.active&&s==state.getSector()?primary.text()+" · R "+hub.recovery.restarts.getOrDefault(s,0):"休眠";
        return (r.failed?"故障":r.paused?"暂停":"运行")+" · "+r.performance()+" · R "+hub.recovery.restarts.getOrDefault(s,0);
    }
    List<Sector> list(){return hub.game.war.active?new ArrayList<>(rooms().keySet()):hub.list();}
    String command(Player p,String raw){
        if(!Permissions.can(p,"perf"))return "仅管理员可查看区块性能。";
        if(!hub.game.war.active&&!hub.game.running())return "当前没有进行中的战役。";
        if(raw.isEmpty()||raw.equals("list")){
            StringBuilder b=new StringBuilder("区块性能 · TPS · 平均/峰值 · U/B · Q · R\n"+Telemetry.memory());
            for(Sector s:list())b.append("\n").append(Parallel.key(s)).append(" · ").append(line(s));
            return b.toString();
        }
        String[] a=raw.trim().split("\\s+");
        if(raw.equals("result"))return metrics.result;
        if(a.length==3){
            Planet planet=CampaignServer.planet(a[1]);
            Sector s=planet==null?null:hub.game.resolve(planet,a[2]);
            if(s!=null&&a[0].equals("history"))return metrics.trend(s);
            if(s!=null&&a[0].equals("profile"))return metrics.start(s);
            Room r=rooms().get(s);
            if(r==null)return "目标分区未开放。";
            if(!Permissions.can(p,"save"))return Permissions.denied;
            if(a[0].equals("retry"))return hub.recovery.retry(s);
            if(a[0].equals("save")&&!r.failed){
                try{
                    if(hub.game.war.active)hub.game.war.save(r);
                    else if(!hub.game.saveRoom(r))return "战役存档失败。";
                    return "已保存分区 "+r.name;
                }catch(Exception e){Log.err(e);return "战役存档失败。";}
            }
        }
        return "campperf | campperf save/retry <planet> <id>";
    }
    void panel(Player p,String notice){
        if(!Permissions.can(p,"perf"))return;
        CampaignMenus.Page page=hub.game.menus.new Page(p);
        page.pair("刷新状态",()->panel(p,""),"分区存档与恢复",()->choose(p,0));
        page.pair("历史曲线",()->hub.game.ops.ui.metrics(p,0),"热点采样结果",()->panel(p,metrics.result));
        page.add("返回",()->{if(hub.game.war.active)hub.game.war.menu.show(p,"");else hub.game.menus.parallel(p);});
        page.show("区块性能",notice+"\n"+command(p,"")+"\nU 单位 · B 建筑 · Q 收发队列 · R 恢复次数");
    }
    void choose(Player p,int pos){
        if(!Permissions.can(p,"perf"))return;
        CampaignMenus.Page page=hub.game.menus.new Page(p);
        hub.game.menus.list(page,new ArrayList<>(rooms().values()),pos,
            r->(r.failed?"重试恢复 ":"保存 ")+r.name,
            r->panel(p,rooms().get(r.sector)==r?command(p,(r.failed?"retry ":"save ")+r.name):"区块状态已变化。"),n->choose(p,n));
        page.add("返回",()->panel(p,""));page.show("分区存档与恢复","campperf save / retry");
    }
}
