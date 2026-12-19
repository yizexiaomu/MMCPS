package coopcampaign;

import arc.files.Fi;
import mindustry.content.*;
import mindustry.entities.Units;
import mindustry.game.*;
import mindustry.gen.*;
import mindustry.io.SaveIO;
import mindustry.type.*;
import mindustry.world.*;
import mindustry.world.blocks.defense.turrets.*;
import java.util.*;
import static mindustry.Vars.*;

/** Only accessed by the owning sector executor. Never send engine objects to another world. */
final class Beachhead{
    final Battle b;
    final Random rnd=new Random();
    Map<String,String> order;
    int age,held,side,timeout,goal,signal;
    Tile claim;
    // A defeated faction may still have old units on this map. Only the new detachment
    // can secure a landing and only its units are withdrawn when the order expires.
    final Set<Unit> roster=Collections.newSetFromMap(new IdentityHashMap<Unit,Boolean>());
    static final double loan=-871114702;
    static final String[] directions={"north","east","south","west"};
    Beachhead(Battle b){this.b=b;}
    boolean active(){return order!=null;}
    int number(String key){return Integer.parseInt(order.getOrDefault(key,"0"));}
    String progress(){
        if(!active())return "-";
        return "先遣作战 · "+age/60+"/"+timeout/60+"s · 控制 "+held/60+"/"+goal/60+"s"+
          (claim==null?" · 移动到开阔地，清除附近火力。":" · "+claim.x+","+claim.y);
    }
    void resume(Map<String,String> record){
        order=new LinkedHashMap<>(record);
        age=number("age");held=number("held");side=number("side");
        goal=number("hold")*60;timeout=number("timeout")*60;
        claim=order.containsKey("x")&&order.containsKey("y")?world.tile(number("x"),number("y")):null;
        if(claim==null)held=0;
        roster.clear();
        if(order.containsKey("mark")){
            long mark=Long.parseLong(order.get("mark"));
            int saved=number("roster");
            if(!order.containsKey("roster"))saved=number("limit"); // pre-dev2 orders
            Map<Integer,String[]> pages=new HashMap<>();
            for(Unit u:Groups.unit)if(u.team==b.teams[side]){
                int n=(int)(u.flag-mark);
                if(n>=0&&n<saved&&u.flag==mark+n){
                    String old=order.get("flag."+n);
                    if(old==null&&order.containsKey("flags."+n/256)){
                        String[] page=pages.computeIfAbsent(n/256,k->order.get("flags."+k).split(","));
                        if(n%256<page.length)old=page[n%256];
                    }
                    if(old!=null){u.flag=Double.parseDouble(old);roster.add(u);}
                }
            }
        }
        signal=age>=timeout?-1:number("signal");
    }
    void save(Fi file){
        // Units are read before the saved expedition can be attached. Provide a temporary load-time cap.
        int old=state.rules.unitCap;
        // A successful landing can also leave more survivors than the new core can manufacture.
        if(!active()&&Groups.unit.size()<=old){SaveIO.save(file);return;}
        state.rules.tags.put("coop-load-cap",""+old);state.rules.unitCap=Math.max(old,Groups.unit.size());
        // Runtime entity IDs are reassigned on load. Use short-lived markers only inside
        // the fenced save, and preserve any pre-existing logic flags in the same checkpoint.
        Map<Unit,Double> previous=new IdentityHashMap<>();
        try{
            if(!active()){SaveIO.save(file);return;}
            long mark=-100000000000L-(((long)rnd.nextInt())&0xffffffffL)*64;
            order.put("mark",""+mark);order.keySet().removeIf(k->k.startsWith("flag.")||k.startsWith("flags."));
            StringBuilder flags=new StringBuilder();
            for(Unit u:roster)if(u.isValid()&&u.team==b.teams[side]){
                int n=previous.size();previous.put(u,u.flag);
                if(flags.length()>0)flags.append(',');
                flags.append(u.flag);u.flag=mark+n;
                if(n%256==255){order.put("flags."+n/256,flags.toString());flags.setLength(0);}
            }
            if(flags.length()>0)order.put("flags."+previous.size()/256,flags.toString());
            order.put("roster",""+previous.size());
            SaveIO.save(file);
        }finally{
            previous.forEach((u,f)->u.flag=f);
            state.rules.unitCap=old;state.rules.tags.remove("coop-load-cap");
        }
    }
    Map<String,String> snapshot(){
        Map<String,String> v=new LinkedHashMap<>(order);
        v.put("age",""+age);v.put("held",""+held);v.put("signal",""+signal);
        if(claim!=null){v.put("x",""+claim.x);v.put("y",""+claim.y);}
        else{v.remove("x");v.remove("y");}
        return v;
    }
    static float ammo(Unit u,float... value){
        try{
            java.lang.reflect.Field field=u.getClass().getField("ammo");
            if(value.length>0)field.setFloat(u,value[0]);
            return field.getFloat(u);
        }catch(ReflectiveOperationException absent){return 0;}
    }
    static boolean loaned(Unit u){return u.type==UnitTypes.alpha && !u.spawnedByCore;}
    boolean eligible(Unit u,Team t){
        return u.team==t&&u.isValid()&&!u.spawnedByCore&&!u.isPlayer()&&!loaned(u)
            &&u.type.useUnitCap&&!u.type.naval&&u.stack.amount==0&&(!(u instanceof Payloadc)||((Payloadc)u).payloads().isEmpty())
            &&!(u.controller() instanceof mindustry.ai.types.LogicAI)&&b.permits(t,u.type.name);
    }
    Map<String,Integer> units(Team t){
        Map<String,Integer> m=new TreeMap<>();
        for(Unit u:Groups.unit)if(eligible(u,t))m.merge(u.type.name,1,Integer::sum);
        return m;
    }
    // A manifest is a list of vanilla unit names, health, ammo and IDs. The source stays fenced
    // from selection until the target has accepted the complete payload.
    List<String> pack(Team t,Map<String,Integer> counts){
        Map<String,Integer> rest=new HashMap<>(counts);
        List<String> result=new ArrayList<>();
        for(Unit u:Groups.unit){
            int n=rest.getOrDefault(u.type.name,0);
            if(n==0||!eligible(u,t))continue;
            result.add(u.type.name+":"+u.health+":"+ammo(u)+":"+u.id+":"+u.flag+":"+u.tileX()+":"+u.tileY());
            if(n==1)rest.remove(u.type.name);else rest.put(u.type.name,n-1);
        }
        return rest.isEmpty()?result:null;
    }
    void commit(Team t,List<String> units){
        for(String row:units){
            Unit u=Groups.unit.getByID(Integer.parseInt(row.split(":")[3]));
            if(u==null||!eligible(u,t))throw new IllegalStateException("Missing reserved unit");
            Call.unitDespawn(u);
        }
    }
    static String layout(String kit){
        if(kit.equals("guard"))return "duo,-4,0;duo,4,0;scatter,0,4;scatter,0,-5";
        if(kit.equals("outpost"))return layout("guard")+";solar-panel,-4,4;battery,-3,4;mender,-2,4;solar-panel,-4,5;solar-panel,-3,5;solar-panel,-2,5;ground-factory,5,5";
        return "";
    }
    static int radius(String kit,String core){
        return kit.equals("outpost")?6:kit.equals("guard")?5:core.equals("nucleus")?3:2;
    }
    static int direction(int x,int y){
        double dx=x/(double)world.width()-.5,dy=y/(double)world.height()-.5;
        return Math.abs(dx)>Math.abs(dy)?(dx>0?1:3):(dy>0?0:2);
    }

    // Build a small prefix sum once per survey. A belt is an obstacle only where the base
    // actually goes, while long-range turrets are assessed even if the magazines are empty.
    final class Survey{
        final int w=world.width(),h=world.height(),r;
        final Team enemy;
        int[] blocked;
        final List<float[]> threats=new ArrayList<>(),aa=new ArrayList<>();
        final List<Unit> bodies=new ArrayList<>();
        Survey(int i,int r,boolean scan){
            this.r=r;enemy=b.teams[1-i];
            if(scan){
                blocked=new int[(w+1)*(h+1)];
                for(int y=0;y<h;y++){
                    int n=0;
                    for(int x=0;x<w;x++){
                        if(!empty(x,y))n++;
                        blocked[(y+1)*(w+1)+x+1]=blocked[y*(w+1)+x+1]+n;
                    }
                }
            }
            for(Building z:enemy.data().buildings){
                if(z.block instanceof BaseTurret){
                    BaseTurret gun=(BaseTurret)z.block;
                    float range=gun.range;
                    if(z instanceof BaseTurret.BaseTurretBuild)range=Math.max(range,((BaseTurret.BaseTurretBuild)z).range());
                    float[] v={z.x/8,z.y/8,range/8+2};
                    // A point defense intercepts projectiles. A tractor beam can only
                    // threaten the unit classes enabled by its actual targeting flags.
                    if(gun instanceof PointDefenseTurret)continue;
                    if(gun instanceof TractorBeamTurret){
                        TractorBeamTurret beam=(TractorBeamTurret)gun;
                        if(beam.targetGround)threats.add(v);
                        if(beam.targetAir)aa.add(v);
                    }else{
                        if(!(gun instanceof Turret)||((Turret)gun).targetGround)threats.add(v);
                        if(!(gun instanceof Turret)||((Turret)gun).targetAir)aa.add(v);
                    }
                }
            }
            for(Unit u:Groups.unit)if(u.isValid()){
                bodies.add(u);
                if(u.team==enemy){
                    float[] v={u.x/8,u.y/8,Math.max(7,u.type.range/8+2)};
                    if(u.type.targetGround)threats.add(v);
                    if(u.type.targetAir)aa.add(v);
                }
            }
        }
        boolean empty(int x,int y){
            Tile k=world.tile(x,y);
            return k!=null&&k.build==null&&k.block()==Blocks.air&&k.floor().hasSurface()&&world.getDarkness(x,y)<3f;
        }
        boolean covered(List<float[]> list,int x,int y){
            for(float[] v:list){
                float dx=Math.max(0,Math.abs(x-v[0])-r),dy=Math.max(0,Math.abs(y-v[1])-r);
                if(dx*dx+dy*dy<=v[2]*v[2])return true;
            }
            return false;
        }
        boolean safe(int x,int y,boolean direct){
            if(x<r+3||y<r+3||x>=w-r-3||y>=h-r-3)return false;
            if(blocked!=null){
                int l=x-r,a=x+r+1,lo=(y-r)*(w+1),hi=(y+r+1)*(w+1);
                if(blocked[hi+a]-blocked[hi+l]-blocked[lo+a]+blocked[lo+l]>0)return false;
            }else for(int xx=x-r;xx<=x+r;xx++)for(int yy=y-r;yy<=y+r;yy++)if(!empty(xx,yy))return false;
            for(Building z:enemy.cores()){
                float d=direct?Math.max(52,Math.min(w,h)*.32f):23+r;
                if(z.dst(x*8,y*8)<8*d)return false;
            }
            if(covered(threats,x,y))return false;
            for(Unit u:bodies){
                float margin=r+u.hitSize/16f+1;
                if(Math.abs(x-u.x/8)<margin&&Math.abs(y-u.y/8)<margin)return false;
                if(u.team==enemy&&u.dst(x*8,y*8)<8*(r+12))return false;
            }
            if(direct)for(Building z:enemy.data().buildings)if(z.dst(x*8,y*8)<8*34)return false;
            return true;
        }
        Tile[] options(){
            Tile[] spots=new Tile[4];int[] seen=new int[4];
            // Reservoir sampling avoids a predictable farthest corner.
            for(int j=0;j<1800;j++){
                int x=rnd.nextInt(w),y=rnd.nextInt(h),dir=direction(x,y);
                if(safe(x,y,true)&&rnd.nextInt(++seen[dir])==0)spots[dir]=world.tile(x,y);
            }
            // A missed bearing is not proof that it is blocked. Start at a random
            // offset and check every remaining candidate at most once. The summed
            // occupancy grid rejects rock, water and buildings in constant time.
            int missing=0;
            for(Tile spot:spots)if(spot==null)missing++;
            if(missing>0){
                int cells=w*h,start=rnd.nextInt(cells);
                for(int j=0;j<cells&&missing>0;j++){
                    int pos=(start+j)%cells,x=pos%w,y=pos/w,dir=direction(x,y);
                    if(spots[dir]==null&&safe(x,y,true)){spots[dir]=world.tile(x,y);missing--;}
                }
            }
            return spots;
        }
        Tile choose(String dir){
            Tile[] spots=options();List<Tile> good=new ArrayList<>();
            for(int j=0;j<4;j++)if(spots[j]!=null&&(dir.equals("auto")||dir.equals(directions[j])))good.add(spots[j]);
            return good.isEmpty()?null:good.get(rnd.nextInt(good.size()));
        }
        String scout(){
            Tile[] spots=options();List<String> list=new ArrayList<>();
            for(int j=0;j<4;j++){
                Tile t=spots[j];
                if(t!=null)list.add(directions[j]+(covered(aa,t.x,t.y)?" · 有防空":" · 低风险"));
            }
            for(int j=0;j<4;j++)if(spots[j]==null)list.add(directions[j]+" · 先遣作战");
            return String.join("\n",list.subList(0,3));
        }
    }
    void deploy(Tile tile,Team t,String core,String kit,Map<String,Integer> cargo){
        // Only prevalidated air tiles are used here. No floor clearing or ore edits in a contested sector.
        Schematics.placeLoadout(War.loadout(core),tile.x,tile.y,t);
        if(t.core()==null)throw new IllegalStateException("Missing expedition core");
        if(!layout(kit).isEmpty())for(String part:layout(kit).split(";")){
            String[] fields=part.split(",");
            Tile at=world.tile(tile.x+Integer.parseInt(fields[1]),tile.y+Integer.parseInt(fields[2]));
            at.setBlock(content.block(fields[0]),t);
        }
        b.give(t,cargo);
        for(Player p:Groups.player)if(p.con!=null){Call.worldDataBegin(p.con);netServer.sendWorldData(p);}
    }
    boolean near(Tile site,Team t){
        for(Unit u:roster)if(u.team==t&&u.isValid()&&u.dst(site)<8*22)return true;
        return false;
    }
    boolean canReinforce(int i){
        if(!active()||i!=side||signal!=0||age>=timeout)return false;
        for(Unit u:roster)if(u.team==b.teams[i]&&u.isValid()&&!u.spawnedByCore)return true;
        return false;
    }
    void pilot(Player p){
        if(!active()||p.team()!=b.teams[side]||!p.dead())return;
        for(Unit u:roster)if(u.team==p.team()&&!u.isPlayer()&&u.isValid()&&u.type.playerControllable&&!u.spawnedByCore){
            p.unit(u);return;
        }
    }
    void tick(){
        if(!active()||signal!=0)return;
        age++;
        if(age>=timeout){signal=-1;return;}
        if(age%15!=0)return;
        Team t=b.teams[side];
        if(t.core()!=null){signal=-1;return;}
        for(Player p:Groups.player)pilot(p);
        List<Unit> force=new ArrayList<>();
        for(Unit u:roster)if(u.team==t&&u.isValid()&&!u.spawnedByCore)force.add(u);
        if(force.isEmpty()){signal=-1;return;}
        Survey test=new Survey(side,radius(order.get("kit"),order.get("core")),false);
        if(claim!=null&&(!near(claim,t)||!test.safe(claim.x,claim.y,false))){claim=null;held=0;}
        if(claim==null){
            for(int tries=0;tries<180;tries++){
                Unit u=force.get(rnd.nextInt(force.size()));
                int dx=rnd.nextInt(41)-20,dy=rnd.nextInt(41)-20;
                if(dx*dx+dy*dy>=22*22)continue;
                int x=u.tileX()+dx,y=u.tileY()+dy;
                if(test.safe(x,y,false)){claim=world.tile(x,y);break;}
            }
        }else held+=15;
        if(claim!=null&&held>=goal)signal=1;
    }
    boolean finish(boolean success,Map<String,Integer> cargo){
        Team t=b.teams[side];
        if(success){
            Survey test=new Survey(side,radius(order.get("kit"),order.get("core")),false);
            if(claim==null||!near(claim,t)||!test.safe(claim.x,claim.y,false)){
                signal=held=0;claim=null;return false;
            }
            deploy(claim,t,order.get("core"),order.get("kit"),cargo);
        }
        List<Unit> remove=new ArrayList<>();
        for(Unit u:roster)if(u.isValid()&&u.team==t&&(!success||loaned(u))&&!u.spawnedByCore)remove.add(u);
        for(Unit u:remove)Call.unitDespawn(u);
        roster.clear();order=null;claim=null;held=age=signal=0;
        return true;
    }
    List<Tile> slots(List<String> pack,Team t,Tile center,String dir,int radius,int max,boolean assault){
        List<Tile> result=new ArrayList<>();
        Map<String,Integer> byType=new HashMap<>();
        int w=world.width(),h=world.height();
        int bearing=dir.equals("auto")?rnd.nextInt(4):Arrays.asList(directions).indexOf(dir);

        // The geometric map boundary can be entirely inside dark rock (notably Ground Zero).
        // Probe from that boundary inwards and use the first traversable strips for each bearing.
        List<Tile> edges=new ArrayList<>();
        if(assault){
            for(int turn=0;turn<(dir.equals("auto")?4:1);turn++){
                int d=(bearing+turn)%4,span=d%2==0?w:h,depth=d%2==0?h:w;
                for(int along=4;along<span-4;along++){
                    int first=-1;
                    for(int z=4;z<depth*42/100;z++){
                        int x=d%2==0?along:d==1?w-z:z,y=d%2==1?along:d==0?h-z:z;
                        if(direction(x,y)!=d||world.getDarkness(x,y)>=3f)continue;
                        Tile tile=world.tile(x,y);
                        if(first<0)first=z;
                        if(z>first+12)break;
                        boolean near=false;
                        for(Building c:b.teams[t==b.teams[0]?1:0].cores())if(tile.dst(c)<8*30){near=true;break;}
                        if(!near)edges.add(tile);
                    }
                }
                if(!dir.equals("auto"))break;
            }
            if(edges.isEmpty())return null;
            Tile anchor=edges.get(rnd.nextInt(edges.size()));
            Collections.shuffle(edges,rnd);
            edges.sort(Comparator.comparingInt(z->(int)(z.dst(anchor)/120)));
        }
        // Reserve traversable tiles for ground units before assigning air units.
        // Each pass advances a cursor instead of rescanning the entire formation per unit.
        if(assault){
            Set<Tile> used=new HashSet<>();
            List<UnitType> types=new ArrayList<>();
            for(String row:pack){
                UnitType type=content.unit(row.substring(0,row.indexOf(':')));
                if(type==null||!b.permits(t,type.name))return null;
                types.add(type);result.add(null);
            }
            for(int pass=0;pass<2;pass++){
                int cursor=0;
                for(int n=0;n<types.size();n++){
                    UnitType type=types.get(n);
                    if(type.flying!=(pass==1))continue;
                    while(cursor<edges.size()){
                        Tile tile=edges.get(cursor++);
                        if(!type.flying&&(tile.block()!=Blocks.air||!tile.floor().hasSurface()||tile.build!=null))continue;
                        if(!used.add(tile))continue;
                        result.set(n,tile);break;
                    }
                    if(result.get(n)==null)return null;
                }
            }
            return result;
        }
        for(String row:pack){
            UnitType type=content.unit(row.split(":")[0]);
            if(type==null||!b.permits(t,type.name))return null;
            int count=byType.merge(type.name,1,Integer::sum);
            if(type.useUnitCap&&count+t.data().countType(type)>max)return null;
            Tile point=null;
            for(int k=0;k<950;k++){
                int x=center.x+rnd.nextInt(39)-19,y=center.y+rnd.nextInt(39)-19;
                if(Math.abs(x-center.x)<=radius+1&&Math.abs(y-center.y)<=radius+1)continue;
                Tile tile=world.tile(x,y);
                if(tile==null||world.getDarkness(x,y)>=3f||result.contains(tile))continue;
                if(!type.flying&&(tile.block()!=Blocks.air||!tile.floor().hasSurface()||tile.build!=null))continue;
                boolean close=false;
                for(Building enemy:b.teams[t==b.teams[0]?1:0].cores())if(tile.dst(enemy)<8*30){close=true;break;}
                if(close)continue;
                point=tile;break;
            }
            if(point==null)return null;
            result.add(point);
        }
        return result;
    }
    void unload(Team t,List<String> pack,List<Tile> spots){
        for(int k=0;k<pack.size();k++){
            String[] f=pack.get(k).split(":");
            Unit u=content.unit(f[0]).create(t);
            u.health=Math.min(u.maxHealth,Float.parseFloat(f[1]));ammo(u,Float.parseFloat(f[2]));u.flag=Double.parseDouble(f[4]);
            u.set(spots.get(k));u.add();
            if(active()&&t==b.teams[side])roster.add(u);
            if(!u.isValid())throw new IllegalStateException("Rejected transfer: "+f[0]);
        }
    }
    String receive(int i,Map<String,String> rec,List<String> soldiers,Map<String,Integer> cargo){
        return receive(i,rec,soldiers,cargo,false);
    }
    String receive(int i,Map<String,String> rec,List<String> soldiers,Map<String,Integer> cargo,boolean checkOnly){
        Team t=b.teams[i];boolean supply=rec.get("mode").equals("supply"),relief=rec.get("mode").equals("relief");
        String core=rec.get("core"),kit=rec.get("kit"),dir=rec.get("dir");
        int r=radius(kit,core),limit=Integer.parseInt(rec.get("limit"));
        Tile center=null;boolean attack=false;
        if(relief){
            if(b.siege||!canReinforce(i)||!order.get("id").equals(rec.get("raid"))||
                t.core()!=null||!cargo.isEmpty()||soldiers.isEmpty())return "目标不可用。";
            if(!order.get("limit").equals(rec.get("limit")))return "目标不可用。";
            attack=true;
        }else if(supply){
            if(t.core()==null)return "只能增援己方有核心的区块。";
            center=t.core().tile;
            for(Map.Entry<String,Integer> e:cargo.entrySet())
                if(t.items().get(content.item(e.getKey()))+e.getValue()>t.core().storageCapacity)return "目标核心仓库已满。";
        }else{
            if(active()||t.core()!=null)return "目标已被占用。";
            boolean enemy=b.teams[1-i].core()!=null;
            if(!enemy||!rec.get("mode").equals("assault"))center=new Survey(i,r,true).choose(dir);
            attack=center==null&&enemy;
            if(center==null&&(!enemy||rec.get("mode").equals("direct")))return "没有安全的着陆位置。";
        }
        List<String> wave=new ArrayList<>(soldiers);
        int pilots=Integer.parseInt(rec.get("pilots"));
        if(limit>0&&(long)wave.size()+pilots>limit)return "每批兵力上限 "+limit;
        if(pilots>0&&!attack)return "先遣机仅用于强攻。";
        for(int j=0;j<pilots;j++)wave.add("alpha:150:0:0:"+loan);
        if(attack&&wave.isEmpty())return "没有安全的着陆位置。请携兵强攻或选用先遣机。";
        int cap=supply?Units.getCap(t):War.loadout(core).findCore().unitCapModifier+state.rules.unitCap;
        if(attack&&b.siege){
            Map<String,Integer> counts=new HashMap<>();
            for(String row:wave){
                UnitType type=content.unit(row.substring(0,row.indexOf(':')));
                if(type.useUnitCap&&counts.merge(type.name,1,Integer::sum)+t.data().countType(type)>Math.min(limit,cap))
                    return "无可用投送位置或超出单位上限。";
            }
        }
        List<Tile> slots=slots(wave,t,center,dir,r,cap,attack);
        if(slots==null)return "无可用投送位置或超出单位上限。";
        if(checkOnly)return "ok";
        if(attack){
            if(!relief)resume(rec); // Relief keeps the deadline, claim, refund and roster.
        }else if(supply)b.give(t,cargo);
        else deploy(center,t,core,kit,cargo);
        // Only imported units get an admission allowance. Factories and defenders never tick under it.
        int old=state.rules.unitCap;
        try{
            if(attack)state.rules.unitCap=Math.max(old,Math.addExact(Groups.unit.size(),wave.size()));
            unload(t,wave,slots);
        }finally{state.rules.unitCap=old;}
        return attack&&!relief?"attack":"ok";
    }
    // Return rejected shipments to the original sector without charging its factory cap.
    // Reuse the departure tile if possible, otherwise find walkable ground near the core.
    boolean repatriate(Team t,List<String> rows){
        if(t.core()==null)return false;
        List<Tile> sites=new ArrayList<>();
        Tile core=t.core().tile;
        List<Tile> backup=null;
        for(String row:rows){
            String[] f=row.split(":");
            Tile tile=world.tile(Integer.parseInt(f[5]),Integer.parseInt(f[6]));
            if(tile==null)tile=core;
            if(!content.unit(f[0]).flying&&(tile.solid()||!tile.floor().hasSurface())){
                if(backup==null){
                    backup=new ArrayList<>();
                    for(int x=core.x-18;x<=core.x+18;x++)for(int y=core.y-18;y<=core.y+18;y++){
                        Tile k=world.tile(x,y);
                        if(k!=null&&!k.solid()&&k.floor().hasSurface()&&world.getDarkness(x,y)<3f)backup.add(k);
                    }
                }
                if(!backup.isEmpty())tile=backup.get(sites.size()%backup.size());
            }
            sites.add(tile);
        }
        int old=state.rules.unitCap;
        try{
            state.rules.unitCap=Math.max(old,Math.addExact(Groups.unit.size(),rows.size()));
            unload(t,rows,sites);
        }finally{state.rules.unitCap=old;}
        return true;
    }
    @SuppressWarnings("unchecked")
    Object command(String op,int i,Object[] a){
        Team t=b.teams[i];
        switch(op){
            case "war-units":return units(t);
            case "war-pack":return AssaultManifest.pages(pack(t,(Map<String,Integer>)a[2]));
            case "war-commit":commit(t,AssaultManifest.flatten((List<List<String>>)a[2]));return true;
            case "war-scout":return new Survey(i,(Integer)a[2],true).scout();
            case "war-return":return repatriate(t,AssaultManifest.flatten((List<List<String>>)a[2]));
            case "war-check":case "war-receive":return receive(i,(Map<String,String>)a[2],AssaultManifest.flatten((List<List<String>>)a[3]),(Map<String,Integer>)a[4],op.equals("war-check"));
            case "war-resume":resume((Map<String,String>)a[2]);return true;
            case "war-snapshot":return snapshot();
            case "war-finish":return finish((Boolean)a[2],(Map<String,Integer>)a[3]);
            case "war-progress":return progress();
            case "war-shrink":
                if(!canReinforce(i)||order.get("kit").equals("basic"))return false;
                order.put("kit","basic");held=signal=0;claim=null;
                for(Map.Entry<String,Integer> e:((Map<String,Integer>)a[2]).entrySet()){
                    String key="refund."+e.getKey();order.put(key,""+(number(key)-e.getValue()));
                }
                return true;
            default:throw new IllegalArgumentException(op);
        }
    }
}
