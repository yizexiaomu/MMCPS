package coopcampaign;

import arc.Core;
import arc.util.*;
import mindustry.gen.Player;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import static mindustry.Vars.*;

final class Lang{
    static String id(Player p){
        try{
            byte[] key=(p.uuid()+"\n"+p.con.usid).getBytes(StandardCharsets.UTF_8);
            return Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(key));
        }catch(Exception e){throw new IllegalStateException(e);}
    }
    static void install(CommandHandler h){
        arc.Events.on(mindustry.game.EventType.PlayerConnectionConfirmed.class,e->sync(e.player));
        h.register("camplang","[zh|en]","Console language",a->{
            if(a.length==1&&Arrays.asList("zh","en").contains(a[0])){Core.settings.put("coop-console",a[0]);Core.settings.forceSave();}
            Log.info("camplang @",Core.settings.getString("coop-console","zh"));
        });
        netServer.clientCommands.<Player>register("lang","[zh|en|auto]","中文 / English",(a,p)->send(p,change(p,a.length==0?"":a[0])));
    }
    static String language(Player p){return Core.settings.getString("coop-lang-"+id(p),"auto");}
    static void sync(Player p){
        if(p!=null&&p.con!=null)mindustry.gen.Call.clientPacketReliable(p.con,"coop-language",language(p));
    }
    static String change(Player p,String lang){
        if(!Arrays.asList("zh","en","auto").contains(lang))return "/lang zh | en | auto";
        Core.settings.put("coop-lang-"+id(p),lang);Core.settings.forceSave();sync(p);
        return "中文 / English · "+lang;
    }
    static boolean en(Player p){
        String l=language(p);
        return "en".equals(l)||"auto".equals(l)&&p.locale!=null&&p.locale.toLowerCase(Locale.ROOT).startsWith("en");
    }
    static String text(Player p,String msg){return en(p)?coopclock.Words.en(msg):msg;}
    static String console(String msg){return Strings.stripColors("en".equals(Core.settings.getString("coop-console","zh"))?coopclock.Words.en(msg):msg);}
    static void send(Player p,String msg){if(p!=null&&p.con!=null)p.sendMessage(text(p,msg));}
}
