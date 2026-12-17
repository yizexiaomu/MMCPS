package cooptech;

import arc.*;
import arc.scene.ui.layout.Table;
import arc.util.*;
import mindustry.game.EventType.*;
import mindustry.gen.*;
import mindustry.type.*;
import static mindustry.Vars.*;
import static coopclock.Words.ui;

/** Keep the stock item picker. Restore its two host-only controls using server data. */
final class PadLink{
    private static final String channel="coop-pad-1";
    private Building current;
    private Item item;
    private long next;
    private int sources,rate,choices;
    private boolean ready;
    private String location(){return state.getPlanet().name+" "+state.getSector().id;}
    void install(){
        netClient.addPacketHandler(channel,message->{
            if(current==null||item==null||Compat.protocol()==null||message==null)return;
            String[] v=message.split(" ");
            if(v.length!=6||!(v[0]+" "+v[1]).equals(location())||!v[2].equals(item.name))return;
            sources=Strings.parseInt(v[3],0);rate=Strings.parseInt(v[4],0);choices=Strings.parseInt(v[5],0);ready=true;
        });
        Events.on(ResetEvent.class,e->clear());
        Events.run(Trigger.update,this::update);
    }
    private void clear(){current=null;item=null;ready=false;choices=0;}
    private void update(){
        if(control==null||control.input==null||!control.input.config.isShown()||Compat.protocol()==null||
            !state.rules.tags.containsKey(channel)||state.rules.tags.containsKey("coop-war")){
            if(current!=null)clear();
            return;
        }
        Building b=control.input.config.getSelected();
        if(b==null||b.team!=player.team()||!"landing-pad".equals(b.block.name)){clear();return;}
        boolean legacy="legacy".equals(state.rules.tags.get(channel));
        if(current!=b){
            clear();current=b;
            // On older/modded clients this private table can be absent. The routes menu remains available.
            Table table;
            try{table=Reflect.get(control.input.config,"table");}catch(RuntimeException absent){return;}
            if(table==null)return;
            table.row();
            table.table(Tex.pane,t->{
                t.label(()->legacy?ui("旧版发射台"):item==null?ui("请选择物品"):!ready?"…":
                    item.localizedName+" · "+ui("来源")+" "+sources+" · "+ui("每分钟")+" "+rate)
                    .name("coop-pad-rate").pad(4).row();
                if(!legacy&&player.admin)t.button(ui("汇入该物品"),()->{
                    if(player.admin&&item!=null&&choices>0&&current==b&&b.isValid()&&b.config()==item)
                        Call.sendChatMessage("/camproute select "+item.name);
                }).name("coop-pad-redirect").disabled(x->!player.admin||!ready||choices==0).growX().height(44);
            }).growX();
            table.pack();
        }
        Object selected=b.config();
        if(item!=selected){item=selected instanceof Item?(Item)selected:null;ready=false;choices=0;next=0;}
        long now=Time.millis();
        if(!legacy&&item!=null&&now>=next){
            next=now+1000;
            Call.serverPacketReliable(channel,item.name);
        }
    }
}
