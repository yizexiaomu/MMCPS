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
    final Sector origin,dest,base;
    Sector selected;
    final String core;
    final boolean supply,relief;
    final String raid;
    final Map<String,Integer> amounts=new LinkedHashMap<>();
    String dir="auto",kit="basic",method="launch";
    SortieMenu(WarMenu parent,Player p,Sector target,String core){
        this.parent=parent;this.p=p;w=parent.war;menus=parent.menus;dest=target;origin=w.at(p);this.core=core;
        supply=core==null;
        relief=supply&&w.exp.front(dest,w.side(p));
        raid=relief?w.exp.runs.get(dest).get("id"):null;
        base=relief&&origin==dest?w.exp.source(w.exp.runs.get(dest)):origin;
        selected=base;
    }
    boolean assault(){
        return relief||!supply&&!w.siege&&w.owns(dest,1-w.side(p))&&
            (method.equals("invade")||w.exp.setting("mode").equals("assault"));
    }
    String prefix(Sector s){return s==base?"unit.":"from."+s.id+".";}
    void sources(int pos){
        Page page=menus.new Page(p);
        List<Sector> choices=new ArrayList<>();
        for(Sector s:w.rooms.keySet())if(s!=dest&&w.owns(s,w.side(p))&&!w.rooms.get(s).failed)choices.add(s);
        menus.list(page,choices,pos,s->{
            long sum=0;
            for(Map.Entry<String,Integer> e:amounts.entrySet())if(e.getKey().startsWith(prefix(s)))sum+=e.getValue();
            return CampaignServer.label(s)+" ×"+sum;
        },s->{selected=s;pick(true,0);},n->sources(n));
        page.add("清空部队选择",()->{amounts.keySet().removeIf(k->k.startsWith("unit.")||k.startsWith("from."));show("");});
        page.add("返回",()->show(""));
        page.show("多区联合强攻","请从已加载且有己方核心的区块调兵。");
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
                label(method),()->choice("登陆方式",new String[]{"launch","invade"},x->{
                    method=x;if(x.equals("launch"))amounts.remove("pilots");
                    if(!assault())amounts.keySet().removeIf(k->k.startsWith("from."));
                }));
            text.append("\n").append(w.price(core)).append(" + ").append(Expeditions.kitCost(kit));
            if("invade".equals(method))text.append("\n先遣机每架消耗 100 铜、50 铅。");
        }
        if(relief)page.pair("登陆方向 · "+label(dir),()->choice("登陆方向",new String[]{"auto","north","east","south","west"},x->dir=x),
            "携带部队",()->{selected=base;pick(true,0);});
        else page.pair("携带物资",()->pick(false,0),"携带部队",()->{selected=base;pick(true,0);});
        if(assault()){
            if(w.exp.on("joint"))page.add("多区联合强攻",()->sources(0));
            long sum=amounts.getOrDefault("pilots",0);
            for(Map.Entry<String,Integer> e:amounts.entrySet())if(e.getKey().startsWith("unit.")||e.getKey().startsWith("from."))sum+=e.getValue();
            if(relief&&!w.exp.allowed(dest,w.side(p))){parent.show(p,"目标不可用。");return;}
            int limit=relief?Integer.parseInt(w.exp.runs.get(dest).get("limit")):
                w.exp.assaultLimit(w.exp.limit(War.loadout(core).findCore().size));
            text.append("\n双队强攻每批上限 · ").append(sum).append(" / ").append(limit==0?"不限数量":""+limit);
        }
        if(!supply&&method.equals("invade"))page.add("先遣机",()->amount("pilots",true,0));
        int points=w.exp.budget(dest,w.side(p));
        if(points>0)text.append("\n每批兵力点数 · ").append(AssaultManifest.preview(amounts)).append(" / ").append(points);
        boolean hostile=relief||!supply&&(w.owns(dest,1-w.side(p))||w.siege&&!w.owners.containsKey(dest));
        int warning=hostile?w.exp.optional("warning"):0;
        int travel=Math.max(w.exp.optional("travel"),warning);
        if(travel>0)text.append("\n预计抵达 ").append(travel).append("s");
        if(warning>0)text.append(" · 进攻预警 ").append(warning).append("s");
        if(!supply&&hostile&&w.exp.on("firstcd"))text.append("\n首波增援冷却 · ").append(w.exp.seconds("interval")).append("s");
        int remaining=w.exp.remaining(dest,w.side(p),supply);
        if(remaining>0)text.append("\n冷却剩余 ").append(remaining).append("s");
        text.append("\n").append(amounts);
        StringBuilder cmd=new StringBuilder(supply?"reinforce "+dest.id+(relief?" dir="+dir:""):method+" "+dest.id+" "+core+" dir="+dir+" kit="+kit);
        amounts.forEach((k,n)->cmd.append(" ").append(k).append("=").append(n));
        page.add(supply?"发送增援":"发射核心",()->{
            Page q=menus.new Page(p);
            q.add("[orange]确认",()->{
                if(w.at(p)!=origin)parent.show(p,"出发区块已变化。");
                else if(supply&&(relief!=w.exp.front(dest,w.side(p))||relief&&!raid.equals(w.exp.runs.get(dest).get("id"))))parent.show(p,"目标不可用。");
                else parent.act(p,cmd.toString());
            });
            q.add("取消并返回",()->show(""));
            q.show("确认出发",text+"\n/"+("war "+cmd));
        });
        page.add("返回",()->{if(supply)parent.supply(p,0);else parent.chooseCore(p,dest);});
        page.show(relief?"前线增援":supply?"后方增援":"远征部署",text.toString());
    }
    void pick(boolean units,int pos){
        List<String> ids=new ArrayList<>();
        String prefix=prefix(selected);
        Map<String,Integer> army=units?w.exp.army(p,selected):Collections.emptyMap();
        if(units){
            for(String id:army.keySet())ids.add(prefix+id);
            for(String id:amounts.keySet())if(id.startsWith(prefix)&&!ids.contains(id))ids.add(id);
        }else for(Item it:mindustry.Vars.content.items())if(Compat.allowed(it,serpulo))ids.add(it.name);
        Page page=menus.new Page(p);
        int points=w.exp.budget(dest,w.side(p));
        menus.list(page,ids,pos,id->(units?id.substring(prefix.length())+" ×"+army.getOrDefault(id.substring(prefix.length()),0):id)+" → "+amounts.getOrDefault(id,0)+
            (units&&points>0?" · "+AssaultManifest.cost(id.substring(prefix.length()))+" 点/个":""),
            id->amount(id,units,pos),n->pick(units,n));
        if(units&&assault()&&w.exp.on("joint"))page.add("选择其他区块",()->sources(0));
        page.add("返回",()->show(""));page.show(units?"携带部队 #"+selected.id:"携带物资",ids.isEmpty()?"可调部队不足。":
            (units&&points>0?"每批兵力点数 · "+AssaultManifest.preview(amounts)+" / "+points+"\n":"")+amounts);
    }
    void amount(String key,boolean units,int pos){
        Page page=menus.new Page(p);
        for(int n:units?new int[]{1,2,8,32,100,1000}:new int[]{1,10,50,100,500,1000}){
            page.pair("−"+n,()->adjust(key,units,pos,-n),"+"+n,()->adjust(key,units,pos,n));
        }
        if(units&&!key.equals("pilots"))page.pair("全部出动",()->{
            int n=w.exp.army(p,selected).getOrDefault(key.substring(prefix(selected).length()),0);
            if(n>0)amounts.put(key,n);else amounts.remove(key);
            pick(true,pos);
        },"清零",()->{amounts.remove(key);pick(true,pos);});
        page.add("返回",()->{if(key.equals("pilots"))show("");else pick(units,pos);});
        page.show(label(key),"×"+amounts.getOrDefault(key,0));
    }
    void adjust(String key,boolean units,int pos,int delta){
        int value=(int)Math.min(units?Integer.MAX_VALUE:100000,Math.max(0L,(long)amounts.getOrDefault(key,0)+delta));
        if(value==0)amounts.remove(key);else amounts.put(key,value);
        amount(key,units,pos);
    }
}
