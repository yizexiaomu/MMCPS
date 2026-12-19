package coopcampaign;

import arc.Core;
import arc.Events;
import arc.util.*;
import arc.struct.StringMap;
import mindustry.content.*;
import mindustry.content.TechTree.TechNode;
import mindustry.ctype.UnlockableContent;
import mindustry.game.*;
import mindustry.game.EventType.*;
import mindustry.gen.*;
import mindustry.net.*;
import mindustry.type.*;
import mindustry.world.*;
import mindustry.world.blocks.environment.Floor;
import mindustry.io.SaveIO;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import static mindustry.Vars.*;

/** The lobby owns membership and research. All PvP worlds (even the first) run in private loaders. */
final class War{
    final CampaignServer game;
    final Parallel hub;
    final Properties data=new Properties();
    final Map<Sector,Room> rooms=new LinkedHashMap<>();
    final Map<Sector,Integer> owners=new LinkedHashMap<>();
    final Map<String,TechNode> nodes=new LinkedHashMap<>();
    final Set<String> presets=new HashSet<>(Arrays.asList(("groundZero frozenForest crateredBattleground biomassFacility taintedWoods ruinousShores facility32m windsweptIslands stainedMountains tarFields frontier fungalPass infestedCanyons atolls sunkenPier mycelialBastion extractionOutpost saltFlats testingGrounds overgrowth impact0078 desolateRift nuclearComplex coastline navalFortress weatheredChannels perilousHarbor littoralShipyard planetaryTerminal").split(" ")));
    final List<Set<String>> tech=Arrays.asList(new LinkedHashSet<>(),new LinkedHashSet<>());
    final Map<NetConnection,Long> moves=new IdentityHashMap<>();
    final Path base=dataDirectory.child("campaign-pvp").file().toPath();
    final WarMenu menu;
    final Expeditions exp=new Expeditions(this);
    GroupSave saves;
    boolean active,siege,paused,closing,reconcile,unresolved;
    int fronts=2,winner=-1;
    long seed,lastSave;
    String epoch;
    Sector first;
    War(CampaignServer game,CommandHandler console){
        this.game=game;hub=game.multi;
        for(TechNode n:TechTree.all){
            TechNode top=n;int remaining=TechTree.all.size;
            while(top.parent!=null&&remaining-->0)top=top.parent;
            if(top!=Planets.serpulo.techTree)continue;
            if(n.content instanceof SectorPreset && !presets.contains(n.content.name))continue;
            nodes.put(n.content.name,n);
        }
        menu=new WarMenu(this);
        console.register("war","[action...]","Serpulo PvP: start duel|siege, resume, status, tech, fronts, save, stop",args->Log.info("@",Lang.console(command(null,String.join(" ",args)))));
        netServer.clientCommands.<Player>register("war","[action...]","Serpulo PvP",(args,p)->{
            String text=String.join(" ",args).trim();
            if(text.equals("tree")&&active&&side(p)>=0){menu.tree(p,0);return;}
            if(text.isEmpty()){menu.show(p,"");return;}
            Lang.send(p,command(p,text));
        });
        Events.on(PlayerConnectionConfirmed.class,e->{
            if(active && !hub.moved.containsKey(e.player.con))Core.app.post(()->{
                if(active&&e.player.isAdded()&&e.player.con!=null&&e.player.con.isConnected()&&!hub.moved.containsKey(e.player.con))admit(e.player);
            });
        });
        Events.on(PlayerLeave.class,e->{moves.remove(e.player.con);menu.forget(e.player);});
    }
    String get(String key,String fallback){return Core.settings.getString("coop-war-"+key,fallback);}
    void put(String k,String v){Core.settings.put("coop-war-"+k,v);Core.settings.forceSave();}
    int limit(){return Math.max(1,Math.min(12,Strings.parseInt(get("fronts","2"),2)));}
    String team(int i){return i==0?"[accent]黄队[]":"[scarlet]红队[]";}
    static final int draw=2;
    String verdict(){return winner==draw?"平局 · 双方核心均已摧毁。":"胜方 "+team(winner);}
    int outcome(){
        int alive=0;for(int m:owners.values())alive|=m;
        if(!siege&&alive==0)return draw;
        if((alive&1)==0)return 1;
        if(siege?mask(SectorPresets.planetaryTerminal.sector)==1:alive==1)return 0;
        return -1;
    }
    void adjudicate(){
        // Asynchronous samples can straddle a mutual kill. Synchronize only a potential
        // end of match, and leave a failed sector's verdict pending until recovery.
        if(outcome()<0||rooms.values().stream().anyMatch(r->r.failed))return;
        try(SectorBatch batch=new SectorBatch(rooms.values())){
            for(Room r:batch.members)owners.put(r.sector,r.refreshMask());
            winner=outcome();
            if(winner>=0){
                paused=true;
                for(Room r:batch.members)r.time("1,1,admin",1f);
            }
        }catch(RuntimeException ex){reconcile=true;Log.err(ex);return;}
        if(winner>=0)hub.announce(verdict());
    }
    String key(Player p){return "member."+Lang.id(p);}
    int side(Player p){return Integer.parseInt(data.getProperty(key(p),"-1"));}
    int mask(Sector s){return owners.getOrDefault(s,0);}
    int fights(){int n=exp.runs.size()+exp.transit.fronts();for(int m:owners.values())if(m==3)n++;return n;}
    boolean mayJoin(Sector s,int i){return owns(s,i)||exp.allowed(s,i);}
    boolean owns(Sector s,int i){return i>=0 && (mask(s)&(1<<i))!=0;}
    Sector at(Player p){Parallel.Visit v=hub.moved.get(p.con);return v==null?null:v.room.sector;}
    String status(){
        if(!active)return "星球对战未开启。war start duel | siege";
        StringBuilder b=new StringBuilder("PvP ").append(siege?"攻防":"双队").append(" · ").append(first.id)
            .append(" · 交火 ").append(fights()).append("/").append(fronts).append(" · ").append(paused?"暂停":"运行");
        if(winner>=0)b.append(" · ").append(verdict());
        for(Sector s:owners.keySet()){
            Room r=rooms.get(s);int m=mask(s);
            b.append("\n#").append(s.id).append(" ").append(exp.runs.containsKey(s)?"先遣作战":m==3?"交火":m==1?team(0):m==2?team(1):"无人占领")
             .append(" · ").append(r==null?"休眠":r.clients.size()+" 人 · tick "+(long)r.tick+(r.failed?" 故障":""));
        }
        return b.toString();
    }
    String command(Player p,String raw){
        try{
            String[] a=raw.trim().split("\\s+");String op=a[0].toLowerCase(Locale.ROOT);
            boolean admin=Permissions.can(p,"war");
            if(op.isEmpty()||op.equals("status"))return status();
            if(op.equals("exp"))return exp.settings(a,admin);
            if(op.equals("points"))return a.length==1?Expeditions.pointTable:
                a.length==2&&content.unit(a[1])!=null?a[1]+" · 兵力点数 "+AssaultManifest.cost(a[1]):"/war points [unit]";
            if(op.equals("flights")&&p==null)return active?exp.transit.report(-1):"星球对战未开启。";
            if(op.equals("price")&&a.length==3&&Arrays.asList("basic","guard","outpost").contains(a[2]))return price(a[1])+" · "+a[2]+" + "+Expeditions.kitCost(a[2]);
            if(op.equals("price")&&a.length<=2)return price(a.length==1?"shard":a[1]);
            if(op.equals("settings"))return "区块上限 "+hub.max+" · 初始科技 "+get("tech","starter")+" · 红方科技 "+get("deftech","starter")+" · 交火上限 "+limit()+" · 进攻补给 "+get("aid","0");
            if(active&&unresolved)return "对战事务无法确认，请检查存档并重启。";
            if(admin){
                if(op.equals("start")&&a.length==2&&(a[1].equals("duel")||a[1].equals("siege")))return start(a[1].equals("siege"),false);
                if(op.equals("resume")&&a.length==1)return start(false,true);
                if((op.equals("tech")||op.equals("deftech"))&&a.length==2&&(a[1].equals("starter")||a[1].equals("all"))){
                    put(op,a[1]);return "下局生效 · "+command(p,"settings");
                }
                if(op.equals("aid")&&a.length==2&&Arrays.asList("0","250","500","1000").contains(a[1])){
                    put(op,a[1]);return command(p,"settings");
                }
                if(op.equals("limit")&&a.length==2){
                    int n=Strings.parseInt(a[1],-1);
                    if(n<2||n>hub.ceiling||n<rooms.size()||n<hub.rooms.size()+1)return "上限不能低于已加载的区块数。";
                    Core.settings.put("coop-parallel-limit",n);Core.settings.forceSave();hub.max=n;hub.revision++;
                    return "区块上限 · "+n;
                }
                if(op.equals("fronts")&&a.length==2){
                    int n=Strings.parseInt(a[1],-1);
                    if(n<1||n>12||active&&n<fights())return "交火上限必须为 1–12，不能小于现有战场数。";
                    fronts=n;put("fronts",a[1]);return command(p,"settings");
                }
                if(active&&op.equals("stop"))return stop();
                if(active&&op.equals("save")){save();return "PvP saved";}
                if(active&&op.equals("pause")&&winner<0){
                    if(a.length>2||a.length==2&&!a[1].equals("on")&&!a[1].equals("off"))return "war pause [on|off]";
                    paused=a.length==1?!paused:a[1].equals("on");return status();
                }
                if(active&&op.equals("inspect")){
                    Sector s=a.length==1?first:game.resolve(Planets.serpulo,a[1]);
                    return rooms.containsKey(s)?String.valueOf(rooms.get(s).call("war-info",0)):"Sector not loaded";
                }
            }
            if(!admin&&Arrays.asList("start","resume","tech","deftech","limit","aid","fronts","save","pause","stop","inspect").contains(op))return "仅管理员可以修改对战设置。";
            if(!active)return "war start duel|siege · war resume · war settings";
            if(p==null)return "war status | inspect [sector] | save | stop | pause | fronts 1-12 | tech starter/all | deftech starter/all | aid 0/250/500/1000";
            int i=side(p);
            if(i<0)return "请等待分队。";
            if(op.equals("join")&&!Permissions.can(p,"travel")||op.equals("research")&&!Permissions.can(p,"research")||
                Arrays.asList("launch","shrink","invade","reinforce").contains(op)&&!Permissions.can(p,"fight"))return Permissions.denied;
            if(op.equals("join")&&a.length==2)return travel(p,game.resolve(Planets.serpulo,a[1]));
            if(op.equals("targets"))return targets(p);
            if(op.equals("army")&&a.length<=2){
                Sector s=a.length==1?at(p):game.resolve(Planets.serpulo,a[1]);
                if(!owns(s,i)||!rooms.containsKey(s))return "请从已加载且有己方核心的区块调兵。";
                return "可调部队 #"+s.id+" "+exp.army(p,s);
            }
            if(op.equals("raids"))return exp.status(i);
            if(op.equals("flights"))return exp.transit.report(i);
            if(op.equals("scout")&&a.length>=2&&a.length<=4)return exp.scout(p,game.resolve(Planets.serpulo,a[1]),a.length>2?a[2]:"shard",a.length>3?a[3]:"basic");
            if(op.equals("tree")||op.equals("available"))return techStatus(p);
            if(op.equals("cost")&&a.length==2)return costInfo(i,a[1]);
            if(op.equals("stock")&&at(p)!=null)return String.valueOf(rooms.get(at(p)).call("war-stock",i));
            if(paused||winner>=0)return "对战暂停或已结束。";
            if(op.equals("shrink"))return exp.shrink(p);
            if(op.equals("research")&&a.length==2)return research(p,a[1]);
            if(Arrays.asList("launch","invade","reinforce").contains(op)&&a.length>=2)return exp.send(p,game.resolve(Planets.serpulo,a[1]),a);
            return "war status | targets | join <sector> | tree | cost <node> | research <node> | launch <sector> [shard|foundation|nucleus] [copper=100 ...]";
        }catch(Exception e){Log.err(e);return "操作失败，请检查服务端日志。";}
    }
    String start(boolean npc,boolean resume)throws Exception{
        if(active||hub.enabled||state.isGame()&&!game.running())return "请先关闭当前并行模式或对战。";
        if(game.running()&&!game.checkpointSafe())return "战役存档失败。";
        epoch="w"+Long.toUnsignedString(System.nanoTime(),36);
        data.clear();owners.clear();exp.reset();for(Set<String> set:tech)set.clear();
        winner=-1;paused=false;reconcile=resume;unresolved=false;fronts=limit();
        String id=resume?get("last",""):UUID.randomUUID().toString();
        if(!id.matches("[0-9a-f-]{36}"))return "没有可恢复的对战。";
        dataDirectory.child("campaign-workers").mkdirs();
        saves=new GroupSave(base.resolve(id));saves.recover();
        if(resume){
            try(InputStream in=Files.newInputStream(saves.dir.resolve("match.properties"))){data.load(in);}
            if(!data.getProperty("version","").equals(mindustry.core.Version.buildString()))return "请用创建对战时的游戏版本恢复。";
            siege=Boolean.parseBoolean(data.getProperty("siege"));seed=Long.parseLong(data.getProperty("seed"));
            first=Planets.serpulo.sectors.get(Integer.parseInt(data.getProperty("first")));
            winner=Integer.parseInt(data.getProperty("winner","-1"));paused=winner>=0||Boolean.parseBoolean(data.getProperty("paused","false"));
            for(String k:data.stringPropertyNames())if(k.startsWith("own."))owners.put(Planets.serpulo.sectors.get(Integer.parseInt(k.substring(4))),Integer.parseInt(data.getProperty(k)));
            for(int i=0;i<2;i++)tech.get(i).addAll(Arrays.asList(data.getProperty("tech."+i).split(",")));
            fronts=Math.max(fronts,fights());
        }else{
            siege=npc;seed=new Random().nextLong();
            first=Planets.serpulo.getStartSector();
            if(!siege){
                ArrayList<Sector> candidates=new ArrayList<>();
                for(Sector s:Planets.serpulo.sectors)if(s.preset==null&&!s.hasEnemyBase()&&s.getSize()>=150)candidates.add(s);
                if(candidates.isEmpty())throw new IllegalStateException("No playable Serpulo sector");
                first=candidates.get(new Random(seed).nextInt(candidates.size()));
            }
            for(int i=0;i<2;i++){
                Set<String> set=tech.get(i);
                for(TechNode n:nodes.values())if(n.content.alwaysUnlocked||n==Planets.serpulo.techTree)set.add(n.content.name);
                set.add("groundZero");set.add("core-shard");set.add("copper");
                if(get(siege&&i==1?"deftech":"tech","starter").equals("all"))set.add("*");
            }
        }
        try{
            if(!resume)open(first,true,0,"shard");
            else{
                exp.restore();fronts=Math.max(fronts,fights());
                if(rooms.isEmpty()){
                    Sector s=owners.keySet().stream().filter(k->mask(k)!=0).findFirst().orElse(first);
                    open(s,s==first,0,"shard");
                }
            }
            save();put("last",id);
            boolean hosted=net.server();
            game.enterWar();
            WorldReloader load=new WorldReloader();load.begin();
            state.rules=new Rules();state.rules.canGameOver=false;state.rules.waves=false;
            state.rules.tags.put("coop-war","lobby");
            state.map=new mindustry.maps.Map(StringMap.of("name","Serpulo PvP"));
            world.loadGenerator(48,48,tiles->{tiles.fill();for(Tile t:tiles)t.setFloor((Floor)Blocks.stone);tiles.get(24,24).setBlock(Blocks.coreShard,Team.sharded);});
            logic.play();active=true;
            if(hosted)load.end();else netServer.openServer();
            if(!net.server())throw new IOException("PvP listen failed");
            hub.router=new SectorNet(net,hub);net=hub.router;
            return "PvP ready "+(siege?"siege":"duel")+" first="+first.id+" "+rooms.values().iterator().next().call("war-info",0);
        }catch(Throwable e){closeWorlds();throw e;}
    }
    Path worldFile(Sector s){return saves.dir.resolve("serpulo-"+s.id+".msav");}
    Room open(Sector s,boolean start,int side,String core)throws Exception{
        return open(s,start,side,core,Collections.emptySet());
    }
    Room open(Sector s,boolean start,int side,String core,Set<Sector> reserved)throws Exception{
        if(rooms.containsKey(s))return rooms.get(s);
        if(owners.containsKey(s)){
            saves.repair(worldFile(s));
            if(!GroupSave.valid(worldFile(s))||ModProfile.missingContent(new arc.files.Fi(worldFile(s).toFile())))
                throw new IOException("Missing battle content or invalid save "+s.id);
        }
        if(rooms.size()>=hub.max){
            Room old=null;
            for(Room r:rooms.values())if(!r.failed&&r.clients.isEmpty()&&r.sector!=s&&!reserved.contains(r.sector)&&!exp.pinned(r.sector)){old=r;break;}
            if(old==null)throw new IOException("All active world slots are occupied");
            save(old);rooms.remove(old.sector);old.close();
        }
        Room r=new Room(game,s);
        try{
            if(owners.containsKey(s)&&!Files.isRegularFile(worldFile(s)))throw new IOException("Missing battle save "+s.id);
            r.battle(worldFile(s),siege,seed,start,side,core,String.join(",",tech.get(0)),String.join(",",tech.get(1)));
            owners.put(s,r.mask);rooms.put(s,r);r.runAsync("1,1,admin",1f);
            return r;
        }catch(Throwable e){r.close();throw e;}
    }
    void admit(Player p){
        if(side(p)<0){
            int[] balance=new int[2];
            for(Player x:hub.players())if(side(x)>=0)balance[side(x)]++;
            int side=balance[0]<=balance[1]?0:1;
            data.setProperty(key(p),""+side);
        }
        int side=side(p);
        Sector s=game.resolve(Planets.serpulo,data.getProperty(key(p)+".sector",""+first.id));
        if(!mayJoin(s,side))for(Sector x:owners.keySet())if(owns(x,side)){s=x;break;}
        Lang.send(p,travel(p,s));
        String shipments=exp.transit.status(side,null);
        if(!shipments.isEmpty())Lang.send(p,shipments.trim());
    }
    String travel(Player p,Sector s){
        int side=side(p);
        if(!mayJoin(s,side))return "只能进入己方有核心的区块。";
        if(at(p)==s)return "你已在此区块。";
        NetConnection c=p.con;
        if(c==null||!hub.present(p)||!c.isConnected())return "连接尚未就绪。";
        if(Time.millis()-moves.getOrDefault(c,0L)<1200)return "正在切换，请稍后再试。";
        try{
            Room r=open(s,false,side,"shard");
            if(r.failed||!mayJoin(s,side))return "目标区块暂不可用。";
            moves.put(c,Time.millis());
            if(hub.moved.containsKey(c))hub.detach(c);else hub.removeRoot(p);
            hub.reset(p);
            Parallel.Visit v=new Parallel.Visit(r,++hub.seq);hub.moved.put(c,v);r.clients.put(v.id,c);
            r.call("join",v.id,c.address,c.uuid,c.usid,c.mobile,p.name,p.locale,p.color.rgba(),p.admin,side,Permissions.can(p,"build"),Lang.language(p));
            Call.worldDataBegin(c);r.drain(hub);
            data.setProperty(key(p)+".sector",""+s.id);
            Log.info("PvP join team=@ sector=@",side,s.id);
            return team(side)+" · "+CampaignServer.label(s)+" · /war";
        }catch(Exception x){
            Log.err(x);
            if(hub.moved.containsKey(c))hub.detach(c);
            if(!p.isAdded()){hub.reset(p);Call.worldDataBegin(c);netServer.sendWorldData(p);}
            return "进入失败，请重试。";
        }
    }
    boolean unlocked(int i,String name){return tech.get(i).contains("*")||tech.get(i).contains(name);}
    boolean allowed(Sector s){return s!=null && s.planet==Planets.serpulo && (s.preset==null||presets.contains(s.preset.name));}
    boolean reachable(Sector from,Sector s,int i){
        if(from==null||!owns(from,i)||!allowed(s)||s==from||owns(s,i)||exp.runs.containsKey(s)||exp.transit.busy(s,i,false)||siege&&i!=0)return false;
        return from.near().contains(s)||s.preset!=null&&unlocked(i,s.preset.name);
    }
    String targets(Player p){
        StringBuilder b=new StringBuilder("可发射区块");
        for(Sector s:Planets.serpulo.sectors)if(reachable(at(p),s,side(p)))b.append(" ").append(s.id);
        return b.toString();
    }
    boolean ready(int i,TechNode n){
        if(n==null||unlocked(i,n.content.name))return false;
        if(n.parent!=null && !unlocked(i,n.parent.content.name))return false;
        if(n.content instanceof SectorPreset)return true;
        for(Objectives.Objective goal:n.objectives){
            if(goal instanceof Objectives.Research&&!unlocked(i,((Objectives.Research)goal).content.name))return false;
            if(goal instanceof Objectives.SectorComplete){
                SectorPreset site=((Objectives.SectorComplete)goal).preset;
                if(!owns(site.sector,i)&&!unlocked(i,site.name))return false;
            }
        }
        return true;
    }
    Map<String,Integer> cost(TechNode n){
        Map<String,Integer> vals=new LinkedHashMap<>();
        if(n.content instanceof SectorPreset){
            int d=Math.max(1,Math.min(10,Math.round(((SectorPreset)n.content).difficulty)));
            vals.put("copper",100+50*d);vals.put("lead",50*d);
            if(d>=4)vals.put("graphite",25*(d-2));
            if(d>=7)vals.put("silicon",30*(d-4));
        }else for(ItemStack stack:n.requirements)if(stack.amount>0)vals.put(stack.item.name,stack.amount);
        return vals;
    }
    String costInfo(int i,String name){
        TechNode n=nodes.get(name);
        if(n==null)return "没有找到当前星球的科技。";
        return n.content.localizedName+" ("+name+") "+(unlocked(i,name)?"已解锁":ready(i,n)?"可投":"前置条件尚未满足。")+" "+remaining(i,n);
    }
    String techStatus(Player p){
        int i=side(p);StringBuilder b=new StringBuilder(team(i)+" · 可投");
        for(TechNode n:nodes.values())if(ready(i,n))b.append(" ").append(n.content.name);
        return b.toString();
    }
    Map<String,Integer> remaining(int i,TechNode n){
        Map<String,Integer> vals=cost(n);
        vals.replaceAll((k,v)->Math.max(0,v-Integer.parseInt(data.getProperty("paid."+i+"."+n.content.name+"."+k,"0"))));
        return vals;
    }
    String research(Player p,String name)throws Exception{
        int i=side(p);Sector s=at(p);TechNode n=nodes.get(name);
        if(!owns(s,i)||!ready(i,n))return costInfo(i,name);
        Room r=rooms.get(s);
        r.hold();
        try{
            r.fence();
            Object query=r.call("war-stock",i);
            if(!(query instanceof Map))return "目标区块暂不可用。";
            Map<String,Integer> stock=(Map<String,Integer>)query;
            Map<String,Integer> needs=remaining(i,n),pay=new LinkedHashMap<>();
            if(n.content instanceof Item && stock.getOrDefault(name,0)==0)return "请先生产该物品。";
            needs.forEach((k,v)->{int take=Math.min(v,stock.getOrDefault(k,0));if(take>0)pay.put(k,take);});
            if(!Boolean.TRUE.equals(r.call("war-pay",i,pay)))return "发射库存已变化。";
            pay.forEach((k,v)->{String field="paid."+i+"."+name+"."+k;data.setProperty(field,""+(Integer.parseInt(data.getProperty(field,"0"))+v));});
            boolean done=remaining(i,n).values().stream().allMatch(x->x==0);
            if(done)tech.get(i).add(name);
            save(r);
            if(done)for(Room world:rooms.values())world.queue("war-tech",i,String.join(",",tech.get(i)));
            return costInfo(i,name);
        }catch(Exception e){abort(r);throw e;}
        finally{r.release();}
    }
    // A failed write is resolved from the last published transaction. Preserve
    // online membership and leave unrelated worlds in memory, including their ticks.
    void abort(Room... affected){
        for(Room r:affected)r.failed=true;
        try{
            saves.recover();
            Properties stable=new Properties();
            try(InputStream in=Files.newInputStream(saves.dir.resolve("match.properties"))){stable.load(in);}
            for(String k:data.stringPropertyNames())if(k.startsWith("member."))stable.setProperty(k,data.getProperty(k));
            data.clear();data.putAll(stable);
            exp.transit.load();
            for(int i=0;i<2;i++){
                tech.get(i).clear();tech.get(i).addAll(Arrays.asList(data.getProperty("tech."+i).split(",")));
                for(Room r:rooms.values())r.queue("war-tech",i,String.join(",",tech.get(i)));
            }
            for(Room r:affected){
                Sector s=r.sector;
                exp.runs.remove(s);
                String own=data.getProperty("own."+s.id);
                if(own==null&&r.clients.isEmpty()){
                    rooms.remove(s);owners.remove(s);r.quarantine();continue;
                }
                if(own==null)throw new IOException("Missing owner transaction for "+s.id);
                owners.put(s,Integer.parseInt(own));
                String prefix="raid."+s.id+".";
                for(String k:data.stringPropertyNames())if(k.startsWith(prefix))
                    exp.runs.computeIfAbsent(s,x->new LinkedHashMap<>()).put(k.substring(prefix.length()),data.getProperty(k));
            }
            reconcile=true;
        }catch(Exception ex){
            // No authority to guess paid amounts while the ledger is unreadable.
            Log.err(ex);unresolved=true;paused=true;
            hub.announce("对战事务无法确认，请检查存档并重启。");
        }
    }
    static Schematic loadout(String core){
        return core.equals("shard")?Loadouts.basicShard:core.equals("foundation")?Loadouts.basicFoundation:core.equals("nucleus")?Loadouts.basicNucleus:null;
    }
    String price(String core){
        Schematic load=loadout(core);
        if(load==null)return "shard | foundation | nucleus";
        Map<String,Integer> materials=new LinkedHashMap<>();
        load.requirements().each((item,n)->{if(n>0)materials.put(item.name,n);});
        return "发射消耗 "+materials+" · cap "+(int)(load.findCore().itemCapacity*Planets.serpulo.launchCapacityMultiplier);
    }
    void save(Room... scope)throws IOException{
        if(unresolved)throw new IOException("Unresolved match transaction");
        List<Room> selected=new ArrayList<>();
        if(scope.length==0){
            for(Room r:rooms.values())if(!r.failed)selected.add(r);
        }else selected.addAll(Arrays.asList(scope));
        Path d=saves.start();
        try{
            try(SectorBatch batch=new SectorBatch(selected)){
                batch.stage(d,true);
                for(Room r:batch.members){
                    if(mask(r.sector)!=r.refreshMask())reconcile=true;
                    owners.put(r.sector,r.mask);
                }
                exp.checkpoint(batch.members);
                data.setProperty("version",mindustry.core.Version.buildString());
                data.setProperty("first",""+first.id);data.setProperty("siege",""+siege);
                data.setProperty("paused",Boolean.toString(paused));
                data.setProperty("winner",""+winner);data.setProperty("seed",""+seed);
                for(int i=0;i<2;i++)data.setProperty("tech."+i,String.join(",",tech.get(i)));
                owners.forEach((k,v)->data.setProperty("own."+k.id,""+v));
                try(OutputStream out=Files.newOutputStream(d.resolve("match.properties"))){data.store(out,"Serpulo PvP");}
            }
            saves.publish(d);
            if(scope.length==0)lastSave=Time.millis();
        }finally{GroupSave.clear(d);}
    }
    void update(){
        if(!active)return;
        if(unresolved){
            for(Room r:rooms.values())r.time("1,1,admin",1f);
            return;
        }
        if(!paused&&winner<0)exp.ticks++;
        boolean changed=reconcile;reconcile=false;
        for(Room r:new ArrayList<>(rooms.values())){
            if(rooms.get(r.sector)!=r)continue;
            for(NetConnection c:r.clients.values())hub.refresh(c);
            r.observe();
            if(r.failed){hub.recovery.poll(r,true);continue;}
            r.drain(hub);
            if(!active)return;
            if(rooms.get(r.sector)!=r)continue;
            if(r.failed){hub.recovery.poll(r,true);continue;}
            if(r.assault!=0&&exp.runs.containsKey(r.sector)&&!rooms.get(exp.source(exp.runs.get(r.sector))).failed){
                try{exp.resolve(r);}catch(Exception e){Log.err(e);continue;}
            }
            r.time(paused?"1,1,admin":"1,0,admin",1f);
            if(mask(r.sector)!=r.mask){owners.put(r.sector,r.mask);changed=true;}
        }
        if(changed&&winner<0){
            adjudicate();
            if(winner<0)for(Player p:new ArrayList<>(hub.players()))if(at(p)!=null&&!mayJoin(at(p),side(p))){moves.remove(p.con);admit(p);}
        }
        if(!paused&&winner<0&&!unresolved)exp.transit.update();
        if(changed||Time.millis()-lastSave>60000)try{save();}catch(Exception e){
            lastSave=Time.millis();
            if(rooms.values().stream().noneMatch(r->r.failed))paused=true;
            Log.err(e);
        }
    }
    String stop()throws IOException{
        boolean failed=rooms.values().stream().anyMatch(r->r.failed);
        save();
        closeWorlds();
        if(net.server())net.closeServer();
        logic.reset();return failed?"PvP saved with isolated sectors. war resume":"PvP saved. war resume";
    }
    void closeWorlds(){
        active=false;closing=true;
        try{
            for(Room r:rooms.values())r.close();
            rooms.clear();moves.clear();hub.closeRooms();menu.clear();
        }finally{closing=false;}
    }
    void shutdown(){
        if(!active||closing)return;
        try{save();}catch(Exception e){Log.err(e);}finally{closeWorlds();}
    }
}
