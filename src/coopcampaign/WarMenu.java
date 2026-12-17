package coopcampaign;

import mindustry.content.TechTree.TechNode;
import mindustry.gen.Player;
import mindustry.type.Sector;
import java.util.*;
import coopcampaign.CampaignMenus.Page;
import static mindustry.content.Planets.serpulo;

/** Every write, including clicks from a stale menu, passes the command's permission and state checks. */
final class WarMenu{
    final War war;
    final CampaignMenus menus;
    WarMenu(War w){war=w;menus=w.game.menus;}
    void forget(Player p){menus.forget(p);}
    void clear(){menus.clear();}
    void show(Player p,String notice){
        Page page=menus.new Page(p);
        if(war.active && war.side(p)>=0){
            page.pair("队伍科技",()->tree(p,0),"己方区块",()->sectors(p,false,0));
            if(!war.siege||war.side(p)==0)page.add("发射核心",()->sectors(p,true,0));
            page.add("核心库存",()->act(p,"stock"));
        }
        if(p.admin){
            if(!war.active){
                page.pair("双队开局",()->confirm(p,"start duel","双队开局"),"原版攻防",()->confirm(p,"start siege","原版攻防"));
                page.add("恢复上局",()->confirm(p,"resume","恢复上局"));
            }else{
                boolean paused=war.paused;
                page.pair(paused?"继续":"暂停",()->act(p,paused?"pause off":"pause on"),"保存",()->act(p,"save"));
                page.add("[orange]保存并停止",()->confirm(p,"stop","停止后玩家将断开连接。"));
            }
            page.add("对战设置",()->settings(p,""));
        }
        page.pair("中文",()->show(p,Lang.change(p,"zh")),"English",()->show(p,Lang.change(p,"en")));
        page.add("自动选择语言",()->show(p,Lang.change(p,"auto")));
        String status=war.status();
        if(war.active&&war.side(p)>=0)status=war.team(war.side(p))+" · "+status;
        if(status.length()>460)status=status.substring(0,455)+"… /war status";
        page.show("赛普罗 PvP",notice+"\n"+status);
    }
    void act(Player p,String cmd){
        String result=war.command(p,cmd);
        if(war.hub.present(p)&&p.con!=null&&p.con.isConnected()){
            if(cmd.startsWith("start ")||cmd.equals("resume")||cmd.startsWith("join "))Lang.send(p,result);
            else show(p,result);
        }
    }
    void confirm(Player p,String cmd,String title){
        Page page=menus.new Page(p);
        page.add("[orange]确认",()->act(p,cmd));page.add("取消并返回",()->show(p,""));
        page.show(title,cmd.startsWith("start")?"将保存合作战役并开启新对战。恢复上局将指向新对战。":"/war "+cmd);
    }
    void settings(Player p,String notice){
        if(!p.admin)return;
        Page page=menus.new Page(p);
        page.pair("初始科技",()->choose(p,"tech",Arrays.asList("starter","all")),"攻防红方科技",()->choose(p,"deftech",Arrays.asList("starter","all")));
        page.pair("交火上限",()->numbers(p,"fronts",1,12),"进攻补给",()->choose(p,"aid",Arrays.asList("0","250","500","1000")));
        page.add("区块上限 · "+war.hub.max,()->numbers(p,"limit",2,war.hub.ceiling));
        page.add("返回",()->show(p,""));
        page.show("对战设置",notice+"\n"+war.command(p,"settings")+"\n初始科技下局生效。进攻补给为后到一方额外的铜和铅。");
    }
    void numbers(Player p,String op,int min,int max){
        List<String> list=new ArrayList<>();for(int i=min;i<=max;i++)list.add(""+i);choose(p,op,list);
    }
    void choose(Player p,String op,List<String> values){
        Page page=menus.new Page(p);
        for(int j=0;j<values.size();j+=2){
            String x=values.get(j);
            Runnable select=()->settings(p,war.command(p,op+" "+x));
            if(j+1==values.size())page.add(x,select);
            else{
                String y=values.get(j+1);
                page.pair(label(x),select,label(y),()->settings(p,war.command(p,op+" "+y)));
            }
        }
        page.add("返回",()->settings(p,""));
        page.show("对战设置 · "+op,war.command(p,"settings"));
    }
    String label(String x){return "starter".equals(x)?"起始科技":"all".equals(x)?"全部解锁":x;}
    void tree(Player p,int pos){
        int side=war.side(p);if(!war.active||side<0)return;
        List<TechNode> targets=new ArrayList<>();
        for(TechNode n:war.nodes.values())if(war.ready(side,n))targets.add(n);
        Page page=menus.new Page(p);
        menus.list(page,targets,pos,n->Lang.en(p)?n.content.name:n.content.localizedName,n->{
            Page detail=menus.new Page(p);
            detail.add("确认投入",()->{Lang.send(p,war.command(p,"research "+n.content.name));tree(p,pos);});
            detail.add("返回",()->tree(p,pos));
            detail.show("队伍科技",war.costInfo(side,n.content.name));
        },k->tree(p,k));
        page.add("返回",()->show(p,""));
        page.show("队伍科技",war.team(side)+" · 可投 "+targets.size());
    }
    void sectors(Player p,boolean launch,int pos){
        int side=war.side(p);
        List<Sector> list=new ArrayList<>();
        for(Sector s:serpulo.sectors)if(launch?war.reachable(war.at(p),s,side):war.owns(s,side))list.add(s);
        Page page=menus.new Page(p);
        menus.list(page,list,pos,CampaignServer::label,s->{
            if(!launch){act(p,"join "+s.id);return;}
            chooseCore(p,s);
        },k->sectors(p,launch,k));
        page.add("返回",()->show(p,""));
        page.show(launch?"发射核心":"己方区块",war.team(side)+" · "+list.size());
    }
    void chooseCore(Player p,Sector s){
        Page page=menus.new Page(p);
        for(String core:new String[]{"shard","foundation","nucleus"}){
            if(war.unlocked(war.side(p),"core-"+core))page.add(core,()->cargo(p,s,core,new LinkedHashMap<>(),0));
        }
        page.add("返回",()->sectors(p,true,0));page.show("发射核心",CampaignServer.label(s));
    }
    void cargo(Player p,Sector s,String core,Map<String,Integer> amounts,int pos){
        Page page=menus.new Page(p);
        List<String> items=new ArrayList<>();
        for(mindustry.type.Item item:mindustry.Vars.content.items())if(Compat.allowed(item,serpulo))items.add(item.name);
        menus.list(page,items,pos,k->k+" "+amounts.getOrDefault(k,0),k->{
            Page q=menus.new Page(p);
            for(int n:new int[]{1,10,50,100,500,1000})q.pair("−"+n,()->adjust(p,s,core,amounts,pos,k,-n),"+"+n,()->adjust(p,s,core,amounts,pos,k,n));
            q.add("返回",()->cargo(p,s,core,amounts,pos));q.show(k,""+amounts.getOrDefault(k,0));
        },k->cargo(p,s,core,amounts,k));
        StringBuilder cmd=new StringBuilder("launch "+s.id+" "+core);
        amounts.forEach((k,n)->cmd.append(" ").append(k).append("=").append(n));
        page.add("发射核心",()->confirm(p,cmd.toString(),CampaignServer.label(s)));
        page.add("返回",()->chooseCore(p,s));
        page.show("携带物资",war.price(core)+"\n"+core+" · "+amounts);
    }
    void adjust(Player p,Sector s,String core,Map<String,Integer> map,int pos,String k,int n){
        int next=Math.max(0,Math.min((int)(War.loadout(core).findCore().itemCapacity*serpulo.launchCapacityMultiplier),map.getOrDefault(k,0)+n));
        if(next==0)map.remove(k);else map.put(k,next);
        cargo(p,s,core,map,pos);
    }
}
