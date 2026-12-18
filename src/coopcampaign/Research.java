package coopcampaign;

import arc.*;
import arc.util.*;
import mindustry.content.TechTree;
import mindustry.content.TechTree.TechNode;
import mindustry.game.EventType.ResearchEvent;
import mindustry.game.Objectives.*;
import mindustry.gen.*;
import mindustry.type.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import static mindustry.Vars.*;
import static coopcampaign.CampaignServer.*;

/** Authoritative research, including partial contributions and off-sector inventory. */
final class Research{
    private static final String mode = "coop-tech-mode";
    private final CampaignServer server;
    boolean needAuto;
    Research(CampaignServer server){ this.server = server; }
    String policy(){ return Core.settings.getString(mode,"all"); }
    private String key(Player p){
        // Bind per-player overrides to the same client installation and server-specific user ID.
        try{
            String id = p.uuid() + "/" + p.usid();
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(id.getBytes(StandardCharsets.UTF_8));
            return "coop-access-" + Core.settings.getInt("coop-perm-generation",0) + "-" + Base64.getEncoder().encodeToString(hash);
        }catch(java.security.NoSuchAlgorithmException ex){ throw new IllegalStateException(ex); }
    }
    boolean canView(Player p){
        if(p == null || p.admin || Permissions.role(p).equals("owner") || Permissions.role(p).equals("admin")) return true;
        return p.team() == state.rules.defaultTeam && (!policy().equals("admin") || Core.settings.getInt(key(p),0) == 1);
    }
    boolean canSpend(Player p){
        if(p == null) return true;
        if(p.team() != state.rules.defaultTeam || !Permissions.can(p,"research")) return false;
        if(Permissions.role(p).equals("admin")||Permissions.role(p).equals("owner"))return true;
        int override = Core.settings.getInt(key(p),0);
        return override == 1 || override == 0 && policy().equals("all");
    }
    String permissions(String[] a){
        String op = text(a,0).toLowerCase(Locale.ROOT);
        if(op.isEmpty()) return "科研策略 " + policy() + "。all 全员可投，view 全员可查，admin 仅管理员菜单。grant/revoke/reset <名字或 #ID> 可单独设置。clear 清除全部例外。";
        String result;
        if(op.equals("all") || op.equals("view") || op.equals("admin")){
            Core.settings.put(mode,op);
            result = "科研策略已设为 " + op + "，保留单独授权与限制。";
        }else if(op.equals("clear")){
            Core.settings.put("coop-perm-generation",Core.settings.getInt("coop-perm-generation",0)+1);
            result = "已清除所有玩家的单独科研设置。";
        }else if(op.equals("grant") || op.equals("revoke") || op.equals("reset")){
            String target = text(a,1);
            Player match = null;
            for(Player p : server.multi.players()){
                if(target.startsWith("#") ? target.equals("#"+p.id) : Strings.stripColors(p.name).equalsIgnoreCase(target)){
                    if(match != null) return "重名，请使用 #ID。";
                    match = p;
                }
            }
            if(match == null) return "未找到在线玩家。使用完整名字或 /campaign 显示的 #ID。";
            if(match.admin) return "管理员已有科研权限。";
            if(op.equals("reset")) Core.settings.remove(key(match));
            else Core.settings.put(key(match),op.equals("grant") ? 1 : -1);
            result = "科研权限 " + op + " · " + Strings.stripColors(match.name);
            Lang.send(match,"[accent]你的科研权限已更新。[] " + (canSpend(match) ? "可以投入资源。" : "不能投入资源。"));
        }else return "techperm all | view | admin | grant/revoke/reset <名字或 #ID> | clear";
        Core.settings.forceSave();
        return result;
    }
    void discover(){
        if(state.rules.defaultTeam.core() != null)
            state.rules.defaultTeam.items().each((item,count) -> { if(count > 0 && !item.unlocked()) item.unlock(); });
    }
    void auto(){
        // Equivalent to Control.checkAutoUnlocks(), including objective chains.
        boolean changed;
        do{
            changed = false;
            for(TechNode n : TechTree.all){
                if(n.requirements.length == 0 && n.content.locked() && ready(n)){
                    n.content.unlock();
                    changed = true;
                }
            }
        }while(changed);
        needAuto = false;
    }
    TechNode root(){return server.running()?coopclock.PlanetTrees.primary(server.view().planet):null;}
    boolean belongs(TechNode n){
        if(n == null || !server.running()) return false;
        // Some mods give a node itself as a parent. Detect any cyclic chain
        // without changing mod data, inventing a root or granting a free unlock.
        TechNode fast = n;
        while(n.parent != null){
            n = n.parent;
            if(fast != null){
                fast = fast.parent == null ? null : fast.parent.parent;
                if(fast == n) return false;
            }
        }
        return coopclock.PlanetTrees.accepts(server.view().planet,n);
    }
    TechNode find(String key){
        if(!server.running() || key.trim().isEmpty()) return null;
        String q = key.trim();
        for(TechNode n : TechTree.all){
            if((n.content.name.equalsIgnoreCase(q) || n.content.localizedName.equalsIgnoreCase(q) || coopclock.Words.en(n.content.localizedName).equalsIgnoreCase(q)) && belongs(n)) return n;
        }
        return null;
    }
    boolean ready(TechNode n){
        return (n.parent == null || n.parent.content.unlocked()) && !n.objectives.contains(o -> !o.complete());
    }
    String icon(TechNode n){
        return n.content.unlocked() ? "[green]已解锁[]" : !ready(n) ? "[gray]前置[]" : "[accent]可投[]";
    }
    String inspect(String key){
        if(!server.running()) return "未运行战役。";
        if(!key.isEmpty()){
            TechNode n = find(key);
            return n == null ? "没有找到当前星球的科技。" : detail(n);
        }
        StringBuilder b = new StringBuilder("已满足前置条件的科技");
        for(TechNode n : TechTree.all)
            if(belongs(n) && n.content.locked() && ready(n)) b.append("\n").append(n.content.localizedName).append("  ").append(n.content.name);
        return b.toString();
    }
    String detail(TechNode n){
        StringBuilder b = new StringBuilder(n.content.localizedName + " · " + n.content.name + "  " + icon(n));
        if(n.parent != null) b.append("\n上级  ").append(n.parent.content.localizedName).append("  ").append(icon(n.parent));
        if(n.content.locked()){
            for(Objective o : n.objectives){
                if(o.complete()) continue;
                String msg;
                if(o instanceof mindustry.game.Objectives.Research) msg = "研究 " + ((mindustry.game.Objectives.Research)o).content.localizedName;
                else if(o instanceof Produce) msg = "生产 " + ((Produce)o).content.localizedName;
                else if(o instanceof SectorComplete) msg = "占领 " + ((SectorComplete)o).preset.localizedName;
                else if(o instanceof OnSector) msg = "在 " + ((OnSector)o).preset.localizedName + " 建立基地";
                else if(o instanceof OnPlanet) msg = "登陆 " + ((OnPlanet)o).planet.localizedName;
                else msg = o.display();
                b.append("\n[orange]需要").append(msg).append("[]");
            }
            Stock stock = new Stock(server.view().planet);
            for(int i=0;i<n.requirements.length;i++){
                ItemStack req = n.requirements[i];
                b.append("\n").append(req.item.localizedName).append("  ").append(n.finishedRequirements[i].amount)
                    .append("/").append(req.amount).append("   库存 ").append(stock.sum.get(req.item));
            }
        }
        return b.toString();
    }
    String spend(Player p, TechNode n){
        if(!server.running() || state.gameOver) return "当前没有进行中的战役。";
        if(!canSpend(p)) return "[scarlet]你没有科研投入权限。[]";
        if(!belongs(n)) return "没有找到当前星球的科技，请用 /tech 查看。";
        if(n.content.unlocked()) return "已解锁，没有重复扣料。";
        if(!ready(n)) return "前置条件尚未满足。\n" + detail(n);
        List<Room> participants=new ArrayList<>();
        for(Room r:server.multi.rooms.values())if(r.sector.planet==server.view().planet&&!r.failed&&!r.lost&&r.contributes(n))participants.add(r);
        try(SectorBatch batch=new SectorBatch(participants)){
            return invest(p,n,batch.members);
        }catch(RuntimeException ex){Log.err(ex);return "科研事务失败，已取消本次投入。";}
    }
    private String invest(Player p,TechNode n,List<Room> participants){
        Stock stock = new Stock(server.view().planet,participants);
        int[] old=new int[n.finishedRequirements.length];
        for(int i=0;i<old.length;i++)old[i]=n.finishedRequirements[i].amount;
        String unlocked=n.content.name+"-unlocked";
        boolean prior=Core.settings.getBool(unlocked,false),committed=false;
        long generation=server.saves.commits;
        try{
        int used = 0;
        boolean done = true;
        for(int i=0;i<n.requirements.length;i++){
            ItemStack req = n.requirements[i], have = n.finishedRequirements[i];
            int amount = Math.max(0,Math.min(req.amount-have.amount,stock.sum.get(req.item)));
            if(amount > 0){
                stock.take(req.item,amount);
                have.amount += amount;
                used += amount;
            }
            if(have.amount < req.amount) done = false;
        }
        if(!done && used == 0) return "共享库存中没有可投入的材料。";
        n.save();
        if(done)Core.settings.put(unlocked,true);
        if(!server.checkpointSafe(participants)){
            if(server.saves.commits!=generation){
                committed=true;server.suspend("Pending research transaction");
                return "请重启以恢复已提交的科研事务。";
            }
            return "科研事务失败，已取消本次投入。";
        }
        committed=true;
        String who = p == null ? "控制台" : Strings.stripColors(p.name);
        if(done){
            n.content.unlock();
            Events.fire(new ResearchEvent(n.content));
            auto();
            server.multi.broadcast("[green]共享科研完成[]  " + n.content.localizedName + "  ·  " + who);
        }
        Log.info("Research @ | @ | used @ | completed @",who,n.content.name,used,done);
        return (done ? "[green]已解锁 " : "[accent]已部分投入 ") + n.content.localizedName + "[]，本次消耗 " + used +
            " 件。";
        }finally{
            if(!committed){
                Core.settings.put(unlocked,prior);
                for(int i=0;i<old.length;i++)n.finishedRequirements[i].amount=old[i];
                n.save();stock.undo();
            }
        }
    }
    /** Proportional removal across available bases on the active planet. */
    final class Stock{
        final LinkedHashMap<Sector,ItemSeq> sectors = new LinkedHashMap<>();
        final ItemSeq sum = new ItemSeq();
        final Map<Sector,ItemSeq> debits=new LinkedHashMap<>();
        Stock(Planet current){this(current,null);}
        Stock(Planet current,List<Room> selected){
            // Only bases on this planet contribute.
            for(Sector s : current.sectors){
                Room live=server.multi.rooms.get(s);
                if(live!=null&&(live.failed||live.lost||selected!=null&&!selected.contains(live)))continue;
                if(live==null && (!s.hasBase() || Compat.frozen(s))) continue;
                ItemSeq items = live==null?s.items():selected!=null?live.stock():live.displayStock();
                items.checkNegative();
                sectors.put(s,items);
                sum.add(items);
            }
        }
        void undo(){
            debits.forEach((s,items)->{
                Room r=server.multi.rooms.get(s);
                if(r==null)s.addItems(items);
                else if(!r.failed)items.each((item,count)->{
                    if(count>0)try{if((Integer)r.call("credit",item.name,count)!=count)r.failed=true;}
                    catch(RuntimeException e){r.failed=true;Log.err(e);}
                });
            });
        }
        void take(Item item,int amount){
            double part = (double)amount / sum.get(item);
            int left = amount;
            for(Map.Entry<Sector,ItemSeq> entry : sectors.entrySet()){
                if(left == 0) break;
                ItemSeq items = entry.getValue();
                int count = Math.min(left,(int)Math.ceil(part*items.get(item)));
                if(count <= 0) continue;
                Room live=server.multi.rooms.get(entry.getKey());
                if(live==null)entry.getKey().removeItem(item,count);else live.debit(item,count);
                debits.computeIfAbsent(entry.getKey(),k->new ItemSeq()).add(item,count);
                items.remove(item,count);
                left -= count;
            }
            if(left != 0) throw new IllegalStateException("Inconsistent campaign stock");
            sum.remove(item,amount);
        }
    }
}
