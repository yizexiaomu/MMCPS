package cooptech;

import arc.*;
import arc.graphics.*;
import arc.graphics.g2d.*;
import arc.input.*;
import arc.math.*;
import arc.math.geom.*;
import arc.scene.*;
import arc.scene.event.*;
import arc.scene.ui.*;
import arc.scene.ui.layout.*;
import arc.util.*;
import java.util.*;
import mindustry.gen.*;
import mindustry.graphics.*;
import mindustry.graphics.g3d.*;

import mindustry.type.*;
import mindustry.ui.*;
import mindustry.ui.dialogs.BaseDialog;
import static mindustry.Vars.*;

/** An independent view over the server's campaign. No personal SectorInfo or SaveSlot is changed. */
final class AtlasScreen extends BaseDialog implements PlanetRenderer.PlanetInterfaceRenderer{
    private final PlanetParams view = new PlanetParams();
    private final PlanetRenderer globe = renderer.planets;
    private final Color cyan = Color.valueOf("75d7ff"), green = Color.valueOf("88e6ac"), red = Color.valueOf("ff946c");
    private final Table rows = new Table(), info = new Table();
    private final ArrayList<Planet> worlds = new ArrayList<>();
    private final Element surface = new Element(){
        @Override public void draw(){ globe.render(view); }
    };
    private TextField search;
    private ScrollPane list, detail;
    Sector selected,current;
    private Sector hover;
    private String epoch, codes="", query="";
    String body="";
    boolean admin, travel, received,war,launch;
    private final ParallelPanel panel=new ParallelPanel(this);
    private boolean controls(){return "1".equals(state.rules.tags.get("coop-panel"));}
    private boolean parallel(){return "1".equals(state.rules.tags.get("coop-multi"));}
    private float zoom;
    private long nextRequest;
    private float listWidth,infoWidth;
    private int tab;
    private boolean compact,browsing;
    private void zoomBy(float amount){
        zoom=Mathf.clamp(zoom+amount,view.planet.minZoom,Compat.maxZoom(view.planet));
    }
    static String title(Sector s){
        return !Compat.visible(s.preset)
            || s.preset.localizedName.startsWith("sector-"+s.planet.name+"-")
            ? coopclock.Words.ui("区块 #")+s.id : coopclock.Words.ui(s.preset.localizedName)+"  #"+s.id;
    }
    AtlasScreen(){
        super("",Styles.fullDialog);
        name="coop-atlas";
        shouldPause=false;
        view.drawUi=true;
        view.renderer=this;
        surface.name="atlas-globe";
        surface.touchable=Touchable.enabled;
        surface.addListener(new InputListener(){
            float x0,y0,px,py;
            boolean moved,pinch,down;
            float gap,bx,by;
            @Override public boolean touchDown(InputEvent event,float x,float y,int pointer,KeyCode button){
                if(mobile && pointer==1 && down){
                    moved=pinch=true; bx=x;by=y;gap=Mathf.dst(px,py,bx,by);return true;
                }
                if(pointer!=0 || !mobile && button!=KeyCode.mouseLeft) return false;
                down=true;pinch=false;
                x0=px=x; y0=py=y; moved=false;
                Core.scene.setKeyboardFocus(AtlasScreen.this);
                return true;
            }
            @Override public void touchDragged(InputEvent event,float x,float y,int pointer){
                if(pinch){
                    if(pointer==1){bx=x;by=y;}else{px=x;py=y;}
                    float now=Mathf.dst(px,py,bx,by);
                    zoomBy((gap-now)/Math.max(100f,Core.graphics.getWidth()*.38f));
                    gap=now;return;
                }
                if(pointer!=0 || !down || !moved && Mathf.dst(x0,y0,x,y)<6f) return;
                moved=true;
                Vec3 pos=view.camPos;
                float up=pos.angle(Vec3.Y);
                pos.rotate(view.camUp,(x-px)/9f*(1f-Math.abs(up-90f)/90f));
                pos.rotate(Tmp.v31.set(view.camUp).rotate(view.camDir,90f),Mathf.clamp(up+(y-py)/10f,1f,179f)-up);
                px=x;py=y;
            }
            @Override public void touchUp(InputEvent event,float x,float y,int pointer,KeyCode button){
                if(pointer==1){pinch=false;return;}
                if(pointer==0)down=false;
                if(moved || event.isTouchFocusCancel() || pointer!=0) return;
                Sector hit=pick(event.stageX,event.stageY);
                if(hit!=null){choose(hit,false);if(compact)tab=2;}
            }
            @Override public boolean scrolled(InputEvent e,float x,float y,float ax,float ay){
                zoom=Mathf.clamp(zoom+ay/10f,view.planet.minZoom,Compat.maxZoom(view.planet));
                return true;
            }
        });
        addListener(new InputListener(){
            @Override public boolean keyDown(InputEvent e,KeyCode key){
                if(key==KeyCode.escape || key==KeyCode.back || (!Core.scene.hasField() && key==Compat.mapKey())){
                    if(panel.open)panel.back();else Core.app.post(() -> hide(null));return true;
                }
                return false;
            }
        });
        onResize(this::layoutMap);
    }
    void openMap(){
        panel.reset();browsing=false;
        tab=0;war=AtlasLink.war();current=AtlasLink.location();
        if(current==null)return;
        epoch=AtlasLink.epoch();
        worlds.clear();
        String names=state.rules.tags.get("coop-atlas-planets");
        if(names!=null) for(String token:names.split(",")){
            Planet p=content.planet(token);
            if(p!=null && p.hasGrid() && p.sectors.size>0 && !worlds.contains(p)) worlds.add(p);
        }
        if(!worlds.contains(current.planet)) worlds.add(current.planet);
        query=""; codes=""; selected=null; hover=null;
        admin=travel=received=false;
        view.planet=current.planet;
        view.uiAlpha=1f;
        zoom=view.zoom=1f;
        ui.minimapfrag.hide();
        layoutMap();
        choose(current,true);
        super.show(Core.scene,null);
    }
    private void layoutMap(){
        if(view.planet==null || current==null)return;
        clearChildren();
        margin(0);
        float w=Core.graphics.getWidth()/Scl.scl();
        listWidth=Mathf.clamp(w*.19f,152f,230f);
        infoWidth=Mathf.clamp(w*.225f,185f,286f);
        compact=mobile || w<690;
        if(compact){listWidth=infoWidth=Math.max(180,Math.min(w-20,350));}
        Table left=new Table(Styles.black8);
        left.top().margin(10);
        if(controls() && !compact){
            left.button(coopclock.Words.ui("并行区块"),Icon.settingsSmall,panel::show).name("atlas-parallel").growX().height(45).row();
            left.label(()->panel.indicator()).fontScale(.86f).growX().labelAlign(Align.center).padTop(4).padBottom(6).row();
        }
        if(war&&!compact){
            left.button("PvP",Icon.planetSmall,()->warAction("manage")).name("atlas-war").growX().height(42).row();
            left.button(coopclock.Words.ui("队伍科技"),()->warAction("tree")).name("atlas-war-tree").growX().height(40).row();
            left.button(coopclock.Words.ui("对战设置"),Icon.settingsSmall,()->warAction("settings")).name("atlas-war-settings")
                .visible(()->admin).growX().height(42).row();
            left.button(coopclock.Words.ui("区块性能"),()->warAction("monitor")).name("atlas-perf")
                .visible(()->admin).growX().height(40).row();
        }
        for(Planet p:worlds){
            left.button(coopclock.Words.ui(p.localizedName),Icon.planetSmall,Styles.flatTogglet,() -> {
                if(view.planet!=p) choose(p==current.planet?current:p.getStartSector(),true);
                if(compact)tab=browsing?2:0;
            }).name("atlas-planet-"+p.name).height(40).growX().checked(b -> view.planet==p).row();
        }
        left.image().height(2).color(Pal.accent).padTop(7).padBottom(8).growX().row();
        search=left.field(query,q -> {query=q.trim().toLowerCase(Locale.ROOT);buildList();}).name("atlas-search").height(39).growX().get();
        search.setMessageText(coopclock.Words.ui("搜索区块名或编号"));
        left.row();
        rows.top().left();
        list=left.pane(Styles.smallPane,rows).grow().padTop(6).get();
        list.setScrollingDisabled(true,false);
        left.row();
        left.button(coopclock.Words.ui("定位队伍"),Icon.homeSmall,Styles.flatt,() -> {
            query="";search.setText("");choose(current,true);tab=0;
            buildList();list.setScrollY(0);
        }).name("atlas-home").growX().height(45);
        Table right=new Table(Styles.black8);
        right.top().margin(12);
        right.label(() -> selected==null?"":title(selected)).color(Pal.accent).wrap().growX().labelAlign(Align.left).pad(3).row();
        right.image().height(2).color(Pal.accent).padTop(7).padBottom(10).growX().row();
        info.top().left();
        detail=right.pane(Styles.smallPane,info).grow().get();
        detail.setScrollingDisabled(true,false);
        right.row();
        right.image().color(Pal.gray).height(1).growX().padTop(8).padBottom(6).row();
        right.label(() -> !received?coopclock.Words.ui("正在同步地图"):war?coopclock.Words.ui(admin?"管理员 · 对战设置":"只能前往己方区块"):parallel()?(admin?coopclock.Words.ui("[accent]并行模式 · 可开放新区块[]"):coopclock.Words.ui("[accent]可自行前往已开放区块[]")):admin?coopclock.Words.ui("[accent]管理员 · 切换会带上全队[]"):coopclock.Words.ui("[lightgray]仅可查看 · 由服主或管理员切换[]"))
            .fontScale(.88f).wrap().labelAlign(Align.center).growX().padBottom(4).name("atlas-permission").row();
        right.table(actions -> {
            actions.button(coopclock.Words.ui("查看前往方案"),Icon.playSmall,() -> {
                if(!(admin || parallel() || war) || !travel || !received || !AtlasLink.active() || !epoch.equals(AtlasLink.epoch())) return;
                if(war){warAction("review");return;}
                if(panel.canOpen()){panel.reviewOpen();return;}
                Call.serverPacketReliable(AtlasLink.channel(),request("review"));
                hide(null);
            }).name("atlas-review").update(b->{
                String name=war?coopclock.Words.ui(launch?"发射核心":"前往"):panel.canOpen()?coopclock.Words.ui("开放此区块"):parallel()?coopclock.Words.ui("查看前往方案"):coopclock.Words.ui("查看切换方案");
                if(!name.contentEquals(b.getText()))b.setText(name);
            }).growX().height(46);
        }).growX().visible(() -> (admin || parallel() || war) && travel && received).height(48f).row();
        right.button(coopclock.Words.ui("返回战场"),Icon.leftSmall,Styles.flatt,() -> hide(null)).growX().height(44).name("atlas-close");
        Table layer=new Table();
        if(compact){
            layer.top().margin(5);
            layer.table(bar -> {
                bar.defaults().growX().height(46).pad(1);
                bar.button(coopclock.Words.ui("星球"),Styles.flatTogglet,()->tab=0).checked(b->tab==0).name("atlas-world");
                bar.button(coopclock.Words.ui("区块"),Styles.flatTogglet,()->tab=1).checked(b->tab==1).name("atlas-list");
                bar.button(coopclock.Words.ui("详情"),Styles.flatTogglet,()->tab=2).checked(b->tab==2).name("atlas-info");
                if(war){
                    bar.button("PvP",()->warAction("manage")).name("atlas-war");
                    bar.button(Icon.settingsSmall,()->warAction("settings")).name("atlas-war-settings").visible(()->admin);
                }
                if(controls())bar.button(coopclock.Words.ui("并行"),Styles.flatTogglet,panel::show).checked(b->panel.open).name("atlas-parallel");
                bar.button(coopclock.Words.ui("返回"),()->hide(null)).name("atlas-back");
            }).growX().row();
            Table scene=new Table();scene.touchable=Touchable.childrenOnly;
            scene.top().add(coopclock.Words.ui(view.planet.localizedName)).update(l->l.setText(coopclock.Words.ui(view.planet.localizedName)+" · "+title(selected==null?current:selected))).style(Styles.outlineLabel).padTop(5).row();
            scene.add().grow().row();
            scene.table(z->{
                z.button("－",()->zoomBy(.2f)).size(52,46).name("atlas-minus");
                z.button(coopclock.Words.ui("定位队伍"),()->choose(current,true)).size(115,46);
                z.button("＋",()->zoomBy(-.2f)).size(52,46).name("atlas-plus");
            });
            Table lt=new Table(),rt=new Table();
            lt.add(left).width(listWidth).growY();rt.add(right).width(infoWidth).growY();
            lt.visibility=()->tab==1;rt.visibility=()->tab==2;scene.visibility=()->tab==0;
            layer.stack(scene,lt,rt).grow();
            stack(surface,layer,panel.layout()).grow();
            buildList();buildInfo();return;
        }
        layer.margin(12);
        layer.add(left).width(listWidth).growY();
        layer.table(center -> {
            center.top();
            center.touchable=Touchable.disabled;
            center.add((war?"[accent]PvP[]   /   ":coopclock.Words.ui("[accent]联机战役[]   /   "))+coopclock.Words.ui(current.planet.localizedName)+"  ·  "+title(current)).style(Styles.outlineLabel)
                .wrap().labelAlign(Align.center).growX().padTop(8).row();
            center.add().grow().row();
            center.label(() -> hover==null?coopclock.Words.ui("拖动旋转    滚轮缩放    点击区块查看"):title(hover)+"   "+status(hover))
                .style(Styles.outlineLabel).wrap().growX().labelAlign(Align.center).padBottom(8).row();
            center.add(coopclock.Words.ui("[accent]◆ 当前[]    [#88e6ac]◆ 已占领[]    [#ff946c]◆ 交战[]    [#75d7ff]◆ 可选[]"))
                .style(Styles.outlineLabel).fontScale(.88f).wrap().growX().labelAlign(Align.center).padBottom(8);
        }).grow().padLeft(6).padRight(6);
        layer.add(right).width(infoWidth).growY();
        stack(surface,layer,panel.layout()).grow();
        buildList();buildInfo();
    }
    private void choose(Sector s,boolean center){
        if(isShown())Core.scene.setKeyboardFocus(this);
        boolean changed=s.planet!=view.planet;
        selected=s;received=travel=false;
        body=coopclock.Words.ui("正在读取服务端区块信息…");
        if(changed){
            view.planet=s.planet;codes="";hover=null;
            query="";search.setText("");list.setScrollY(0);
            zoom=view.zoom=1f;
        }
        if(center){
            view.camPos.set(s.tile.v).rotate(Vec3.Y,-s.planet.getRotation());
            float up=view.camPos.angle(Vec3.Y);
            if(up<.5f || up>179.5f) view.camPos.x+=.015f;
        }
        if(changed || codes.isEmpty()) buildList();
        buildInfo();detail.setScrollY(0);
        nextRequest=Time.millis()+45;
    }
    private void warAction(String op){
        if(!war||!AtlasLink.war()||!epoch.equals(AtlasLink.epoch())||selected==null)return;
        Call.serverPacketReliable(AtlasLink.channel(),request(op));
    }
    private String request(String op){return op+" "+epoch+" "+view.planet.name+" "+selected.id;}
    void browse(){
        panel.close();browsing=true;
        if(compact)tab=1;
        Core.scene.setKeyboardFocus(this);
    }
    void sendPanel(String action,Sector s,String value){
        if(!controls() || !received || !AtlasLink.active() || !epoch.equals(AtlasLink.epoch()))return;
        Call.serverPacketReliable(AtlasLink.channel(),"do "+epoch+" "+s.planet.name+" "+s.id+" "+panel.revision+" "+action+" "+value);
    }
    void refreshPanel(){nextRequest=0L;}
    private Sector pick(float x,float y){
        return view.planet.getSector(globe.cam.getPickRay(x,y),PlanetRenderer.outlineRad*view.planet.radius);
    }
    private char code(Sector s){return s==current?'C':s.id<codes.length()?codes.charAt(s.id):'-';}
    private int order(Sector s){
        switch(code(s)){case 'C':return 0;case 'F':return 1;case 'B':return 2;case 'O':return 3;default:return 4;}
    }
    private String status(Sector s){
        switch(code(s)){
            case 'C':return coopclock.Words.ui("[accent]当前[]");
            case 'F':return coopclock.Words.ui("[#ff946c]交战中[]");
            case 'B':return coopclock.Words.ui("[#88e6ac]已占领[]");
            case 'O':return coopclock.Words.ui("[#75d7ff]可选[]");
            default:return coopclock.Words.ui("[lightgray]未开放[]");
        }
    }
    private void buildList(){
        rows.clearChildren();
        ArrayList<Sector> shown=new ArrayList<>();
        for(Sector s:view.planet.sectors){
            if(query.isEmpty() ? Compat.visible(s.preset) || order(s)<4 :
                title(s).toLowerCase(Locale.ROOT).contains(query)) shown.add(s);
        }
        Collections.sort(shown,(a,b) -> order(a)==order(b)?a.id-b.id:order(a)-order(b));
        for(Sector s:shown){
            char c=code(s);
            String prefix=c=='C'?"[accent]":c=='B'?"[#88e6ac]":c=='F'?"[#ff946c]":c=='O'?"[#75d7ff]":"[lightgray]";
            rows.button(prefix+title(s)+"[]",c=='C'?Icon.homeSmall:c=='F'?Icon.warningSmall:c=='B'?Icon.okSmall:c=='O'?Icon.lockOpenSmall:Icon.lockSmall,
                Styles.flatTogglet,() -> {choose(s,true);if(compact)tab=2;}).with(b -> {b.left();b.getLabel().setEllipsis(true);})
                .name("atlas-sector-"+s.id).height(39f).width(listWidth-30f).checked(b -> s==selected).row();
        }
        if(shown.isEmpty()) rows.add(coopclock.Words.ui("[lightgray]没有匹配的区块[]")).padTop(12);
    }
    private void buildInfo(){
        info.clearChildren();
        if(selected==null) return;
        float width=infoWidth-36;
        info.add(body).name("atlas-data").width(width).wrap().labelAlign(Align.left).left().row();
        if(selected.preset!=null && selected.preset.description!=null && !selected.preset.description.trim().isEmpty()){
            info.add(coopclock.Words.ui("[accent]区块简介[]")).padTop(18).left().row();
            info.add(selected.preset.description).width(width).wrap().labelAlign(Align.left).left().padTop(6).row();
        }
    }
    void receive(String msg){
        if(!AtlasLink.active() || !epoch.equals(AtlasLink.epoch()) || selected==null || msg.length()>30000) return;
        int split=msg.indexOf('\n');
        if(split<0) return;
        if(msg.substring(0,split).equals("result "+epoch)){
            panel.result(msg.substring(split+1));nextRequest=0;return;
        }
        String[] head=msg.substring(0,split).split(" ",-1);
        if((head.length!=6 && head.length!=7) || !epoch.equals(head[0]) || !view.planet.name.equals(head[1]) ||
           !Integer.toString(selected.id).equals(head[2]) || head[5].length()!=view.planet.sectors.size) return;
        admin="1".equals(head[3]);launch=war&&"2".equals(head[4]);travel=launch||(admin || parallel() || war) && "1".equals(head[4]);received=true;
        if(!codes.equals(head[5])){codes=head[5];buildList();}
        String next=msg.substring(split+1);
        if(!next.equals(body)){body=next;buildInfo();}
        if(head.length==7 && controls()){
            panel.receive(head[6]);
            if(!parallel() || panel.isLive(selected))browsing=false;
        }
        nextRequest=Time.millis()+(panel.open||admin?1100:3000);
    }
    @Override public void act(float delta){
        if(!AtlasLink.active() || epoch==null || !epoch.equals(AtlasLink.epoch()) || current!=AtlasLink.location()){hide(null);return;}
        super.act(delta);
        if(Core.scene.getDialog()!=this) return;
        panel.update();
        if(Time.millis()>=nextRequest){
            Call.serverPacketReliable(AtlasLink.channel(),request(controls()?"view71":"view"));
            nextRequest=Time.millis()+(received?(panel.open?1100:3000):500);
        }
        view.zoom=Mathf.lerp(view.zoom,zoom,.3f);
        Element under=Compat.hover();
        if(!mobile && under==surface){
            Core.scene.setScrollFocus(surface);
            hover=pick(Core.input.mouseX(),Core.input.mouseY());
        }else hover=null;
    }
    @Override public void renderSectors(Planet p){
        for(Sector s:p.sectors){
            char c=code(s);
            Color tint=c=='C'?Pal.accent:c=='B'?green:c=='F'?red:c=='O'?cyan:null;
            if(tint!=null){
                globe.fill(s,Tmp.c1.set(tint).a(c=='C'?.45f:.19f),-.004f);
                globe.drawSelection(s,Tmp.c2.set(tint),.023f,-.001f);
            }else if(c=='L') globe.drawSelection(s,Tmp.c1.set(Color.gray).a(.7f),.016f,-.001f);
            else globe.fill(s,Tmp.c1.set(Color.black).a(.30f),-.005f);
        }
        if(hover!=null && hover.planet==p) globe.fill(hover,Tmp.c1.set(Color.white).a(.28f),-.002f);
        if(selected!=null && selected.planet==p){
            globe.drawSelection(selected,Color.white,.037f,.002f);
            globe.drawBorders(selected,Pal.accent,.7f);
        }
        globe.batch.flush(Gl.triangles);
    }
    @Override public void renderProjections(Planet p){
        for(Sector s:p.sectors){
            char c=code(s);
            if(c=='-' || c=='O' && s.preset==null)continue;
            TextureRegion icon=(c=='C'?Icon.home:c=='F'?Icon.warning:c=='B'?Icon.ok:c=='O'?Icon.lockOpen:Icon.lock).getRegion();
            globe.drawPlane(s,() -> {
                Draw.color(c=='C'?Pal.accent:c=='B'?green:c=='F'?red:c=='O'?cyan:Color.lightGray,c=='L'?.7f:1f);
                float size=c=='C'?17f:c=='L'?8f:12f;
                Draw.rect(icon,0,0,size,size);
                Draw.reset();
            });
        }
    }
}
