package coopcampaign;

import arc.*;
import arc.util.*;
import mindustry.game.EventType.*;
import mindustry.gen.*;
import mindustry.type.*;
import java.util.*;
import static mindustry.Vars.*;
import static coopcampaign.CampaignServer.label;

/** Host-owned map data. The read path never switches, spends resources, or opens a save. */
final class CampaignAtlas{
    static final String channel = "coop-atlas-160";
    private final CampaignServer server;
    private final CampaignMenus menus;
    private final Map<Player,Long> recent = new IdentityHashMap<>();
    private final Map<Player,Long> commands = new IdentityHashMap<>();
    private final Map<Planet,String> summaries = new IdentityHashMap<>();
    private long refresh;
    private String epoch;

    CampaignAtlas(CampaignServer server, CampaignMenus menus){
        this.server = server;
        this.menus = menus;
        netServer.addPacketHandler(channel,this::request);
        netServer.clientCommands.<Player>register("planetmap","查看联机战役星球地图。",(a,p) -> {
            if(server.war.active){server.war.menu.show(p,"");return;}
            if(!server.running()){Lang.send(p,"当前没有运行战役。");return;}
            if(server.hasSync(p)) Call.clientPacketReliable(p.con,channel,"open "+epoch);
            else menus.planets(p);
        });
        Events.on(PlayerLeave.class,e -> {recent.remove(e.player);commands.remove(e.player);});
        Events.on(UnlockEvent.class,e -> summaries.clear());
        Events.on(SectorCaptureEvent.class,e -> summaries.clear());
        Events.on(TurnEvent.class,e -> summaries.clear());
    }
    void attach(int generation){
        recent.clear();
        commands.clear();
        summaries.clear();
        epoch = Integer.toString(generation);
        state.rules.tags.put(channel,epoch);
        state.rules.tags.put("coop-panel","1");
        StringJoiner names = new StringJoiner(",");
        for(Planet p:CampaignServer.planets) names.add(p.name);
        state.rules.tags.put("coop-atlas-planets",names.toString());
    }
    private String summary(Planet planet){
        long now = Time.millis();
        if(now-refresh >= 1500L){summaries.clear();refresh=now;}
        String cached = summaries.get(planet);
        if(cached != null) return cached;
        StringBuilder b = new StringBuilder(planet.sectors.size);
        for(Sector s:planet.sectors){
            b.append(s==server.view()?'C':s.hasBase()?(s.isAttacked()?'F':'B'):
                server.available(s)?'O':s.preset!=null && Compat.visible(s.preset)?'L':'-');
        }
        String result = b.toString();
        summaries.put(planet,result);
        return result;
    }
    private void request(Player p,String message){
        if(!server.running() || p==null || p.con==null || !p.con.hasConnected || !server.multi.present(p) ||
           message==null || message.length()>96) return;
        String[] a=message.split(" ",-1);
        if(a.length<4 || !epoch.equals(a[1])) return;
        boolean action="do".equals(a[0]) && a.length==7;
        if(!action && a.length!=4)return;
        boolean review = "review".equals(a[0]);
        boolean panel = "view71".equals(a[0]);
        if(!action && !panel && !review && !"view".equals(a[0])) return;
        if(review && !p.admin && !server.multi.enabled){Lang.send(p,"仅服主或管理员可以切换区块。");return;}
        long now=Time.millis();
        if(!action && !review && now-recent.getOrDefault(p,0L)<100L) return;
        if(!action)recent.put(p,now);
        Planet planet=CampaignServer.planet(a[2]);
        int id=Strings.parseInt(a[3],-1);
        if(planet==null || id<0 || id>=planet.sectors.size) return;
        Sector s=planet.sectors.get(id);
        if(action){
            if(now-commands.getOrDefault(p,0L)<150L){
                Call.clientPacketReliable(p.con,channel,"result "+epoch+Lang.text(p,"\n操作过快，请稍后再试。"));return;
            }
            commands.put(p,now);
            String sentEpoch=epoch;
            String reply=apply(p,s,a[4],a[5],a[6]);
            if(server.running() && sentEpoch.equals(epoch) && server.multi.present(p)){
                recent.remove(p);
                Call.clientPacketReliable(p.con,channel,"result "+sentEpoch+"\n"+Lang.text(p,reply));
            }
            return;
        }
        if(review){
            if(!state.gameOver && s!=server.view() && (p.admin || server.multi.enabled && server.multi.live(s)))menus.reviewTravel(p,s,-1);
            return;
        }
        CampaignServer.Launch launch=server.plan(s,"");
        boolean travel=s!=server.view() && !state.gameOver && (server.multi.enabled && server.multi.live(s) || p.admin && launch.error==null);
        if(server.multi.enabled)summaries.clear();
        String header=epoch+" "+planet.name+" "+s.id+" "+(p.admin?"1":"0")+" "+(travel?"1":"0")+" "+summary(planet);
        if(panel)header+=" "+snapshot(launch);
        Call.clientPacketReliable(p.con,channel,header+"\n"+Lang.text(p,describe(s,launch)));
    }
    // Only new clients request this extra field. No names, addresses or player identifiers are sent.
    private String snapshot(CampaignServer.Launch launch){
        Parallel h=server.multi;
        StringBuilder b=new StringBuilder();
        b.append(h.revision).append('/').append(h.enabled?1:0).append('/').append(h.max).append('/').append(h.ceiling)
         .append('/').append(launch.from==null?-1:launch.from.id);
        for(Sector s:h.list()){
            b.append('/').append(s.planet.name).append(':').append(s.id).append(':').append(h.population(s))
             .append(':').append(h.health(s));
        }
        return b.toString();
    }
    private String apply(Player p,Sector s,String rev,String op,String value){
        Parallel h=server.multi;
        if(!Long.toString(h.revision).equals(rev))return "并行设置已变化，请重新选择。";
        if(!"join".equals(op) && !p.admin)return "只有服主或管理员可以修改并行设置。";
        if("on".equals(op))return h.command(p,new String[]{"on"});
        if("limit".equals(op))return h.command(p,new String[]{"limit",value});
        if(!h.enabled)return "并行模式已关闭。";
        if("open".equals(op)){
            CampaignServer.Launch plan=server.plan(s,"");
            if(plan.error!=null)return plan.error;
            if(!Integer.toString(plan.from==null?-1:plan.from.id).equals(value))return "发射基地已变化，请重新选择。";
        }else if(!"join".equals(op) && !"home".equals(op) && !"off".equals(op))return "无效操作。";
        else if(!h.usable(s))return "目标区块未开放或不可用，请重新选择。";
        return h.command(p,new String[]{op,Parallel.key(s)});
    }
    private String describe(Sector s,CampaignServer.Launch l){
        StringBuilder b=new StringBuilder();
        if(s==server.view()) b.append("[accent]队伍所在区块[]\n");
        if(server.multi.enabled && server.multi.live(s))b.append("[accent]").append(s==server.multi.home()?"主区":"分区")
            .append(" · ").append(server.multi.population(s)).append(" 人 · ").append(server.multi.health(s)).append("[]\n");
        if(server.multi.enabled && server.multi.live(s)) b.append(s.isAttacked()?"[orange]交战中[]":"[green]已建立基地[]");
        else if(Compat.frozen(s)) b.append("[orange]交战中 · 已冻结[]");
        else b.append(s.hasBase()?"[green]":"[lightgray]").append(server.reason(s)).append("[]");
        if(s.hasBase()){
            Room live=server.multi.rooms.get(s);
            int wave=live!=null?live.wave:s==state.getSector()?state.wave:s.info.wave;
            int last=s==state.getSector()?state.rules.winWave:s.info.winWave;
            b.append("\n第 ").append(wave).append(" 波");
            if(last>0) b.append(" / ").append(last);
            if(s.info.destination!=null && s.info.destination!=s)
                b.append("\n运输至 ").append(label(s.info.destination));
            b.append("\n\n[accent]基地库存[]");
            int[] count={0};
            (live==null?s.items():live.displayStock()).each((item,num)->{
                if(num>0){count[0]++;b.append("\n").append(item.localizedName).append("   ").append(num);}
            });
            if(count[0]==0) b.append("\n暂无物资");
        }else if(s.preset!=null && s.preset.techNode!=null && s.preset.locked()){
            for(mindustry.game.Objectives.Objective goal:s.preset.techNode.objectives){
                if(goal instanceof mindustry.game.Objectives.SectorComplete && !goal.complete())
                    b.append("\n需要占领 ").append(((mindustry.game.Objectives.SectorComplete)goal).preset.localizedName);
            }
        }
        if(l.from!=null){
            b.append("\n\n[accent]发射基地[]\n").append(label(l.from)).append("\n\n[accent]库存 / 发射所需[]");
            ItemSeq items=l.from.items();
            l.cost.each((item,num)-> b.append("\n").append(items.get(item)<num?"[orange]":"[white]")
                .append(item.localizedName).append("   ").append(items.get(item)).append(" / ").append(num).append("[]"));
            if(l.error!=null) b.append("\n[orange]发射物资不足[]");
        }
        return b.toString();
    }
}
