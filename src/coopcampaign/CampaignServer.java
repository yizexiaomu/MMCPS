package coopcampaign;

import mindustry.server.ServerControl;

import arc.*;
import arc.assets.AssetManager;
import arc.files.Fi;
import arc.util.*;
import mindustry.content.*;
import mindustry.ctype.UnlockableContent;
import mindustry.core.GameState.State;
import mindustry.game.*;
import mindustry.game.EventType.*;
import mindustry.gen.*;
import mindustry.io.SaveIO;
import mindustry.net.*;
import mindustry.type.*;
import java.util.*;
import static mindustry.Vars.*;

/** Server-side campaign owner. World mutations run on the application thread. */
public final class CampaignServer implements ApplicationListener{
    static final String tag = "coop-tech-160";
    private static final String lastPlanet = "coop-last-planet";
    private final Fi dir = dataDirectory.child("campaign");
    private final Saves slots;
    private final Research research;
    static final List<Planet> planets = new ArrayList<>();
    static void discoverPlanets(){
        planets.clear();planets.add(Planets.serpulo);planets.add(Planets.erekir);
        for(Planet p:content.planets())if(!planets.contains(p)&&p.minfo.mod!=null&&ModProfile.safe(p))planets.add(p);
    }
    static Planet planet(String name){
        for(Planet p : planets) if(name.equalsIgnoreCase(p.name) || name.equals(p.localizedName)) return p;
        Planet alias=null;
        for(Planet p:planets)if(p.minfo.mod!=null&&p.name.endsWith("-"+name)){
            if(alias!=null)return null;
            alias=p;
        }
        return alias;
    }
    final CampaignClock clock;
    private final CampaignAtlas atlas;
    final CampaignMenus menus;
    final Parallel multi;
    final Freight freight;
    final War war;
    final Operations ops;
    final GroupSave saves;
    Sector view(){return multi!=null && multi.view!=null?multi.view:state.getSector();}
    void bindSlot(Sector s){if(s.save==null)s.save=slots.new SaveSlot(file(s));}
    private final Set<Sector> broken = new HashSet<>();
    private Sector active;
    private boolean switching, emptyPause, pendingSave, faulted;
    private long lastSave, lastTick, restartAt, retrySaveAt,lastRootFailure;
    private boolean repairRoot;
    private int rootFailures;
    private int session;

    CampaignServer(ServerControl server){
        // Saves only supplies native SaveSlot identities. Use SaveIO directly since previews require GL.
        if(Core.assets == null) Core.assets = new AssetManager();
        discoverPlanets();
        slots = new Saves();
        dir.mkdirs();
        try{
            saves=new GroupSave(dir.file().toPath());
            if(saves.recover()){
                for(Planet pl:planets)for(Sector s:pl.sectors)s.loadInfo();
                for(TechTree.TechNode node:TechTree.all){
                    if(Core.settings.getBool(node.content.name+"-unlocked",false))node.content.quietUnlock();
                    for(ItemStack paid:node.finishedRequirements)paid.amount=Core.settings.getInt("req-"+node.content.name+"-"+paid.item.name,0);
                }
            }
        }catch(java.io.IOException ex){throw new IllegalStateException("Campaign recovery failed",ex);}
        for(Planet planet : planets){
            for(Sector s : planet.sectors){
                Fi f = file(s);
                try{saves.repair(f.file().toPath());}
                catch(java.io.IOException ex){broken.add(s);Log.err(ex);continue;}
                if(!f.exists() && !SaveIO.backupFileFor(f).exists()){
                    if(Compat.visited(s) && s.info.hasCore) broken.add(s);
                    continue;
                }
                if(!SaveIO.isSaveValid(f.exists() ? f : SaveIO.backupFileFor(f)) || !Core.settings.has(planet.name + "-s-" + s.id + "-info")){
                    broken.add(s);
                    Log.err("Campaign save or sector metadata missing/corrupt. Protected: @", f);
                    continue;
                }
                if(ModProfile.missingContent(f.exists()?f:SaveIO.backupFileFor(f))){broken.add(s);continue;}
                s.save = slots.new SaveSlot(f);
            }
            planet.updateBaseCoverage();
        }
        research = new Research(this);
        menus = new CampaignMenus(this, research);
        atlas = new CampaignAtlas(this,menus);
        clock = new CampaignClock(this,server.handler);
        multi=new Parallel(this,server.handler);
        freight=new Freight(this);
        Lang.install(server.handler);
        war=new War(this,server.handler);
        ops=new Operations(this,server.handler);
        commands(server.handler);
        menus.register(netServer.clientCommands);
        Compat.gameOver(server, this::running, event -> {
            state.gameOver = true;
            checkpointSafe();
            Call.updateGameOver(event.winner);
            multi.broadcast("[scarlet]区块失守。[] 10 秒后返回可用基地，若没有基地则重新着陆起始区块。");
            restartAt = Time.millis() + 10000L;
        });
        Events.on(PlayerJoin.class, e -> {
            if(running()) Lang.send(e.player,"[accent]联机战役 · " + label(multi.home()) + "[]\n/planetmap 星球地图   /multi 并行区块   /tech 共享科技树   /campaign 战况   /speed 全服倍率");
        });
        Events.on(PlayerLeave.class, e -> {
            menus.forget(e.player);
            if(running()) pendingSave = true;
        });
        Events.on(UnlockEvent.class, e -> {
            if(running()){
                Compat.markResearched(e.content);
                research.needAuto = true;
            }
        });
        Events.on(SectorCaptureEvent.class, e -> {
            if(e.sector != active) return;
            int token = session;
            // Attack mode is cleared by Logic after this event returns.
            Core.app.post(() -> {
                if(token != session || !running()) return;
                // v7 SectorComplete reads the cached sector flags even on the active map.
                syncCombatFlags(active);
                research.auto();
                checkpointSafe();
                multi.broadcast("[green]已占领 " + label(active) + "[]，用 /sectors 查看下一站。");
            });
        });
        Events.on(StateChangeEvent.class, e -> {
            if(e.to == State.menu && active != null && !switching){
                if(running()) checkpointSafe();
                multi.shutdown();
                clock.reset();
                detach();
            }
        });
        Log.info("MMCPS | campaign [serpulo|erekir] [sector] | techperm all | speed 1 | campsave");
    }

    boolean hasSync(Player p){return clock.synced(p);}
    boolean running(){ return active != null && state.isGame() && state.getSector() == active && !switching; }
    static String label(Sector s){
        return s.preset == null || !Compat.visible(s.preset)
            || s.preset.localizedName.startsWith("sector-"+s.planet.name+"-")
            ? "#" + s.id : s.preset.localizedName + " #" + s.id;
    }
    static String text(String[] a, int i){ return a.length > i ? a[i] : ""; }
    Fi file(Sector s){ return dir.child(s.planet.name + "-" + s.id + ".msav"); }
    void enterWar(){clock.reset();detach();}
    private void detach(){
        active = null;
        session++;
        restartAt = 0;
        emptyPause = pendingSave = false;
        menus.clear();
    }

    String select(String[] a){
        if(war.active)return "war stop";
        String name = a.length == 0 ? Core.settings.getString(lastPlanet, "serpulo") : a[0];
        Planet planet = planet(name);
        if(planet == null) return "campaign ["+ModProfile.planets()+"] [sector]";
        Sector dest = a.length > 1 ? resolve(planet,a[1]) : planet.getLastSector();
        if(a.length < 2 && !dest.hasBase() && !broken.contains(dest)) dest = home(planet);
        return go(dest,"");
    }
    private void commands(CommandHandler h){
        h.register("campaign", "[planet] [sector]", "Start or resume: serpulo, erekir.", a -> report(select(a)));
        h.register("sector", "<sector> [cargo...]", "Travel by ID or name. Optional cargo: copper=500 lead=200.", a ->
            report(running() ? go(resolve(active.planet,a[0]),text(a,1)) : "请先用 campaign 开服。"));
        h.register("camproute", "[destination] [source]", "View or set a launch-pad route between bases.", a -> report(route(a)));
        h.register("sectors", "List bases, available sectors and locked presets.", a -> {
            if(!running()){ Log.info("Campaign inactive."); return; }
            for(Sector s : active.planet.sectors)
                if(s.preset != null || s.hasBase() || available(s)) Log.info("@  @  @",Lang.console(label(s)),s.preset == null ? "-" : s.preset.name,Lang.console(reason(s)));
        });
        h.register("campstatus", "Show current campaign status.", a -> report(status()));
        h.register("campsave", "Save current campaign and global research.", a -> {
            if(!running()){ Log.err("Campaign inactive."); return; }
            if(checkpointSafe()) Log.info("Campaign saved: @",file(active));
        });
        h.register("techperm", "[policy] [player...]", "all | view | admin | grant/revoke/reset <name or #id>", a -> report(research.permissions(a)));
        h.register("tech", "[node...]", "Inspect a node or list the available research.", a -> report(research.inspect(text(a,0))));
        h.register("research", "<node...>", "Invest campaign resources in a node.", a -> report(research.spend(null,research.find(a[0]))));
        h.register("campdifficulty","<level>","casual | easy | normal | hard | eradication",a->report(difficulty(a[0])));
    }
    String difficulty(String level){
        if(!running())return "Campaign inactive.";
        if(multi.enabled)return "请先关闭并行模式再修改难度。";
        try{
            if(!Compat.difficulty(active.planet,level.toLowerCase(Locale.ROOT)))return "此版本没有原版战役难度选项，使用该版本默认规则。";
            Call.setRules(state.rules);
            return checkpointSafe()?status():"战役存档失败。";
        }catch(IllegalArgumentException e){return "casual | easy | normal | hard | eradication";}
    }
    private void report(String s){ Log.info("@", Lang.console(s)); }
    String route(String[] args){
        if(!running() || state.gameOver) return "当前没有进行中的战役。";
        if(args.length==1 && "status".equals(args[0]))return freight.status()+"\n"+freight.pads.status(view());
        if(args.length>0&&"gather".equals(args[0]))return args.length==2?freight.pads.gather(view(),args[1]):"/camproute gather copper";
        Sector from = args.length < 2 ? view() : resolve(view().planet,args[1]);
        if(from == null || !from.hasBase()) return "发射区块必须是本星球已有的基地。";
        Sector old = from.info.destination;
        if(args.length == 0) return label(from)+" → "+(old == null || old == from ? "停运" : label(old));
        Sector to = "off".equalsIgnoreCase(args[0]) ? from : resolve(from.planet,args[0]);
        if(to == null || !to.hasBase()) return "目的区块必须是本星球已有的基地。";
        Room r=multi.rooms.get(from);
        if(r!=null){
            if(r.failed||r.lost)return "目标区块暂不可用。";
            r.call("route",to.id);
        }
        from.info.destination = to;
        from.saveInfo();
        if(old != null) Compat.refresh(old);
        Compat.refresh(to);
        multi.ratesDirty=true;freight.pads.synchronize(true);
        boolean saved = checkpointSafe(r==null?Collections.emptyList():Collections.singleton(r));
        return label(from)+" → "+(to == from ? "停运" : label(to)) + (saved ? "" : "（未保存）");
    }
    String status(){
        if(multi!=null && multi.enabled && running())return multi.status();
        if(!running()) return "未运行战役。请在控制台输入 campaign。";
        return active.planet.localizedName + " · " + label(active) + " · " + Compat.level(active.planet) +
            "\n第 " + state.wave + " 波" + (state.rules.winWave > 0 ? " / " + state.rules.winWave : "") +
            " · " + reason(active) + " · 基地 " + active.planet.sectors.count(Sector::hasBase) +
            "\n科研策略 " + research.policy() + " · /tech 科技树 · /sectors 区块 · /speed " + CampaignClock.rate();
    }
    Sector resolve(Planet p, String where){
        String id = where.startsWith("#") ? where.substring(1) : where;
        for(Sector s : p.sectors){
            if(id.equals(String.valueOf(s.id)) || s.preset != null && (id.equalsIgnoreCase(s.preset.name) || id.equals(s.preset.localizedName) || id.equalsIgnoreCase(coopclock.Words.en(s.preset.localizedName)))) return s;
        }
        return null;
    }
    private Sector home(Planet planet){
        Sector safe = planet.sectors.find(s -> s.hasBase() && !s.isAttacked());
        if(safe == null) safe = planet.sectors.find(Sector::hasBase);
        return safe == null ? planet.getStartSector() : safe;
    }
    private Sector origin(Sector dest){
        if(dest.hasBase() || dest == dest.planet.getStartSector()) return null;
        Sector current=running()?view():null;
        Sector selected = current!=null && current.planet==dest.planet && current.hasBase()?current:null;
        return candidate(dest,selected);
    }
    // Vanilla consults sector.info for other bases. Give its selector the workers' latest
    // immutable inventory samples, then restore the committed metadata even on an error.
    private Sector candidate(Sector dest,Sector selected){
        if(dest.allowLaunchLoadout()||dest.preset==null||multi.rooms.isEmpty())return Compat.origin(dest,selected);
        Map<Sector,ItemSeq> previous=new LinkedHashMap<>();
        try{
            for(Room r:multi.rooms.values())if(r.sector.planet==dest.planet&&!r.failed&&!r.lost){
                previous.put(r.sector,r.sector.info.items);r.sector.info.items=r.displayStock();
            }
            return Compat.origin(dest,selected);
        }finally{previous.forEach((s,items)->s.info.items=items);}
    }
    private String blocked(Sector s){
        if(s == null) return "找不到区块，请用 sectors 查看编号。";
        if(broken.contains(s)) return "区块文件或元数据异常，已保护原存档，请恢复完整 config 备份。";
        if(s.hasBase())return null;
        if(s==s.planet.getStartSector()){
            if(s.planet!=Planets.serpulo&&s.planet!=Planets.erekir){
                if(s.planet.techNode!=null&&s.planet.locked() ||
                   s.preset!=null&&s.preset.techNode!=null&&Compat.requiresUnlock(s.preset)&&s.preset.locked())
                    return "请先在科技树解锁该区块";
            }
            return null;
        }
        if(Compat.shielded(s)) return "尚有防护区块未占领";
        if(s.preset != null && Compat.requiresUnlock(s.preset)){
            if(s.preset.locked() && s.preset.techNode != null){
                return "请先在科技树解锁该区块";
            }
        }else if(!s.planet.generator.allowLanding(s)) return "尚不满足相邻基地的发射要求";
        if(origin(s) == null) return "暂无可发射的安全基地或物资不足";
        return null;
    }
    boolean available(Sector s){ return blocked(s) == null; }
    String reason(Sector s){
        if(s.hasBase()) return s.isAttacked() ? (s.isBeingPlayed() && state.rules.attackMode ? "进攻中" : "防守中") : "已占领";
        String why = blocked(s);
        return why == null ? "可着陆" : why;
    }
    static class Launch{
        Sector from;
        Schematic schematic;
        ItemSeq cargo = new ItemSeq(), cost = new ItemSeq();
        String error;
    }
    ItemSeq stock(Sector source){
        Room r=multi.rooms.get(source);
        return r==null?source.items():r.displayStock();
    }
    Launch plan(Sector dest,String cargo){return plan(dest,cargo,null);}
    Launch plan(Sector dest, String cargo,Sector requested){
        Launch l = new Launch();
        l.error = blocked(dest);
        if(l.error != null) return l;
        l.from = origin(dest);
        if(requested!=null){
            if(l.from==null||requested==dest||!multi.usable(requested)||dest.planet!=requested.planet||
                !requested.hasBase()||requested.isAttacked()||candidate(dest,requested)!=requested){
                l.error="请选择符合原版发射条件的已开放安全基地。";return l;
            }
            l.from=requested;
        }
        if(l.from == null){
            if(!cargo.isEmpty()) l.error = "返回已有基地或起始区块时不能携带发射物资。";
            return l;
        }
        l.schematic = dest.planet.generator.defaultLoadout;
        if(l.schematic==null){l.error="该星球没有默认核心蓝图。";return l;}
        if(cargo.startsWith("core=")){
            String[] parts = cargo.split("\\s+",2);
            if(!dest.allowLaunchSchematics() || dest.planet != Planets.serpulo){
                l.error = "该区块不允许选择核心。"; return l;
            }
            if(parts[0].equals("core=foundation")) l.schematic = Loadouts.basicFoundation;
            else if(parts[0].equals("core=nucleus")) l.schematic = Loadouts.basicNucleus;
            else if(!parts[0].equals("core=shard")){ l.error = "核心可选 shard、foundation 或 nucleus。"; return l; }
            int best = l.from.isBeingPlayed() ? state.rules.defaultTeam.cores().max(c -> c.block.size).block.size : l.from.info.bestCoreType.size;
            if(l.schematic.findCore().locked() || l.schematic.findCore().size > best){
                l.error = "所选核心尚未解锁，或大于发射基地已有的核心。"; return l;
            }
            cargo = parts.length > 1 ? parts[1] : "";
        }
        l.cost = l.schematic.requirements();
        if(!dest.allowLaunchLoadout()){
            if(!cargo.isEmpty()){ l.error = "该区块使用固定物资。"; return l; }
            if(dest.preset != null) for(ItemStack stack : dest.preset.generator.map.rules().loadout)
                if(Compat.allowed(stack.item,dest.planet)) l.cargo.add(stack);
        }else if(!cargo.isEmpty()){
            int cap = (int)(l.schematic.findCore().itemCapacity * dest.planet.launchCapacityMultiplier);
            for(String pair : cargo.trim().split("\\s+")){
                String[] split = pair.split("=", -1);
                Item i = split.length == 2 ? content.item(split[0]) : null;
                int n = split.length == 2 ? Strings.parseInt(split[1], -1) : -1;
                if(i == null || n < 1 || n > cap || !Compat.allowed(i,dest.planet) || !i.unlocked() || l.cargo.has(i)){
                    l.error = "物资格式或数量无效。示例 copper=200 lead=100，每种最多 " + cap;
                    return l;
                }
                l.cargo.set(i,n);
            }
        }
        l.cost.add(l.cargo);
        ItemSeq stock = stock(l.from);
        if(!stock.has(l.cost)){
            StringBuilder b = new StringBuilder(label(l.from) + " 发射物资不足");
            l.cost.each((i,n) -> { if(stock.get(i) < n) b.append("\n").append(i.localizedName).append(" ").append(stock.get(i)).append("/").append(n); });
            l.error = b.toString();
        }
        return l;
    }

    String go(Sector dest, String cargo){
        if(faulted)return "Restart the server to recover the last complete checkpoint.";
        if(multi.enabled)return "并行模式已开启。用 multi open 开放区块，或 multi off 星球 区块 指定集合地点。";
        if(switching || state.isGame() && !running()) return "请先用 stop 关闭当前非战役地图。";
        if(running() && active == dest && !state.gameOver) return status();
        Launch l = plan(dest,cargo);
        if(l.error != null) return l.error;
        Sector previous = running() && !state.gameOver ? active : null;
        boolean resume = dest.hasBase();
        if(running() && !checkpointSafe()) return "当前区块存档失败，已取消切换。";
        boolean hosted = net.server();
        WorldReloader reload = new WorldReloader();
        switching = true;
        detach();
        boolean charged = false;
        try{
            universe.clearLoadoutInfo();
            if(l.from != null){
                universe.updateLoadout(l.schematic.findCore(),l.schematic);
                universe.updateLaunchResources(l.cargo);
                Events.fire(new SectorLaunchLoadoutEvent(dest,l.from,l.schematic));
                l.from.removeItems(l.cost);
                charged = true;
                if(l.from == previous) Compat.prepare(previous);
            }
            reload.begin();
            if(resume){
                restore(dest);
            }else{
                Landing.generate(dest,file(dest));
                state.rules.sector = dest;
                dest.info.origin = l.from == null ? dest : l.from;
                dest.info.destination = dest.info.origin;
                Compat.attempt(dest);
                logic.play();
                if(state.rules.defaultTeam.core() == null) throw new IllegalStateException("No campaign core");
                if(dest.preset != null) dest.preset.quietUnlock();
                dest.planet.unlockedOnLand.each(c -> c.unlock());
                Events.fire(new SectorLaunchEvent(dest));
                Events.fire(Trigger.newGame);
            }
            activate(dest);
            checkpoint();
            charged = false;
        }catch(Throwable ex){
            Log.err(ex);
            switching = true;
            detach();
            if(charged) l.from.addItems(l.cost);
            if(previous != null){
                try{
                    restore(previous);
                    activate(previous);
                    reload.end();
                    return "切换失败，已返回上一存档，请查看控制台。";
                }catch(Throwable recovery){ Log.err(recovery); }
            }
            logic.reset();
            switching = false;
            clock.reset();
            if(hosted) net.closeServer();
            return "战役加载失败，已停止托管以保护存档。请查看日志。";
        }
        if(hosted) reload.end(); else netServer.openServer();
        if(!running() || !net.server()) return "未能启动监听，请检查端口。";
        return "战役就绪 · " + status();
    }
    private void restore(Sector dest){
        Fi path = file(dest);
        Compat.restore(path.exists() ? path : SaveIO.backupFileFor(path),dest);
        if(state.rules.defaultTeam.core() == null) throw new IllegalStateException("Save has no campaign core");
        state.rules.sector = dest;
        state.rules.cloudColor = dest.planet.landCloudColor;
        Compat.pause(false);
    }
    private void activate(Sector dest){
        active = dest;
        for(String old:new String[]{"coop-tech-157","coop-atlas-157","coop-time-157","coop-clock-157"})
            state.rules.tags.remove(old);
        state.rules.tags.put(tag,"1");
        state.rules.tags.put(PadNetwork.channel,Compat.legacyPads(dest.planet)?"legacy":"1");
        state.rules.tags.put("coop-multi","0");
        clock.attach();
        atlas.attach(session);
        Compat.setPlanet(dest.planet);
        if(dest.save == null) dest.save = slots.new SaveSlot(file(dest));
        dest.info.hasCore = true;
        dest.planet.setLastSector(dest);
        Core.settings.put(lastPlanet,dest.planet.name);
        switching = false;
        state.rules.researched.clear();
        TechTree.all.each(n -> { if(n.content.unlocked()) Compat.markResearched(n.content); });
        syncCombatFlags(dest);
        research.discover();
        research.auto();
        lastTick = Time.millis();
        Compat.refresh(dest);
        pauseEmpty();
    }
    private void syncCombatFlags(Sector s){
        s.info.waves = state.rules.waves;
        s.info.attack = state.rules.attackMode;
    }
    private void checkpoint() throws java.io.IOException{ checkpoint(null); }
    private void checkpoint(Collection<Room> requested) throws java.io.IOException{
        if(multi.inFrame){
            pendingSave=true;
            if(requested!=null)throw new java.io.IOException("Transaction during world step");
            return;
        }
        Compat.saveStats(active.planet);
        boolean all=requested==null;
        // A local transaction only stages the requested maps. Pending legacy launches
        // share a ledger, so their publishers and recipients join the same commit.
        LinkedHashSet<Room> selected=new LinkedHashSet<>(all?multi.rooms.values():requested);
        for(Room r:multi.rooms.values())if(r.hasCargo()||freight.involved(r.sector))selected.add(r);
        for(Room r:multi.rooms.values())if(r.failed)freight.rollback(r.sector);
        if(!all)for(Room r:requested)if(r.failed)throw new java.io.IOException("Sector offline "+r.name);
        selected.removeIf(r->r.failed);
        java.nio.file.Path stage=saves.start();
        try{
            try(SectorBatch batch=new SectorBatch(selected)){
                for(Room r:selected)r.collect(freight);
                freight.update(true);
                batch.stage(stage,false);
            }
            SaveIO.save(new Fi(stage.resolve(file(active).name()).toFile()));
            saves.metadata(stage);
            saves.publish(stage);
            freight.committed(selected);
        }finally{GroupSave.clear(stage);}
        if(!all)return;
        Core.settings.forceSave();
        lastSave = Time.millis();
        retrySaveAt = 0;
        pendingSave = false;
    }
    // A stand-alone save does not rewrite the primary world or unrelated sectors.
    // Legacy shipment participants must publish their inventory and ledger together.
    boolean saveRoom(Room r){
        if(!running()||multi.rooms.get(r.sector)!=r||r.failed||multi.inFrame)return false;
        if(freight.involved(r.sector))
            return checkpointSafe(Collections.singleton(r));
        try{
            java.nio.file.Path stage=saves.start();
            try{
                try(SectorBatch batch=new SectorBatch(Collections.singleton(r))){
                    if(r.hasCargo())return checkpointSafe(Collections.singleton(r));
                    batch.stage(stage,false);saves.metadata(stage,r.metaKey());
                }
                saves.publish(stage);
                return true;
            }finally{GroupSave.clear(stage);}
        }catch(Exception e){Log.err(e);return false;}
    }
    boolean checkpointSafe(){return checkpointSafe(null);}
    boolean checkpointSafe(Collection<Room> subset){
        if(!running()) return false;
        try{ checkpoint(subset); return true; }
        catch(Throwable t){
            retrySaveAt = Time.millis() + 10000;
            pendingSave = true;
            Log.err(t);
            multi.broadcast("[scarlet]战役存档失败，请通知服主检查磁盘和日志。");
            return false;
        }
    }
    void pauseEmpty(){
        if(clock.paused()||multi.stopped.contains(state.getSector())){
            if(!state.gameOver && Compat.playing()){emptyPause=true;Compat.pause(true);}
            return;
        }
        if(Groups.player.isEmpty() && !multi.life.rootRuns() && Compat.playing() && !state.gameOver){
            emptyPause = true;
            Compat.pause(true);
        }else if((emptyPause && !Groups.player.isEmpty()) || multi.life.rootRuns()&&!Compat.playing()){
            emptyPause = false;
            if(!state.gameOver) Compat.pause(false);
        }
    }
    // Never publish a new source balance against an unconfirmed delivery or a failed destination.
    void suspend(String reason){
        faulted=true;
        Log.err("@. Hosting stopped. Restart to recover the last complete checkpoint.",reason);
        for(Room r:multi.rooms.values())r.keep=true;
        detach();clock.reset();multi.closeRooms();
        if(net.server())net.closeServer();
        logic.reset();
    }
    // Restore after AsyncCore.end(), outside the interrupted world update.
    void failedFrame(RuntimeException error){
        if(!running())throw error;
        Log.err("Primary campaign tick failed",error);
        repairRoot=true;
    }
    void reloadPrimary(){rootFailures=0;repairPrimary();}
    private void repairPrimary(){
        repairRoot=false;
        long now=Time.millis();
        if(now-lastRootFailure>60000)rootFailures=0;
        lastRootFailure=now;
        if(++rootFailures>3){suspend("Repeated primary sector failures");return;}
        Sector sector=active;
        try{
            saves.recover();
            saves.repair(file(sector).file().toPath());
            if(!GroupSave.valid(file(sector).file().toPath()))throw new java.io.IOException("No primary checkpoint");
            switching=true;
            WorldReloader reload=new WorldReloader();
            freight.rollback(sector);
            reload.begin();sector.loadInfo();restore(sector);
            switching=false;emptyPause=false;restartAt=0;
            clock.attach();atlas.attach(session);
            state.rules.tags.put("coop-multi",multi.enabled?"1":"0");
            state.rules.researched.clear();
            TechTree.all.each(n->{if(n.content.unlocked())Compat.markResearched(n.content);});
            multi.ratesDirty=true;multi.revision++;
            multi.recovery.restarts.merge(sector,1,Integer::sum);
            reload.end();pauseEmpty();
            multi.announce("区块已恢复 "+Parallel.key(sector));
            Log.info("Primary sector recovered @",Parallel.key(sector));
        }catch(Exception e){switching=false;Log.err(e);suspend("Primary recovery failed");}
    }
    @Override public void update(){
        if(repairRoot){repairPrimary();return;}
        if(war.active||running())ops.update();
        if(war.active){war.update();return;}
        if(!running()) return;
        multi.update();
        if(!running())return;
        try{freight.update(false);}catch(RuntimeException e){Log.err(e);suspend("Unconfirmed shipment");return;}
        long now = Time.millis();
        if(restartAt > 0 && now >= restartAt){
            restartAt = 0;
            if(multi.enabled){
                Sector safe=null;
                for(Room r:multi.rooms.values())if(!r.failed&&!r.lost){safe=r.sector;break;}
                if(safe!=null){report(multi.merge(safe));return;}
                multi.shutdown();
            }
            report(go(home(active.planet),""));
            return;
        }
        pauseEmpty();
        if(Compat.playing() && !state.gameOver){
            Compat.played(active.planet,Math.min(Math.max(0,now-lastTick),2000));
            research.discover();
        }
        lastTick = now;
        if(research.needAuto && !state.gameOver) research.auto();
        if(now >= retrySaveAt && (pendingSave || (Compat.playing() || !multi.moved.isEmpty() || multi.rooms.values().stream().anyMatch(r->r.background)) && now-lastSave >= 60000)) checkpointSafe();
    }
    @Override public void dispose(){
        war.shutdown();
        if(multi.enabled)multi.shutdown();else if(running())checkpointSafe();
    }
}


