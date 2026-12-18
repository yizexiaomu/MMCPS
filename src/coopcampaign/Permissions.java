package coopcampaign;

import arc.Core;
import arc.util.*;
import mindustry.gen.Player;
import mindustry.net.NetConnection;
import java.util.*;
import static mindustry.Vars.*;

/** Campaign grants never set the vanilla Player.admin flag. Only the console can grant owner. */
final class Permissions{
    static final List<String> caps=Arrays.asList("travel","build","chat","research","fight","speed","sector","route","save","perf","mods","life","backup","restore","move","war","process");
    static final List<String> builtin=Arrays.asList("owner","admin","builder","player","visitor");
    static final String denied="当前权限组不允许此操作。";
    static final String prefix="coop-ops-role-";
    static final Map<NetConnection,String> keys=new WeakHashMap<>();
    final CampaignServer g;
    Permissions(CampaignServer game){
        g=game;
        netServer.admins.addActionFilter(a->!g.running()&&!g.war.active||a.player==null||pass(((Enum<?>)a.type).name(),can(a.player,"build")));
    }
    static boolean pass(String type,boolean build){
        return build||type.equals("respawn");
    }
    static String key(Player p){return keys.computeIfAbsent(p.con,x->prefix+Lang.id(p));}
    static String role(Player p){
        if(p==null)return "owner";
        if(p.con==null)return "visitor";
        String name=Core.settings.getString(key(p),"player");
        return p.admin&&!name.equals("owner")?"admin":name;
    }
    static String grants(String name){
        switch(name){
            case "owner":case "admin":return String.join(",",caps);
            case "player":return "travel,build,chat,research,fight";
            case "builder":return "travel,build,chat,route,fight";
            case "visitor":return "travel,chat";
            default:return Core.settings.getString("coop-ops-group-"+name,"");
        }
    }
    static boolean can(Player p,String cap){
        if(p==null||p.admin)return true;
        return (","+grants(role(p))+",").contains(","+cap+",");
    }
    static boolean manages(Player p){return p==null||p.admin||role(p).equals("owner")||role(p).equals("admin");}
    static boolean hasRole(String name){return builtin.contains(name)||Core.settings.has("coop-ops-group-"+name);}
    List<String> names(){
        List<String> all=new ArrayList<>(builtin);
        for(String k:Core.settings.keys())if(k.startsWith("coop-ops-group-"))all.add(k.substring("coop-ops-group-".length()));
        return all;
    }
    void update(Player p){
        Parallel.Visit v=g.multi.moved.get(p.con);
        if(v!=null&&!v.room.failed)v.room.call("build-access",v.id,can(p,"build"));
        g.multi.revision++;
    }
    String assign(Player who,Player target,String name){
        if(!manages(who)||!hasRole(name)||target==null||!g.multi.present(target))return denied;
        if(who!=null&&(role(target).equals("owner")||name.equals("owner")||target.admin||
            !role(who).equals("owner")&&(!Arrays.asList("builder","player","visitor").contains(name)||
                !Arrays.asList("builder","player","visitor").contains(role(target)))))return denied;
        if(target.admin&&!name.equals("owner")&&!name.equals("admin"))return "请先在控制台撤销原版管理员权限。";
        Core.settings.put(key(target),name);Core.settings.forceSave();update(target);
        Log.info("Campaign role @ -> @ by @",target.plainName(),name,who==null?"console":who.plainName());
        Lang.send(target,"权限组已更新 · "+name);
        return "权限组已更新 · "+target.plainName()+" → "+name;
    }
    String command(Player who,String[] a){
        if(a.length==0)return "权限组 · "+role(who)+" · "+grants(role(who));
        if(!manages(who))return denied;
        if(a[0].equals("list"))return String.join(", ",names())+"\n"+String.join(",",caps);
        if(a[0].equals("show")&&a.length==2&&hasRole(a[1]))return a[1]+" · "+grants(a[1]);
        if(a[0].equals("set")&&a.length==3)return assign(who,g.ops.find(a[1]),a[2]);
        if(a[0].equals("define")&&a.length==3){
            if(!role(who).equals("owner")||!a[1].matches("[a-z][a-z0-9_-]{0,21}")||builtin.contains(a[1]))return denied;
            Set<String> values=new LinkedHashSet<>(Arrays.asList(a[2].split(",",-1)));
            if(a[2].equals("none"))values.clear();
            if(!caps.containsAll(values))return "可选权限 · "+String.join(",",caps);
            Core.settings.put("coop-ops-group-"+a[1],String.join(",",values));Core.settings.forceSave();
            for(Player p:g.multi.players())if(role(p).equals(a[1]))update(p);
            return "已保存权限组 "+a[1]+" · "+grants(a[1]);
        }
        return "camprole list | show <group> | set <player> <group> | define <group> travel,chat,build";
    }
}
