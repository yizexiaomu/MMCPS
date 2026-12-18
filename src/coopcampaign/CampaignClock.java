package coopcampaign;

import arc.*;
import arc.util.*;
import mindustry.core.Logic;
import mindustry.core.GameState.State;
import mindustry.game.EventType.*;
import mindustry.gen.*;
import java.util.*;
import static coopclock.Speeds.*;
import static mindustry.Vars.*;

/** The host owns the shared rate and manual pause, separately from empty-server auto-pause. */
public final class CampaignClock{
    private static final String policy="coop-time-policy";
    private static final String choices="可选倍率 "+String.join("、",rates)+" · pause 暂停 · resume 继续";
    private static int level=normal;
    private static float scale=1f;
    private static boolean manual;
    private final CampaignServer campaign;
    private final Set<Player> synced=Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<Player,Long> last=new IdentityHashMap<>();

    CampaignClock(CampaignServer campaign, CommandHandler console){
        this.campaign=campaign;
        console.register("speed","[rate]","Campaign speed 1/16 to 16, pause or resume.",a -> Log.info("@",Lang.console(command(null,a))));
        console.register("speedperm","[admin|all]","Who can change speed and pause.",a -> Log.info("@",Lang.console(permissions(a))));
        installPause(console,campaign,a -> {
            if(!a[0].equals("on") && !a[0].equals("off")){Log.info("pause on | off");return;}
            Log.info("@",change(null,a[0].equals("on")?"pause":"resume"));
        });
        netServer.clientCommands.<Player>register("speed","[rate]","全服调速，pause 暂停，resume 继续。",(a,p) -> {
            String result=command(p,a);
            if(!result.isEmpty()) Lang.send(p,result);
        });
        netServer.clientCommands.<Player>register("speedperm","[admin|all]","管理员设置调速和暂停权限。",(a,p) ->
            Lang.send(p,Permissions.manages(p) ? permissions(a) : "仅管理员可以设置调速权限。"));
        netServer.addPacketHandler(channel,(p,request) -> {
            if(!campaign.running() || p==null || p.con==null || !campaign.multi.present(p) || !p.con.hasConnected || request==null || request.length()>8) return;
            if("hello".equals(request)){
                if(synced.add(p)) reply(p);
                return;
            }
            String response=change(p,request);
            if(!response.isEmpty()) Lang.send(p,response);
        });
        Events.on(PlayerConnectionConfirmed.class,e -> {
            if(campaign.running()){
                reply(e.player);
                if(level!=normal || manual) Lang.send(e.player,"[accent]全服速度 "+rate()+"。原版客户端建议使用 1 倍速。[]");
            }
        });
        Events.on(PlayerLeave.class,e -> { synced.remove(e.player);last.remove(e.player); });
        // Runs after vanilla ServerControl processes autoPause and before Logic advances the world.
        Events.run(Trigger.update,() -> { if(manual && campaign.running()) campaign.pauseEmpty(); });
    }
    boolean synced(Player p){return synced.contains(p);}
    boolean paused(){return manual;}
    private String snapshot(){return rates[level]+","+(manual?"1":"0")+","+mode();}
    void attach(){
        state.rules.tags.put(channel,snapshot());
    }
    private void publish(){
        attach();
        Call.clientPacketReliable(channel,snapshot());
    }
    void reset(){level=normal;scale=1f;manual=false;synced.clear();last.clear();}
    private void reply(Player p){ Call.clientPacketReliable(p.con,channel,snapshot()); }
    static String rate(){ return manual ? "已暂停（继续后 "+rates[level]+"×）" : rates[level]+"×"; }
    private String mode(){return Core.settings.getString(policy,"admin");}
    String permissions(String[] args){
        if(args.length==0) return "调速和暂停权限 "+mode()+" · admin 仅管理员，all 全员";
        if(!args[0].equals("admin") && !args[0].equals("all")) return "speedperm admin | all";
        Core.settings.put(policy,args[0]);
        Core.settings.forceSave();
        if(campaign.running()) publish();
        return "调速权限已设为 "+mode()+"（含暂停和继续）";
    }
    String command(Player p,String[] args){
        if(!campaign.running()) return "请先启动战役。";
        if(args.length==0){
            int linked=0;
            for(Player other:campaign.multi.players()) if(synced.contains(other)) linked++;
            return "全服速度 "+rate()+" · 调速权限 "+mode()+" · 同步插件 "+linked+"/"+campaign.multi.count()+"\n"+choices;
        }
        return change(p,args[0]);
    }
    private String change(Player p,String token){
        if(p!=null){
            long now=Time.millis();
            if(now-last.getOrDefault(p,0L)<160L) return "";
            last.put(p,now);
            if(!Permissions.can(p,"speed") && (!"all".equals(mode()) || p.team()!=state.rules.defaultTeam || Permissions.role(p).equals("visitor"))){
                reply(p);
                return "仅管理员可调速或暂停，当前全服速度 "+rate();
            }
        }
        boolean pause="pause".equalsIgnoreCase(token) || "0".equals(token) || "暂停".equals(token);
        boolean resume="resume".equalsIgnoreCase(token) || "继续".equals(token);
        int n=pause || resume ? level : index(token);
        if(n<0) return choices;
        if(state.gameOver || (level==n && manual==pause)){
            if(p!=null) reply(p);
            return "全服速度 "+rate();
        }
        boolean wasPaused=manual;
        manual=pause;
        level=n;
        scale=Float.parseFloat(rates[n]);
        if(wasPaused && !manual) Compat.pause(false);
        campaign.pauseEmpty();
        publish();
        String msg="全服速度 "+rate()+" · "+(p==null ? "控制台" : p.plainName());
        if(!manual && level!=normal && Groups.player.contains(other -> !synced.contains(other)))
            msg+=" · 有玩家未连接同步插件，建议保持 1×。";
        campaign.multi.broadcast("[accent]"+msg);
        if(p!=null){Log.info("@",msg);return "";}
        return msg;
    }
    public static float factor(){
        return manual || level==normal || !state.isCampaign() || !state.rules.tags.containsKey(channel) ? 1f : scale;
    }
    // Delegate non-campaign pause commands to the original handler and retain vanilla auto-pause behavior.
    private static void installPause(CommandHandler h,CampaignServer campaign,arc.func.Cons<String[]> route){
        CommandHandler.Command cmd=h.getCommandList().find(c -> c.text.equals("pause"));
        if(cmd==null) return;
        CommandHandler.CommandRunner<Object> original=Reflect.get(cmd,"runner");
        h.removeCommand(cmd.text);
        h.register(cmd.text,cmd.paramText,cmd.description,(args,context) -> {
            if(campaign.running()) route.get(args); else original.accept(args,context);
        });
    }
    static void install(CampaignServer campaign){
        // Reuse the initialized Logic and its event handlers, only scheduling additional steps in campaign.
        arc.struct.Seq<ApplicationListener> listeners=Core.app.getListeners();
        int i=listeners.indexOf(logic,true);
        if(i<0) throw new IllegalStateException("Expected a stock Logic listener");
        listeners.set(i,new TimedLogic(logic,campaign));
        movement(()->campaign.running()?factor():1f);
    }
    static void movement(arc.func.Floatp current){
        // Keep the stock movement checks. Express the elapsed interval in game time for this packet.
        arc.struct.ObjectMap<Class<?>,arc.func.Cons2<mindustry.net.NetConnection,Object>> handlers=
            Reflect.get(mindustry.net.Net.class,net,"serverListeners");
        arc.func.Cons2<mindustry.net.NetConnection,Object> previous=handlers.get(ClientSnapshotCallPacket.class);
        arc.func.Cons2<mindustry.net.NetConnection,ClientSnapshotCallPacket> deliver=
            (con,packet) -> {if(previous==null) packet.handleServer(con); else previous.get(con,packet);};
        net.handleServer(ClientSnapshotCallPacket.class,(con,packet) -> {
            float rate=current.get();
            if(rate==1f || con.lastReceivedClientTime==0 || packet.snapshotID<con.lastReceivedClientSnapshot){
                deliver.get(con,packet);return;
            }
            long real=con.lastReceivedClientTime,now=Time.millis();
            long adjusted=now-Math.round(Math.max(0L,Math.min(1500L,now-real))*rate);
            con.lastReceivedClientTime=adjusted;
            try{deliver.get(con,packet);}
            finally{if(con.lastReceivedClientTime==adjusted) con.lastReceivedClientTime=real;}
        });
    }
    /** Subdivide fast simulation. Networking and saves still follow real time. */
    static final class TimedLogic implements ApplicationListener{
        final Logic originalLogic;
        final CampaignServer campaign;
        TimedLogic(Logic base,CampaignServer campaign){originalLogic=base;this.campaign=campaign;}
        @Override public void dispose(){originalLogic.dispose();}
        @Override public void update(){
            campaign.multi.begin();
            long started=System.nanoTime();
            try{
                boolean offline=campaign.running()&&campaign.multi.enabled&&!Compat.playing()&&!manual&&!state.gameOver&&
                    campaign.multi.rooms.values().stream().anyMatch(r->!r.failed&&!r.paused);
                simulate();
                if(offline&&!Compat.playing()){
                    float saved=Time.delta;
                    try{Time.delta=saved*factor();universe.update();}finally{Time.delta=saved;}
                }
            }catch(RuntimeException ex){campaign.failedFrame(ex);}finally{
                campaign.multi.finish();
                if(campaign.running()){
                    long now=System.nanoTime();
                    campaign.multi.monitor.primary.frame(now,now-started);
                }
            }
        }
        private void simulate(){
            float speed=campaign.running()?factor():1f;
            if(speed==1f || !Compat.playing() || state.gameOver){originalLogic.update();return;}
            float original=Time.delta;
            int steps=(int)Math.ceil(speed);
            try{
                for(int i=0;i<steps;i++){
                    if(i!=0){
                        if(!Compat.playing() || state.gameOver) break;
                        asyncCore.end();
                        asyncCore.begin();
                    }
                    Time.delta=original*(speed/steps);
                    double tick=state.tick;
                    originalLogic.update();
                    if(Compat.playing()) state.tick=tick+Time.delta;
                }
            }finally{Time.delta=original;}
        }
    }
}
