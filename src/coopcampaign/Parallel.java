package coopcampaign;

import arc.*;
import arc.util.*;
import mindustry.content.*;
import mindustry.ctype.UnlockableContent;
import mindustry.game.*;
import mindustry.game.EventType.*;
import mindustry.gen.*;
import mindustry.net.*;
import mindustry.type.*;
import java.util.*;import java.io.IOException;
import static mindustry.Vars.*;
import static coopcampaign.CampaignServer.*;

/** Primary sector owns admission, shared research, permissions, the public socket and saved metadata. */
final class Parallel{
    final CampaignServer game;
    final Recovery recovery=new Recovery(this);
    final Monitor monitor;
    final Lifecycle life;
    final Set<Sector> stopped=new HashSet<>();
    final Map<Sector,Room> rooms=new LinkedHashMap<>();
    final Map<NetConnection,Visit> moved=new IdentityHashMap<>();
    final Map<NetConnection,Long> lastMove=new IdentityHashMap<>();
    private final Set<String> unlocks=new LinkedHashSet<>();
    private static final String limitKey="coop-parallel-limit";
    final int ceiling=Math.max(2,Math.min(12,Integer.getInteger("coop.maxSectors",12)));
    int max=Math.max(2,Math.min(ceiling,Core.settings.getInt(limitKey,Integer.getInteger("coop.maxSectors",4))));
    // The network coordinator stays in its original world. Only arrivals and the "home" alias move.
    private Sector arrival;
    long revision;
    SectorNet router;
    Sector view;
    boolean enabled,saveSoon,inFrame,closing,ratesDirty=true;
    long seq,nextRolling;
    static class Visit{
        final Room room;final long id;
        Visit(Room r,long n){room=r;id=n;}
    }
    Parallel(CampaignServer server,CommandHandler console){
        game=server;monitor=new Monitor(this,console);life=new Lifecycle(this);
        console.register("multi","[action] [target...]","Multi-sector: on, open, home, limit, list, off <planet> <sector>.",a->Log.info("@",Lang.console(command(null,a))));
        netServer.clientCommands.<Player>register("multi","[action] [target...]","并行区块列表；管理员可开启、开放和指定集合区块。",(a,p)->{
            if(game.war.active){game.war.menu.show(p,"");return;}
            if(a.length==0 && game.running()){game.menus.parallel(p);return;}
            Lang.send(p,command(p,a));
        });
        netServer.clientCommands.<Player>register("joinsector","<planet> [sector]","前往管理员已开放的区块。",(a,p)->Lang.send(p,command(p,new String[]{"join",String.join(" ",a)})));
        Events.on(PlayerLeave.class,e->{lastMove.remove(e.player.con);});
        Events.on(PlayerJoin.class,e->{
            if(!enabled || home()==state.getSector() || !usable(home()))return;
            Player p=e.player;
            NetConnection connection=p.con;
            // Wait for the vanilla login handler to finish. World reload confirmations don't fire PlayerJoin.
            Core.app.post(()->{
                if(enabled && game.running() && p.isAdded() && p.con==connection && connection!=null &&
                    connection.isConnected() && !connection.kicked && home()!=state.getSector() && !moved.containsKey(connection)){
                    Lang.send(p,join(p,home()));
                }
            });
        });
        Events.on(UnlockEvent.class,e->{if(enabled)unlocks.add(e.content.name);});
    }
    static String key(Sector s){return s.planet.name+" "+s.id;}
    boolean live(Sector s){return s!=null && (s==state.getSector() || rooms.containsKey(s));}
    int count(){return Groups.player.size()+moved.size();}
    boolean present(Player p){return p!=null && (p.isAdded() || p.con!=null && moved.containsKey(p.con));}
    List<Player> players(){
        List<Player> all=new ArrayList<>();
        for(Player p:Groups.player)all.add(p);
        for(NetConnection c:moved.keySet())if(c.player!=null)all.add(c.player);
        return all;
    }
    Sector home(){return enabled && live(arrival)?arrival:state.getSector();}
    List<Sector> list(){
        List<Sector> result=new ArrayList<>();result.add(home());
        if(home()!=state.getSector())result.add(state.getSector());
        for(Sector s:rooms.keySet())if(s!=home())result.add(s);
        return result;
    }
    int population(Sector s){Room r=rooms.get(s);return r==null?Groups.player.size():r.clients.size();}
    String health(Sector s){
        Room r=rooms.get(s);
        if(r==null)return state.gameOver?"失守":state.isPaused()?"暂停":"运行";
        return r.failed?"故障":r.lost?"失守":r.paused?"暂停":"运行";
    }
    boolean usable(Sector s){
        Room r=rooms.get(s);
        return r==null?s==state.getSector() && !state.gameOver:!r.failed && !r.lost;
    }
    Sector sector(Player p){
        Visit v=p==null?null:moved.get(p.con);
        return v==null?state.getSector():v.room.sector;
    }
    void scope(Sector s,Runnable action){
        Sector previous=view;view=s;
        try{action.run();}finally{view=previous;}
    }
    void forward(NetConnection c,String msg){
        if(!moved.containsKey(c)||c.player==null||!c.hasConnected||c.kicked)return;
        refresh(c);
        scope(sector(c.player),()->netServer.clientCommands.handleMessage(msg,c.player));
    }
    void refresh(NetConnection c){
        if(c.player==null)return;
        boolean now=netServer.admins.isAdmin(c.uuid,c.usid);
        Visit v=moved.get(c);
        if(v!=null && c.player.admin!=now){c.player.admin=now;v.room.queue("admin",v.id,now);v.room.queue("build-access",v.id,Permissions.can(c.player,"build"));}
    }
    String status(){
        if(!enabled)return "并行区块已关闭。管理员输入 multi on 开启。";
        StringBuilder b=new StringBuilder("并行区块 ").append(1+rooms.size()).append("/").append(max).append(" · 在线 ").append(count());
        for(Sector s:list()){
            Room r=rooms.get(s);
            b.append(s==home()?"\n主区 ":"\n").append(key(s)).append(" · ").append(label(s)).append(" · ").append(population(s))
             .append(" 人 · tick ").append((long)(r==null?state.tick:r.tick)).append(" · ").append(health(s));
        }
        for(Sector s:life.sleeping)b.append("\n休眠 ").append(key(s)).append(" · ").append(label(s));
        return b.toString();
    }
    private Sector resolve(String[] t,Player p){
        if(t.length<2)return null;
        if(t[1].equalsIgnoreCase("home"))return t.length==2?home():null;
        Planet world=planet(t[1]);
        if(world==null)return game.resolve(sector(p).planet,t[1]);
        return t.length<3?world.getStartSector():game.resolve(world,t[2]);
    }
    String command(Player p,String[] args){
        if(!game.running())return "请先用 campaign 开启战役。";
        String[] t=String.join(" ",args).trim().split("\\s+");
        String op=t[0].toLowerCase(Locale.ROOT);
        if(op.isEmpty() || op.equals("list") || op.equals("status"))return status();
        if(op.equals("limit") && t.length==1)return "并行区块上限 "+max+"，可设 2 至 "+ceiling+"（含主区）。";
        if(op.equals("home") && t.length==1)return "主区 "+key(home())+" · "+label(home());
        if(op.equals("join")&&!Permissions.can(p,"travel"))return Permissions.denied;
        if(!Permissions.can(p,"sector") && !op.equals("join"))return "只有服主或管理员可以修改并行设置。";
        if(t.length>3 || (op.equals("on") && t.length>1))return help();
        try{
            if(op.equals("limit")){
                int n=t.length==2?Strings.parseInt(t[1],-1):-1;
                if(n<2 || n>ceiling)return "上限须为 2 至 "+ceiling+" 之间的整数，含主区。";
                if(n<rooms.size()+1)return "上限不能低于已加载的区块数。请先集合全员。";
                if(n!=max){
                    Core.settings.put(limitKey,n);Core.settings.forceSave();max=n;revision++;
                }
                return "并行区块上限已设为 "+max+"（含主区）。";
            }
            if(op.equals("on")){
                if(enabled)return status();
                if(state.gameOver || !game.checkpointSafe())return "当前战役不能保存，未开启并行模式。";
                dataDirectory.child("campaign-workers").mkdirs();
                router=new SectorNet(net,this);net=router;enabled=true;ratesDirty=true;arrival=state.getSector();revision++;
                state.rules.tags.put("coop-multi","1");Call.setRules(state.rules);life.start();
                return "并行模式已开启。multi open erekir 或 multi open serpulo 区块名。玩家用 /multi 选择。";
            }
            if(!enabled)return "并行区块未开启。";
            if(op.equals("pause")||op.equals("resume")){
                Sector chosen=resolve(t,p);
                if(chosen==null||!usable(chosen))return "目标区块暂不可用。";
                if(op.equals("pause"))stopped.add(chosen);else stopped.remove(chosen);
                revision++;game.pauseEmpty();
                return key(chosen)+" · "+(stopped.contains(chosen)?"暂停":"继续");
            }
            if(!op.equals("open") && !op.equals("join") && !op.equals("off") && !op.equals("home"))return help();
            if(t.length<2)return op.equals("off")?"请指定集合区块，例如 multi off home 或 multi off erekir 10。":help();
            Sector dest=resolve(t,p);
            if(dest==null || (t.length==3 && planet(t[1])==null))return "找不到目标区块。"+help();
            if(op.equals("open"))return life.sleeping.contains(dest)?life.wake(dest):open(dest);
            if(op.equals("home")){
                if(!usable(dest))return "请先开放目标区块，并确认它尚未失守。";
                if(dest==home())return "该区块已经是主区。";
                arrival=dest;revision++;
                String notice="主区已设为 "+key(dest)+" · "+label(dest)+"。新加入和重连的玩家将抵达这里。";
                announce(notice);
                return notice;
            }
            if(op.equals("join"))return p==null?"玩家在游戏内输入 /multi join 星球 编号。":join(p,dest);
            return merge(dest);
        }catch(Throwable e){Log.err(e);return "操作失败，检查服务端日志。";}
    }
    private String help(){return "multi on | multi open 星球 [区块] | multi list | /multi join 星球 [区块] | multi home 星球 [区块] | multi limit 数量 | multi off 星球 [区块]";}
    String open(Sector dest) throws Exception{return open(dest,null,"");}
    String open(Sector dest,Sector from,String cargo) throws Exception{
        if(live(dest))return "区块已经开放 · "+key(dest);
        if(rooms.size()+1>=max)return "已达并行区块上限 "+max;
        if(state.gameOver)return "主区已失守。";
        if(!enabled||!game.running())return "并行区块未开启。";
        Launch plan=game.plan(dest,cargo,from);
        if(plan.error!=null)return plan.error;
        Room source=rooms.get(plan.from);
        if(source!=null&&(source.failed||source.lost))return "目标区块暂不可用。";
        if(!game.checkpointSafe(Collections.emptyList()))return "保存失败，取消开放。";
        Room room=new Room(game,dest);
        Object previousInfo=Core.settings.get(room.metaKey(),null);
        Saves.SaveSlot previousSlot=dest.save;
        long before=game.saves.commits;
        boolean charged=false,committed=false;
        Object priorSource=source==null?null:Core.settings.get(source.metaKey(),null);
        SectorBatch lock=null;
        try{
            room.start(plan);
            if(source!=null){
                lock=new SectorBatch(Collections.singleton(source));
                if(!source.charge(plan.cost))return "发射库存已变化或基地正遭受进攻。";
                charged=true;
            }else if(plan.from!=null){
                if(!plan.from.items().has(plan.cost))return "发射库存已变化。";
                plan.from.removeItems(plan.cost);charged=true;
                if(plan.from==state.getSector())Compat.prepare(plan.from);
            }
            // Persist the launch fee and new map before publishing unlocks,
            // accepting visitors or starting the simulation.
            if(!game.checkpointSafe(source==null?Collections.singleton(room):Arrays.asList(source,room))){
                if(game.saves.commits!=before){
                    committed=true;room.keep=true;room.close();
                    game.suspend("Pending sector launch transaction");
                    return "请重启以恢复已提交的区块发射。";
                }
                return "保存失败，取消开放。";
            }
            committed=true;
            rooms.put(dest,room);life.sleeping.remove(dest);revision++;ratesDirty=true;
            room.drain(this);
            room.runAsync(state.rules.tags.get("coop-clock-160"),CampaignClock.factor());
            Log.info("Parallel sector started: @ | @",room.name,room.work.getFileName());
            announce("区块已开放 · "+key(dest)+" · "+label(dest)+"，输入 /multi 选择区块。");
            return "已开放 "+key(dest)+" · "+label(dest);
        }finally{
            try{
                if(!committed){
                    if(charged&&source!=null){
                        source.refund(plan.cost);
                        if(priorSource!=null){Core.settings.put(source.metaKey(),priorSource);source.sector.loadInfo();}
                    }else if(charged){
                        plan.from.addItems(plan.cost);
                        if(plan.from==state.getSector())Compat.prepare(plan.from);
                    }
                    if(previousInfo==null)Core.settings.remove(room.metaKey());else Core.settings.put(room.metaKey(),previousInfo);
                    dest.loadInfo();dest.save=previousSlot;
                    room.close();
                }
            }finally{if(lock!=null)lock.close();}
        }
    }
    void broadcast(String text){for(Player p:players())Lang.send(p,text);}
    void announce(String text){
        for(Player p:players())Lang.send(p,"[accent]"+text);
    }
    void removeRoot(Player p){
        Unit u=p.unit();
        if(u!=null && u.spawnedByCore && !u.dead)Call.unitDespawn(u);
        p.clearUnit();p.remove();Call.playerDisconnect(p.id);
    }
    void detach(NetConnection c){
        Visit old=moved.remove(c);
        if(old==null)return;
        old.room.clients.remove(old.id);
        if(old.room.clients.isEmpty()){
            old.room.emptySince=Time.millis();
            life.next=0;
        }
        if(!old.room.failed)try{old.room.call("leave",old.id);}
        catch(RuntimeException ex){old.room.failed=true;Log.err(ex);}
        if(c.player!=null)game.menus.forget(c.player);
        saveSoon=true;
    }
    void reset(Player p){
        boolean admin=p.admin;p.reset();p.admin=admin;
        // A playerDisconnect tombstone on clients remaining in the world blocks reuse of the old ID.
        if(!p.isAdded())p.id=mindustry.entities.EntityGroup.nextId();
        p.con.lastReceivedClientSnapshot=-1;p.con.lastReceivedClientTime=0;
        p.team(state.rules.defaultTeam);
    }
    String join(Player p,Sector dest){
        if(!present(p)||p.con==null||p.con.kicked||!p.con.hasConnected)return "连接尚未就绪。";
        if(!enabled||!life.allowed(dest))return "只能进入管理员已开放的区块。";
        if(dest==sector(p))return "你已在此区块。";
        NetConnection c=p.con;
        if(Time.millis()-lastMove.getOrDefault(c,0L)<1500L)return "正在切换，请稍后再试。";
        // A rejected request must not evict another sector or start a new loader.
        if(life.sleeping.contains(dest)){
            String result=life.wake(dest);if(!live(dest))return result;
        }
        Room room=rooms.get(dest);
        if(room!=null && (room.failed||room.lost) || room==null && state.gameOver)return "目标区块暂不可用。";
        long now=Time.millis();
        lastMove.put(c,now);
        game.menus.forget(p);
        if(moved.containsKey(c))detach(c);else removeRoot(p);
        reset(p);
        try{
            if(room==null){
                Call.worldDataBegin(c);netServer.sendWorldData(p);
            }else{
                room.target=60;room.background=false;room.wasOccupied=true;room.emptySince=now;
                Visit v=new Visit(room,++seq);
                moved.put(c,v);room.clients.put(v.id,c);
                room.call("join",v.id,c.address,c.uuid,c.usid,c.mobile,p.name,p.locale,p.color.rgba(),p.admin,Permissions.can(p,"build"),Lang.language(p));
                Call.worldDataBegin(c);room.drain(this);
            }
            Log.info("Sector transfer @ -> @",p.plainName(),key(dest));
            return "正在前往 "+label(dest);
        }catch(Throwable ex){
            Log.err(ex);detach(c);reset(p);Call.worldDataBegin(c);netServer.sendWorldData(p);
            return "进入失败，已送回主区。";
        }
    }
    String merge(Sector dest){
        if(!live(dest)){
            Launch plan=game.plan(dest,"");if(plan.error!=null)return plan.error;
            if(plan.from!=null && rooms.containsKey(plan.from))return "请选择已经开放的区块，或从主区可直接到达的目标。";
        }
        Room target=rooms.get(dest);
        if(target!=null && (target.lost || target.failed) || dest==state.getSector() && state.gameOver)return "集合区块已失守或故障，请换一个。";
        if(!game.checkpointSafe())return "有区块未能保存，并行模式保持开启。";
        List<Player> returns=new ArrayList<>();
        for(NetConnection c:new ArrayList<>(moved.keySet())){
            refresh(c);detach(c);
            if(!c.isConnected()||c.kicked||c.player==null)continue;
            Player p=c.player;reset(p);returns.add(p);
        }
        closeRooms();
        if(dest!=state.getSector()){
            for(Player p:returns)p.add();
            String result=game.go(dest,"");
            if(!game.running() || state.getSector()!=dest){
                if(game.running())for(Player p:returns)if(p.con.isConnected()){Call.worldDataBegin(p.con);netServer.sendWorldData(p);}
                return "已结束并行，目标加载未完成。"+result;
            }
        }else{
            Call.setRules(state.rules);
            for(Player p:returns){Call.worldDataBegin(p.con);netServer.sendWorldData(p);}
        }
        game.checkpointSafe();
        announce("并行模式已关闭，全员集合 · "+label(dest));
        return "并行模式已关闭 · 集合 "+key(dest);
    }
    void unlock(String name){
        for(TechTree.TechNode n:TechTree.all)if(n.content.name.equals(name)){
            if(!n.content.unlocked())n.content.unlock();
            return;
        }
        Item item=content.item(name);if(item!=null && !item.unlocked())item.unlock();
    }
    void begin(){
        if(!enabled)return;
        inFrame=true;
        for(NetConnection c:moved.keySet())refresh(c);
        for(Room r:rooms.values()){
            r.hidden=r.sector.save;r.sector.save=null;
            if(r.failed)continue;
            for(String n:unlocks)r.queue("unlock",n);
            r.time(stopped.contains(r.sector)?"1,1,admin":state.rules.tags.get("coop-clock-160"),CampaignClock.factor());
            r.observe();
        }
        game.freight.pads.synchronize(ratesDirty);
        ratesDirty=false;
        unlocks.clear();
    }
    void finish(){
        if(!inFrame)return;
        for(Room r:rooms.values()){
            if(r.hidden!=null){r.sector.save=r.hidden;r.hidden=null;}
            r.observe();
        }
        inFrame=false;
    }
    void update(){
        if(!enabled)return;
        for(Room r:new ArrayList<>(rooms.values())){
            if(!enabled || !rooms.containsKey(r.sector))break;
            if(r.failed){recovery.poll(r,false);continue;}
            // Keep a legacy launch private until the source map and ledger can be published together.
            if(r.hasCargo())saveSoon=true;
            r.drain(this);
            if(!enabled)break;
            if(rooms.get(r.sector)!=r)continue;
            if(r.failed){recovery.poll(r,false);continue;}
            if(r.lost){
                for(NetConnection c:new ArrayList<>(r.clients.values())){
                    lastMove.remove(c);
                    if(c.player!=null)join(c.player,state.getSector());
                }
                if(!game.checkpointSafe()){game.suspend("Lost sector save failed: "+r.name);return;}
                ratesDirty=true;stopped.remove(r.sector);rooms.remove(r.sector);r.close();saveSoon=true;revision++;
                if(arrival==r.sector){arrival=state.getSector();announce("原主区不可用，主区已改回 "+key(arrival));}
                announce("并行区块 "+r.name+(r.failed?" 运行异常，保留最近存档。":" 已失守。"));
            }
        }
        life.update(Time.millis());
        if(saveSoon && enabled && game.running()){saveSoon=false;game.checkpointSafe();}
        // Spread automatic recovery points over the interval between full saves.
        long now=Time.millis();
        if(enabled&&now>=nextRolling){
            nextRolling=now+1500;
            for(Room r:rooms.values())if(!r.failed&&!r.paused&&!r.lost&&now-r.lastSnapshot>=30000&&!Compat.legacyPads(r.sector.planet)){
                r.lastSnapshot=now;
                if(!game.saveRoom(r))Log.warn("Sector snapshot deferred @",r.name);
                break;
            }
        }
    }
    void closeRooms(){
        recovery.clear();life.clear();
        enabled=false;arrival=null;revision++;stopped.clear();
        if(router!=null && net==router)net=router.base;
        if(game.running())Compat.refresh(state.getSector());
        router=null;
        if(state.rules!=null)state.rules.tags.put("coop-multi","0");
        for(Room r:rooms.values())r.close();
        rooms.clear();moved.clear();lastMove.clear();unlocks.clear();saveSoon=false;
    }
    void shutdown(){
        if(game.war!=null&&game.war.active){game.war.shutdown();return;}
        if(!enabled||closing)return;
        try{
            if(game.running()){
                if(!game.checkpointSafe())for(Room r:rooms.values())r.keep=true;
            }
            else for(Room r:rooms.values())r.keep=true; // no coordinator world to seal a consistent group
        }finally{closing=true;try{closeRooms();}finally{closing=false;}}
    }
}

