package cooptech;

import arc.*;
import arc.scene.event.Touchable;
import arc.scene.ui.*;
import arc.scene.ui.layout.*;
import arc.util.*;
import mindustry.gen.*;
import mindustry.graphics.Pal;
import mindustry.type.*;
import mindustry.ui.Styles;
import java.util.*;
import static mindustry.Vars.*;

/** A modal layer on the shared planet map. Only the server can change sector state. */
final class ParallelPanel{
    private final AtlasScreen map;
    private final LinkedHashMap<Sector,String> live=new LinkedHashMap<>();
    private Table layer,contentRows;
    private ScrollPane scroll;
    private Label heading;
    private String signature="",step="",origin="-1",feedback="";
    private int limit,cap,total;
    private boolean enabled;
    boolean open;
    String revision="";
    private long pending,noticeUntil;
    private Sector home,target;

    ParallelPanel(AtlasScreen owner){map=owner;}
    void reset(){
        open=enabled=false;signature=revision=step=feedback="";target=home=null;
        pending=noticeUntil=0;live.clear();
    }
    String indicator(){
        if(revision.isEmpty())return coopclock.Words.ui("[lightgray]正在同步[]");
        return enabled?coopclock.Words.ui("[green]已开启[]  ")+live.size()+" / "+limit:coopclock.Words.ui("[lightgray]已关闭[]");
    }
    boolean isLive(Sector s){return enabled && live.containsKey(s);}
    boolean canOpen(){return enabled && map.received && map.admin && map.travel && !live.containsKey(map.selected);}
    void reviewOpen(){
        show();
        if(live.size()<limit)select("open",map.selected);
    }
    Table layout(){
        layer=new Table(Styles.black8);
        layer.name="parallel-layer";layer.touchable=Touchable.enabled;
        layer.visibility=()->open;layer.visible=open;
        float w=Math.max(220,Math.min(494,Core.graphics.getWidth()/Scl.scl()-18));
        float h=Math.max(175,Math.min(525,Core.graphics.getHeight()/Scl.scl()-18));
        Table card=new Table(Tex.pane);
        card.margin(12);
        card.table(head->{
            head.image(Icon.planetSmall).size(24).color(Pal.accent).padRight(8);
            heading=head.add(coopclock.Words.ui("并行区块")).name("parallel-title").color(Pal.accent).growX().left().get();
            head.label(this::indicator).fontScale(.88f).right().name("parallel-state");
        }).height(34).growX().row();
        card.image().height(2).color(Pal.accent).growX().padBottom(5).row();
        contentRows=new Table();
        contentRows.top().left();
        scroll=card.pane(Styles.smallPane,contentRows).grow().get();
        scroll.setScrollingDisabled(true,false);
        card.row();
        card.image().height(1).color(Pal.gray).growX().padTop(4).padBottom(5).row();
        card.button(coopclock.Words.ui("返回星球地图"),Icon.leftSmall,Styles.flatt,this::back).name("parallel-back")
            .update(b->{String text=step.isEmpty()?coopclock.Words.ui("返回星球地图"):coopclock.Words.ui("取消并返回");if(!text.contentEquals(b.getText()))b.setText(text);}).height(44).growX();
        layer.add(card).size(w,h);
        if(open)rebuild();
        return layer;
    }
    void show(){
        open=true;step=feedback="";target=null;
        layer.visible=true;Core.scene.setKeyboardFocus(map);map.refreshPanel();rebuild();
    }
    void close(){
        open=false;step="";target=null;layer.visible=false;
        if(Core.scene.getScrollFocus()==scroll)Core.scene.setScrollFocus(null);
    }
    void back(){
        if(step.isEmpty())close();
        else{step=feedback="";target=null;rebuild();}
    }
    void receive(String field){
        String[] parts=field.split("/");
        if(parts.length<6 || parts.length>17)return;
        LinkedHashMap<Sector,String> next=new LinkedHashMap<>();
        int count=0;
        for(int i=5;i<parts.length;i++){
            String[] row=parts[i].split(":");
            if(row.length!=4)return;
            Planet world=content.planet(row[0]);
            int id=Strings.parseInt(row[1],-1),number=Strings.parseInt(row[2],-1);
            if(world==null || id<0 || id>=world.sectors.size || number<0)return;
            count+=number;
            next.put(world.sectors.get(id),number+coopclock.Words.ui(" 人 · ")+coopclock.Words.ui(row[3]));
        }
        boolean invalid=!revision.isEmpty() && (!revision.equals(parts[0]) || !origin.equals(parts[4]) && "open".equals(step));
        boolean permitted=map.admin;
        if(invalid || !permitted && !step.isEmpty()){
            if(!step.isEmpty() && pending==0)notice(coopclock.Words.ui("设置已变化，请重新选择。"));
            step="";target=null;
        }
        revision=parts[0];enabled="1".equals(parts[1]);limit=Strings.parseInt(parts[2],4);
        cap=Strings.parseInt(parts[3],12);origin=parts[4];total=count;
        live.clear();live.putAll(next);home=live.keySet().iterator().next();
        String token=field+" "+map.admin+" "+map.travel+" "+map.selected.planet.name+" "+map.selected.id;
        if(!token.equals(signature)){
            signature=token;
            if(open){
                float position=scroll.getScrollY();
                rebuild();
                if(!invalid)scroll.setScrollY(position);
            }
        }
    }
    void update(){
        if(pending!=0 && Time.millis()-pending>12000L)result(coopclock.Words.ui("未收到操作结果，请核对最新状态。"));
        if(!feedback.isEmpty() && Time.millis()>noticeUntil){
            feedback="";if(open)rebuild();
        }
    }
    private void notice(String text){feedback=text;noticeUntil=Time.millis()+4400;}
    void result(String text){
        if(text.startsWith(coopclock.Words.ui("并行模式已开启。")))text=coopclock.Words.ui("已开启。点“选取区块”，在地图上选择要开放的地点。");
        pending=0;step="";target=null;signature="";notice(text);
        if(open)rebuild();
    }
    private void apply(String op,Sector dest,String arg){
        if(pending!=0 || !map.received || revision.isEmpty() || !map.admin && !"join".equals(op))return;
        pending=Time.millis();feedback="";
        map.sendPanel(op,dest,arg);
        rebuild();
    }
    private void select(String next,Sector s){
        if(pending!=0)return;
        step=next;target=s;feedback="";rebuild();
    }
    private static String place(Sector s){return coopclock.Words.ui(s.planet.localizedName)+" · "+AtlasScreen.title(s);}
    private void note(String text){
        contentRows.add(text).wrap().growX().left().pad(6).row();
    }
    private void button(String name,String text,Runnable run){
        contentRows.button(text,run).name("parallel-"+name).growX().height(46).pad(2).row();
    }
    private void menu(String cmd){
        close();map.hide(null);Call.sendChatMessage(cmd);
    }
    private void rebuild(){
        if(contentRows==null)return;
        contentRows.clearChildren();scroll.setScrollY(0);
        heading.setText(coopclock.Words.ui("并行区块"));
        if(pending!=0){note(coopclock.Words.ui("[accent]正在等待服务器确认…[]"));return;}
        if(!map.received || revision.isEmpty() || home==null){note(coopclock.Words.ui("正在同步区块信息…"));return;}
        if(!feedback.isEmpty())note("[accent]"+feedback+"[]");
        if("pick-home".equals(step) || "pick-off".equals(step)){
            boolean off="pick-off".equals(step);
            heading.setText(off?coopclock.Words.ui("选择集合地点"):coopclock.Words.ui("选择新主区"));
            note(off?coopclock.Words.ui("选择要保留的区块，下一步确认全员集合。"):coopclock.Words.ui("新加入及重连的玩家会到达新主区。"));
            for(Sector s:live.keySet()){
                if(!off && s==home)continue;
                button("pick-"+s.planet.name+"-"+s.id,(s==home?coopclock.Words.ui("[accent]主区 · []"):"")+place(s),()->select(off?"off":"home",s));
            }
            return;
        }
        if(target!=null){
            final Sector dest=target;
            final String op=step;
            boolean off=op.equals("off"),opening=op.equals("open");
            heading.setText(off?coopclock.Words.ui("关闭并行并集合"):opening?coopclock.Words.ui("开放所选区块"):coopclock.Words.ui("更换主区"));
            note("[accent]"+place(dest)+"[]");
            note(off?coopclock.Words.ui("将保存所有区块，所有在线玩家都会移到这里。其他区块将停止完整模拟。"):
                opening?coopclock.Words.ui("开放后玩家可以自行前往。现有玩家留在原处。"):coopclock.Words.ui("只改变新玩家、重连玩家和回主区的目的地。当前玩家不会移动。"));
            if(opening)note(map.body);
            button("confirm",off?coopclock.Words.ui("[orange]确认关闭并集合"):opening?coopclock.Words.ui("[accent]确认开放区块"):coopclock.Words.ui("[accent]确认设为主区"),()->apply(op,dest,origin));
            return;
        }
        if(!enabled){
            note(coopclock.Words.ui("[accent]当前区块[]   ")+place(home));
            note(map.admin?coopclock.Words.ui("开启后这里将成为主区。你可以在地图上开放其他区块，让队友分开行动。"):coopclock.Words.ui("当前为单区块模式。只有服主或管理员可以开启并行。"));
            if(map.admin)button("on",coopclock.Words.ui("[accent]开启并行模式"),()->apply("on",home,"-"));
        }else{
            note(coopclock.Words.ui("[accent]已开放区块[]    [lightgray]全服在线 ")+total+coopclock.Words.ui(" 人[]"));
            for(Sector s:live.keySet()){
                contentRows.table(row->{
                    row.table(text->{
                        text.add((s==home?coopclock.Words.ui("[accent]主区[]  "):"")+place(s)).left().growX().wrap().row();
                        text.add("[lightgray]"+live.get(s)+"[]").fontScale(.85f).left().growX();
                    }).growX().padRight(6);
                    if(s==map.current)row.add(coopclock.Words.ui("[accent]在这里[]")).width(78).labelAlign(arc.util.Align.center);
                    else row.button(coopclock.Words.ui("前往"),()->apply("join",s,"-")).name("parallel-join-"+s.planet.name+"-"+s.id).size(78,42);
                }).growX().pad(5).row();
                contentRows.image().height(1).color(Pal.gray).growX().row();
            }
            if(map.admin){
                if(!live.containsKey(map.selected)){
                    note(coopclock.Words.ui("地图所选  [accent]")+place(map.selected)+"[]");
                    if(live.size()<limit)button("source",coopclock.Words.ui("选择发射基地"),()->menu("/camplaunch select "+map.selected.planet.name+" "+map.selected.id));
                    if(live.size()>=limit)note(coopclock.Words.ui("[orange]已达上限，请先调整区块上限。[]"));
                    else if(map.travel)button("open",coopclock.Words.ui("[accent]开放所选区块"),()->select("open",map.selected));
                    else note(coopclock.Words.ui("[lightgray]暂时不能开放，请在区块详情查看前置要求。[]"));
                }
                contentRows.table(row->{
                    row.button(coopclock.Words.ui("选取区块"),map::browse).name("parallel-browse").growX().height(44).pad(2);
                    row.button(coopclock.Words.ui("更换主区"),()->select("pick-home",null)).name("parallel-home").disabled(live.size()<2).growX().height(44).pad(2);
                }).growX().row();
                button("off",coopclock.Words.ui("[orange]关闭并行并集合"),()->select("pick-off",null));
            }else note(coopclock.Words.ui("[lightgray]前往只移动你自己。新加入和重连时从主区出发。[]"));
        }
        if(map.admin){
            contentRows.table(row->{
                row.add(coopclock.Words.ui("区块上限")).left().growX();
                row.button("－",()->apply("limit",home,""+(limit-1))).name("parallel-minus")
                    .disabled(limit<=Math.max(2,live.size())).size(48,42);
                row.add("[accent]"+limit+"[]").width(46).labelAlign(arc.util.Align.center);
                row.button("＋",()->apply("limit",home,""+(limit+1))).name("parallel-plus").disabled(limit>=cap).size(48,42);
            }).pad(5).growX().row();
            contentRows.add(coopclock.Words.ui("[lightgray]含主区，修改后自动保存。区块越多，占用内存越大。[]")).wrap().fontScale(.83f).growX().pad(4).row();
        }
        contentRows.table(row->{
            row.button(coopclock.Words.ui("战役设置"),()->menu("/campsettings")).name("parallel-settings").growX().height(46).pad(2);
            row.button(coopclock.Words.ui("运输路线"),()->menu("/camproute menu")).name("parallel-route").growX().height(46).pad(2);
            row.button("PvP",()->menu("/war")).name("parallel-war").growX().height(46).pad(2);
        }).growX().row();
        button("ops",coopclock.Words.ui("服务器管理"),()->menu("/campops"));
        if(map.admin)button("perf",coopclock.Words.ui("区块性能"),()->menu("/campperf"));
    }
}
