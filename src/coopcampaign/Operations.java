package coopcampaign;

import arc.*;
import arc.util.*;
import mindustry.game.EventType.*;
import mindustry.gen.*;
import mindustry.type.*;
import java.util.*;
import static mindustry.Vars.*;

/** Single host authority shared by slash commands, server console and game menus. */
final class Operations{
    final CampaignServer g;
    final Parallel h;
    final History history;
    final Permissions roles;
    final OpsMenu ui;
    final Diagnostics mods;
    final Map<Player,String> channels=new IdentityHashMap<>();
    final Map<Player,Long> recent=new IdentityHashMap<>();
    final Map<Player,Player> direct=new IdentityHashMap<>();
    boolean filtering;
    Operations(CampaignServer game,CommandHandler console){
        g=game;h=g.multi;roles=new Permissions(g);history=new History(g);ui=new OpsMenu(this);mods=new Diagnostics(g);
        for(String name:new String[]{"campops","campprocess","camplife","campbackup","campchat","campmsg","campwho","campmove","camprole","campmods","camplaunch"}){
            console.register(name,"[args...]","MMCPS · "+name,a->Log.info("@",Lang.console(run(null,name,String.join(" ",a)))));
            netServer.clientCommands.<Player>register(name,"[args...]","MMCPS · "+name,(a,p)->{
                if(a.length==0&&name.equals("campprocess")&&Permissions.can(p,"process")){ui.process(p,"");return;}
                if(a.length==0&&name.equals("campops")){ui.home(p,"");return;}
                if(name.equals("camplaunch")&&a.length==1&&a[0].startsWith("select ")&&h.enabled&&Permissions.can(p,"sector")){
                    String[] parts=a[0].split(" ");Sector dest=parts.length==3?sector(parts[1],parts[2]):null;
                    if(dest!=null)ui.sources(p,dest,0);
                    return;
                }
                String result=run(p,name,String.join(" ",a));
                if(!result.isEmpty())Lang.send(p,result);
            });
        }
        Events.on(PlayerLeave.class,e->{channels.remove(e.player);recent.remove(e.player);direct.remove(e.player);});
        netServer.admins.addChatFilter((p,text)->{
            if(filtering||!g.running()&&!g.war.active)return text;
            if(!Permissions.can(p,"chat"))return null;
            if(direct.containsKey(p)){ordinary(p,text,false);return null;}
            String c=channels.getOrDefault(p,"local");
            if(c.equals("local"))return text;
            chat(p,c,null,text,false);return null;
        });
    }
    void ordinary(Player p,String text,boolean filters){
        Player q=direct.remove(p);
        String result=chat(p,q!=null?"pm":channels.getOrDefault(p,"local"),q,text,filters);
        if(!result.isEmpty())Lang.send(p,result);
    }
    void update(){
        long now=Time.millis();
        h.monitor.sample(now);
        if(!g.war.active)history.tick(now);
    }
    Sector sector(String planet,String id){
        Planet pl=CampaignServer.planet(planet);
        return pl==null?null:g.resolve(pl,id);
    }
    Player find(String which){
        Player found=null;
        for(Player p:h.players())if(which.equals("#"+p.id)||p.plainName().equalsIgnoreCase(which)){
            if(found!=null)return null;found=p;
        }
        return found;
    }
    Sector at(Player p){return g.war.active?g.war.at(p):h.sector(p);}
    String place(Player viewer,Player target){
        Sector s=at(target);
        if(g.war.active&&viewer!=null&&!Permissions.can(viewer,"move")&&g.war.side(viewer)!=g.war.side(target))return "敌方";
        return s==null?"大厅":Parallel.key(s);
    }
    String who(Player p){
        StringBuilder b=new StringBuilder("在线玩家 · "+h.count());
        for(Player q:h.players())b.append("\n#").append(q.id).append(" ").append(q.plainName()).append(" · ").append(place(p,q))
            .append(" · ").append(Permissions.role(q));
        return b.toString();
    }
    String move(Player p,Player target,Sector dest){
        if(!Permissions.can(p,"move"))return Permissions.denied;
        if(target==null||!h.present(target)||dest==null)return "未找到玩家或区块。";
        if(p!=null&&target!=p&&(target.admin||Permissions.role(target).equals("owner"))&&!Permissions.role(p).equals("owner"))return Permissions.denied;
        if(g.war.active&&(g.war.side(target)<0||dest.planet!=mindustry.content.Planets.serpulo||!g.war.mayJoin(dest,g.war.side(target))))return "只能进入己方有核心的区块。";
        String result=g.war.active?g.war.travel(target,dest):h.join(target,dest);
        Log.info("Campaign transfer @ -> @ by @",target.plainName(),Parallel.key(dest),p==null?"console":p.plainName());
        Lang.send(target,result);return target.plainName()+" · "+result;
    }
    String chat(Player sender,String channel,Player recipient,String text,boolean applyFilters){
        if(sender!=null&&(!Permissions.can(sender,"chat")||!h.present(sender)))return Permissions.denied;
        if(sender==null&&!channel.equals("global")&&!channel.equals("pm"))return "campchat global <message>";
        if(channel.equals("pm")&&(recipient==null||!h.present(recipient)))return "未找到玩家或区块。";
        if(!Arrays.asList("global","local","team","pm").contains(channel))return "campchat global | local | team [message]";
        if(channel.equals("team")&&g.war.active&&g.war.side(sender)<0)return "请等待分队。";
        if(sender!=null){
            long now=Time.millis();
            if(now-recent.getOrDefault(sender,0L)<350)return "操作过快，请稍后再试。";
            recent.put(sender,now);
            if(applyFilters){
                filtering=true;
                try{text=netServer.admins.filterMessage(sender,text);}finally{filtering=false;}
            }
        }
        if(text==null||text.trim().isEmpty()||text.length()>150)return "";
        String clean=Strings.stripColors(text).replace("[","[[").replace('\n',' ').replace('\r',' ');
        String from=sender==null?"Server":sender.plainName().replace("[","[[");
        if(recipient!=null)from+=" → "+recipient.plainName().replace("[","[[");
        String label=channel.equals("global")?"全服":channel.equals("local")?"本区":channel.equals("team")?"队伍":"私聊";
        int sent=0;
        for(Player q:h.players()){
            if(channel.equals("pm")&&q!=recipient&&q!=sender)continue;
            if(channel.equals("local")&&at(q)!=at(sender))continue;
            if(channel.equals("team")&&(g.war.active?g.war.side(q)!=g.war.side(sender):q.team()!=sender.team()))continue;
            q.sendMessage("[accent]〈"+Lang.text(q,label)+"〉[] "+from+"  "+clean);sent++;
        }
        return sender==null?"Delivered "+sent:"";
    }
    String run(Player p,String name,String raw){
        try{
            String[] a=raw.trim().isEmpty()?new String[0]:raw.trim().split("\\s+");
            if(name.equals("campprocess"))return WorkerControl.run(g,p,a);
            if(name.equals("campmods")){
                if(!Permissions.can(p,"mods"))return Permissions.denied;
                if(raw.equals("accept")){
                    if(!Permissions.role(p).equals("owner"))return Permissions.denied;
                    mods.accept();
                }
                return mods.report();
            }
            if(name.equals("camprole"))return roles.command(p,a);
            if(name.equals("campops"))return "MMCPS · campprocess · campwho · campmove · campchat · campmsg · camprole · camplife · campbackup · campmods · camplaunch · campperf";
            if(!g.running()&&!g.war.active)return "当前没有进行中的战役。";
            if(name.equals("campwho"))return who(p);
            if(name.equals("campmove")&&a.length>=2){
                Player target=find(a[1]);
                if(a[0].equals("recall")&&a.length==2)return move(p,target,p==null?(g.war.active?g.war.first:h.home()):at(p));
                if(a[0].equals("to")&&a.length==4)return move(p,target,sector(a[2],a[3]));
                if(a[0].equals("goto")&&a.length==2&&p!=null&&target!=null)return move(p,p,at(target));
            }
            if(name.equals("campmsg")){
                if(a.length<2)return "campmsg <player> <message>";
                return chat(p,"pm",find(a[0]),raw.trim().split("\\s+",2)[1],true);
            }
            if(name.equals("campchat")){
                if(a.length==0)return "聊天频道 · "+channels.getOrDefault(p,"local")+" · global | local | team";
                if(!Permissions.can(p,"chat"))return Permissions.denied;
                if(a.length==1&&p!=null&&Arrays.asList("local","team","global").contains(a[0])){
                    direct.remove(p);channels.put(p,a[0]);return "聊天频道 · "+a[0];
                }
                if(a.length>=2&&!a[0].equals("pm"))return chat(p,a[0],null,raw.trim().split("\\s+",2)[1],true);
                return "campchat global | local | team [message]";
            }
            if(name.equals("campmove"))return "campmove to <name> <planet> <id> | recall <name> | goto <name>";
            if(g.war.active)return "仅合作战役可用。";
            if(name.equals("camplife"))return Permissions.can(p,"life")?h.life.command(a):Permissions.denied;
            if(name.equals("campbackup"))return Permissions.can(p,"backup")?history.command(p,a):Permissions.denied;
            if(name.equals("camplaunch")){
                if(!Permissions.can(p,"sector"))return Permissions.denied;
                if(a.length<3)return "camplaunch <planet> <from> <to> [core=shard copper=100]";
                Sector from=sector(a[0],a[1]),to=sector(a[0],a[2]);
                if(from==null||to==null||!h.live(from))return "请选择符合原版发射条件的已开放安全基地。";
                return h.open(to,from,String.join(" ",Arrays.copyOfRange(a,3,a.length)));
            }
            return "campops";
        }catch(Exception ex){Log.err(ex);return "操作失败，请检查服务端日志。";}
    }
}
