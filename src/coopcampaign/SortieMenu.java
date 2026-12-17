package coopcampaign;

import coopcampaign.CampaignMenus.Page;
import mindustry.gen.Player;
import mindustry.type.*;
import java.util.*;
import java.util.function.Consumer;
import static mindustry.content.Planets.serpulo;

/** Per-menu draft. All prices and permissions are checked again by the command handler. */
final class SortieMenu{
    final WarMenu parent;
    final War w;
    final Player p;
    final CampaignMenus menus;
    final Sector origin,dest;
    final String core;
    final boolean supply;
    final Map<String,Integer> amounts=new LinkedHashMap<>();
    String dir="auto",kit="basic",method="launch";
    SortieMenu(WarMenu parent,Player p,Sector target,String core){
        this.parent=parent;this.p=p;w=parent.war;menus=parent.menus;dest=target;origin=w.at(p);this.core=core;
        supply=core==null;
    }
    String label(String id){
        switch(id){
            case "auto":return "自动";
            case "north":return "北侧";
            case "east":return "东侧";
            case "south":return "南侧";
            case "west":return "西侧";
            case "basic":return "仅核心";
            case "guard":return "防御阵地";
            case "outpost":return "前哨基地";
            case "pilots":return "先遣机";
            case "launch":return "按服规登陆";
            case "invade":return "强攻";
            default:return id;
        }
    }
    void choice(String title,String[] options,Consumer<String> apply){
        Page page=menus.new Page(p);
        for(String k:options)page.add(label(k),()->{apply.accept(k);show("");});
        page.add("返回",()->show(""));page.show(title,CampaignServer.label(dest));
    }
    void show(String notice){
        Page page=menus.new Page(p);
        StringBuilder text=new StringBuilder(CampaignServer.label(dest)).append("\n").append(notice);
        if(!supply){
            page.pair("登陆方向 · "+label(dir),()->choice("登陆方向",new String[]{"auto","north","east","south","west"},x->dir=x),
                "侦察",()->show(w.command(p,"scout "+dest.id+" "+core+" "+kit)));
            page.pair("预制阵地 · "+label(kit),()->choice("预制阵地",new String[]{"basic","guard","outpost"},x->kit=x),
                label(method),()->choice("登陆方式",new String[]{"launch","invade"},x->{method=x;if(x.equals("launch"))amounts.remove("pilots");}));
            text.append("\n").append(w.price(core)).append(" + ").append(Expeditions.kitCost(kit));
            if("invade".equals(method))text.append("\n先遣机每架消耗 100 铜、50 铅。");
        }
        page.pair("携带物资",()->pick(false,0),"携带部队",()->pick(true,0));
        if(!supply&&method.equals("invade"))page.add("先遣机",()->amount("pilots",true,0));
        text.append("\n").append(amounts);
        StringBuilder cmd=new StringBuilder(supply?"reinforce "+dest.id:method+" "+dest.id+" "+core+" dir="+dir+" kit="+kit);
        amounts.forEach((k,n)->cmd.append(" ").append(k).append("=").append(n));
        page.add(supply?"发送增援":"发射核心",()->{
            Page q=menus.new Page(p);
            q.add("[orange]确认",()->{
                if(w.at(p)!=origin)parent.show(p,"出发区块已变化。");
                else parent.act(p,cmd.toString());
            });
            q.add("取消并返回",()->show(""));
            q.show("确认出发",text+"\n/"+("war "+cmd));
        });
        page.add("返回",()->{if(supply)parent.supply(p,0);else parent.chooseCore(p,dest);});
        page.show(supply?"后方增援":"远征部署",text.toString());
    }
    void pick(boolean units,int pos){
        List<String> ids=new ArrayList<>();
        Map<String,Integer> army=units?w.exp.army(p):Collections.emptyMap();
        if(units){
            for(String id:army.keySet())ids.add("unit."+id);
            for(String id:amounts.keySet())if(id.startsWith("unit.")&&!ids.contains(id))ids.add(id);
        }else for(Item it:mindustry.Vars.content.items())if(Compat.allowed(it,serpulo))ids.add(it.name);
        Page page=menus.new Page(p);
        menus.list(page,ids,pos,id->(units?id.substring(5)+" ×"+army.getOrDefault(id.substring(5),0):id)+" → "+amounts.getOrDefault(id,0),
            id->amount(id,units,pos),n->pick(units,n));
        page.add("返回",()->show(""));page.show(units?"携带部队":"携带物资",ids.isEmpty()?"可调部队不足。":amounts.toString());
    }
    void amount(String key,boolean units,int pos){
        Page page=menus.new Page(p);
        for(int n:units?new int[]{1,2,4,8}:new int[]{1,10,50,100,500,1000}){
            page.pair("−"+n,()->adjust(key,units,pos,-n),"+"+n,()->adjust(key,units,pos,n));
        }
        page.add("返回",()->{if(key.equals("pilots"))show("");else pick(units,pos);});
        page.show(label(key),"×"+amounts.getOrDefault(key,0));
    }
    void adjust(String key,boolean units,int pos,int delta){
        int value=Math.min(units?32:100000,Math.max(0,amounts.getOrDefault(key,0)+delta));
        if(value==0)amounts.remove(key);else amounts.put(key,value);
        amount(key,units,pos);
    }
}
