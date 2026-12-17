package cooptech;

import arc.*;
import arc.math.Mathf;
import arc.scene.*;
import arc.scene.event.Touchable;
import arc.scene.ui.*;
import arc.scene.ui.layout.Table;
import arc.util.Time;
import arc.func.Floatp;
import arc.util.Reflect;
import mindustry.game.EventType.*;
import mindustry.gen.*;
import mindustry.graphics.Pal;
import mindustry.ui.dialogs.BaseDialog;
import static coopclock.Speeds.*;
import static mindustry.Vars.*;

/** The multiplayer panel uses real rates. TimeControl-7 keeps its original single-player slider. */
final class ClockLink{
    private BaseDialog controls;
    private Slider local,slider;
    private Table panel;
    private TextButton pause,reset;
    private boolean linked,applying,paused,all,wasVisible;
    private int level=normal,pending=-1;
    private float scale=1f;
    private Floatp savedProvider;
    private final Floatp serverDelta=this::scaled;
    private String wire;
    private long moved,lastSent,helloAt;
    private String current;

    void install(){
        for(String suffix:Compat.protocols){
            final String id="coop-clock-"+suffix;
            netClient.addPacketHandler(id,value -> {
                if(id.equals(Compat.channel("coop-clock-")) && read(value))state.rules.tags.put(id,value);
            });
        }
        Events.on(ResetEvent.class,e->{if(linked)leave();});
        Events.run(Trigger.update,this::watch);
        // v7 fires update before checking pause and advancing the clock.
        // Later engines also expose a dedicated pre-simulation event.
        Trigger hook;
        try{hook=Trigger.valueOf("beforeGameUpdate");}catch(IllegalArgumentException absent){hook=Trigger.update;}
        Events.run(hook,() -> {
            if(!linked || state.isPaused() || !eligible())return;
            float raw=Core.graphics.getDeltaTime()*60f;
            if(!Float.isNaN(raw) && !Float.isInfinite(raw)){
                Time.delta=scaled();
                if(level!=normal && !paused)state.tick+=Time.delta-raw;
            }
        });
    }
    private boolean eligible(){return wire!=null && wire.equals(Compat.channel("coop-clock-"));}
    private boolean allowed(){return player.admin || (all && player.team()==state.rules.defaultTeam);}
    private void create(){
        panel=new Table();
        panel.name="coop-time-panel";
        panel.setFillParent(true);
        panel.touchable=Touchable.childrenOnly;
        panel.visibility=() -> linked && ui.hudfrag.shown && !ui.minimapfrag.shown();
        Table target=panel.bottom().left();
        if(mobile){
            controls=new BaseDialog(coopclock.Words.ui("联机战役"));
            controls.name="coop-controls";
            controls.cont.table(nav -> {
                nav.defaults().height(50).pad(3).width(126);
                nav.button(coopclock.Words.ui("星球地图"),()->{controls.hide(null);ui.planet.show();}).name("coop-map");
                nav.button(coopclock.Words.ui("共享科技"),()->{controls.hide(null);ui.research.show();}).name("coop-tech");
            }).row();
            controls.cont.button(coopclock.Words.ui("并行区块"),()->{controls.hide(null);Call.sendChatMessage("/multi");})
                .name("coop-multi").visible(()->state.rules.tags.containsKey("coop-multi")).size(260,44).row();
            controls.cont.table(t->{
                t.button(coopclock.Words.ui("战役设置"),()->{controls.hide(null);Call.sendChatMessage("/campsettings");}).size(126,44);
                t.button("PvP",()->{controls.hide(null);Call.sendChatMessage("/war");}).size(126,44);
            }).row();
            controls.addCloseButton();
            panel.center().left().button(coopclock.Words.ui("战役"),()->{if(eligible())controls.show();}).size(70,48).name("coop-launcher").padLeft(4);
            target=controls.cont;
        }
        target.table(Tex.pane,t -> {
            t.defaults().pad(3f);
            pause=t.button(coopclock.Words.ui("暂停"),() -> request(paused?"resume":"pause")).size(68,40).get();
            pause.name="coop-time-pause";
            t.label(() -> {
                int i=pending<0?level:pending;
                String label=i==0?"1/16":i==1?"1/8":i==2?"1/4":i==3?"1/2":rates[i];
                return label+"×";
            }).width(66).center().color(Pal.accent);
            slider=new Slider(0,rates.length-1,1,false);
            slider.name="coop-time-slider";
            slider.moved(v -> {
                if(applying || !linked) return;
                pending=Math.round(v);
                moved=Time.millis();
            });
            if(mobile){
                t.row();t.add(slider).colspan(2).width(186).height(46);
            }else t.add(slider).width(214);
            reset=t.button("1×",() -> request("1")).size(52,40).get();
            reset.name="coop-time-reset";
        }).pad(4f);
        ui.hudGroup.addChild(panel);
    }
    private void request(String value){
        if(!linked || !eligible() || !allowed()) return;
        pending=-1;
        reflect();
        Call.serverPacketReliable(wire,value);
        lastSent=Time.millis();
    }
    private boolean read(String value){
        if(value==null || value.length()>22) return false;
        String[] fields=value.split(",",-1);
        if(fields.length!=3) return false;
        int n=index(fields[0]);
        if(n<0 || !("0".equals(fields[1]) || "1".equals(fields[1])) ||
            !("admin".equals(fields[2]) || "all".equals(fields[2])))return false;
        level=n;
        scale=Float.parseFloat(rates[level]);
        paused="1".equals(fields[1]);
        all="all".equals(fields[2]);
        current=value;
        if(linked){
            Time.setDeltaProvider(serverDelta);
            reflect();
        }
        return true;
    }
    private void reflect(){
        if(pending>=0 || slider.isDragging()) return;
        applying=true;
        try{slider.setValue(level);}finally{applying=false;}
    }
    private float baseDelta(){
        float raw=Core.graphics.getDeltaTime()*60f;
        return !Float.isNaN(raw) && !Float.isInfinite(raw)?Mathf.clamp(raw,0.0001f,Compat.deltaLimit):1f;
    }
    // Never zero the UI clock. Native state snapshots suspend the simulation on every client.
    private float scaled(){return baseDelta()*(paused?1f:scale);}
    private void leave(){
        if(controls!=null && controls.isShown())controls.hide(null);
        linked=false;
        pending=-1;
        helloAt=lastSent=0;
        current=null;
        if(local!=null && local.parent!=null)local.parent.visible=wasVisible;
        if(savedProvider!=null && Reflect.get(Time.class,"deltaimpl")==serverDelta)Time.setDeltaProvider(savedProvider);
        savedProvider=null;local=null;wire=null;level=normal;scale=1f;paused=all=false;
        if(panel!=null)panel.visible=false;
    }
    private void watch(){
        String id=Compat.channel("coop-clock-");
        if(linked && !wire.equals(id))leave();
        if(id==null)return;
        long now=Time.millis();
        String value=state.rules.tags.get(id);
        if(!linked){
            if(!read(value))return;
            wire=id;
            savedProvider=Reflect.get(Time.class,"deltaimpl");
            if(panel==null) create();
            local=mods.locateMod("time-control")==null ? null :
                ui.hudGroup.find(el -> el instanceof Slider && ((Slider)el).getMinValue()==-8f && ((Slider)el).getMaxValue()==8f);
            if(local!=null){

                wasVisible=local.parent.visible;
                local.parent.visible=false;
            }
            linked=true;
            Time.setDeltaProvider(serverDelta);
            reflect();
            helloAt=now+400L;
        }
        if(value!=null && !value.equals(current))read(value);
        boolean can=allowed();
        String text=paused?coopclock.Words.ui("继续"):coopclock.Words.ui("暂停");
        if(!pause.getText().toString().equals(text)) pause.setText(text);
        pause.setDisabled(!can);
        reset.setDisabled(!can);
        slider.setDisabled(!can || paused);
        if(helloAt!=0 && now>=helloAt){
            Call.serverPacketReliable(wire,"hello");
            helloAt=0;
        }
        if(pending>=0 && !slider.isDragging() && now-moved>=90L && now-lastSent>=210L){
            int wanted=pending;
            pending=-1;
            reflect();
            if(can && !paused && wanted!=level) request(rates[wanted]);
        }
    }
}
