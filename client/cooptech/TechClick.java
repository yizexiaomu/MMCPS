package cooptech;

import arc.*;
import arc.input.KeyCode;
import arc.scene.Element;
import arc.scene.event.*;
import arc.util.Time;
import mindustry.content.*;
import mindustry.content.TechTree.TechNode;
import mindustry.gen.Call;
import mindustry.core.Version;
import mindustry.mod.Mod;
import mindustry.ui.dialogs.ResearchDialog;
import static mindustry.Vars.*;

/** Optional desktop adapter. Never changes local unlocks, inventory or permissions. */
public final class TechClick extends Mod{
    private boolean active(){
        TechNode root=ui.research.lastNode;
        return Compat.protocol()!=null && ui.research.isShown() && root!=null &&
            coopclock.PlanetTrees.accepts(state.getPlanet(),root);
    }
    @Override public void init(){
        if(headless) return;
        netClient.addPacketHandler("coop-language",coopclock.Words::language);
        Events.on(mindustry.game.EventType.ResetEvent.class,e->coopclock.Words.language("auto"));
        HistoryChart.install();
        new ClockLink().install();
        if(Version.build>=147)new PadLink().install();
        new AtlasLink().install();
        Events.on(mindustry.game.EventType.ClientLoadEvent.class,e->Core.app.post(()->{
            arc.scene.ui.layout.Table overlay=new arc.scene.ui.layout.Table();
            overlay.setFillParent(true);
            overlay.touchable=arc.scene.event.Touchable.childrenOnly;
            overlay.visibility=()->net.client()&&state.isGame()&&state.rules.tags.containsKey("coop-war")&&ui.hudfrag.shown&&!ui.minimapfrag.shown();
            overlay.center().left().button("PvP",()->Call.sendChatMessage("/war")).size(72,48).name("coop-war-hud").padLeft(4);
            overlay.row();
            overlay.button(mindustry.gen.Icon.planetSmall,()->ui.planet.show()).size(72,48).padLeft(4).padTop(3)
                .name("coop-war-map").visible(AtlasLink::war);
            ui.hudGroup.addChild(overlay);
        }));
        // Wait for other client mods to finish installing their research dialog.
        if(Version.build<147)new LegacyResearch().install(this);
        else Events.on(mindustry.game.EventType.ClientLoadEvent.class,e -> Core.app.post(() -> bind(ui.research)));
    }
    void bind(ResearchDialog dialog){
        dialog.shown(() -> {
            if(Compat.protocol()!=null){
                TechNode primary=coopclock.PlanetTrees.primary(state.getPlanet());
                if(primary!=null&&dialog.lastNode!=primary)dialog.rebuildTree(primary);
            }
        });
        // View.rebuildAll() clears listeners on every root switch. The dialog survives.
        dialog.addCaptureListener(new InputListener(){
            TechNode node;
            int finger = -1;
            float startX,startY;
            long last;
            @Override public boolean touchDown(InputEvent e,float x,float y,int pointer,KeyCode button){
                node = null;
                if(Compat.protocol()==null) return false;
                Element at = e.targetActor;
                while(at != null && at.parent != dialog.view) at = at.parent;
                if(at == null || !(at.userObject instanceof TechNode)) return false;
                // Capture before the old desktop ClickListener can charge a personal campaign.
                if(Version.build<147 || mobile)e.stop();
                if(!active() || pointer != 0 || !mobile && button != KeyCode.mouseLeft) return false;
                node = (TechNode)at.userObject;
                finger = pointer;
                startX = e.stageX;
                startY = e.stageY;
                return true;
            }
            @Override public void touchDragged(InputEvent e,float x,float y,int pointer){
                if(Math.abs(e.stageX-startX)>9f || Math.abs(e.stageY-startY)>9f) node = null;
            }
            @Override public void touchUp(InputEvent e,float x,float y,int pointer,KeyCode button){
                TechNode chosen = node;
                node = null;
                if(chosen == null || e.isTouchFocusCancel() || pointer != finger || !active() ||
                   Math.abs(e.stageX-startX)>9f || Math.abs(e.stageY-startY)>9f || Time.timeSinceMillis(last)<400) return;
                last = Time.millis();
                Call.sendChatMessage("/tech " + chosen.content.name);
            }
        });
    }
}
