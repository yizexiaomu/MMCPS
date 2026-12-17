package cooptech;

import arc.*;
import arc.scene.event.Touchable;
import arc.func.Cons;
import arc.struct.*;
import arc.util.Reflect;
import mindustry.core.Version;
import mindustry.ctype.UnlockableContent;
import mindustry.gen.ResearchedCallPacket;
import mindustry.net.Net;
import arc.scene.ui.Dialog;
import mindustry.game.EventType.*;
import mindustry.type.ItemSeq;
import mindustry.ui.dialogs.ResearchDialog;
import static mindustry.Vars.*;

/**
 * 141.3 through 146 reject every network peer in ResearchDialog.show().
 * All pre-147 builds also attach a local spending action to the tree buttons.
 * Give these clients a view with detached inventory only for the remote campaign.
 */
final class LegacyResearch{
    private ResearchDialog original,remote;
    private int count=-1;
    // v140 through v140.4 call local unlock() on the received node and all its ancestors.
    // Use the v141 behavior for this campaign only. Keep the stock handler for other games.
    @SuppressWarnings({"unchecked","rawtypes"})
    private void isolateV140(){
        ObjectMap<Class<?>,Cons<ResearchedCallPacket>> handlers=Reflect.get(Net.class,net,"clientListeners");
        Cons<ResearchedCallPacket> previous=handlers.get(ResearchedCallPacket.class);
        net.handleClient(ResearchedCallPacket.class,p -> {
            if(Compat.protocol()==null){
                if(previous!=null)previous.get(p);else p.handleClient();
                return;
            }
            if(p.content instanceof UnlockableContent){
                UnlockableContent item=(UnlockableContent)p.content;
                ObjectSet known=state.rules.researched;
                if(known.add(item.name))Events.fire(new UnlockEvent(item));
            }
        });
    }
    void install(TechClick mod){
        if(Version.build==140)isolateV140();
        Events.run(Trigger.update,() -> {
            if(Compat.protocol()==null){restore();return;}
            if(original==null){
                if(remote==null){
                    remote=new ResearchDialog(){
                        @Override public Dialog show(){
                            if(Compat.protocol()==null)return this;
                            return super.show(Core.scene);
                        }
                        @Override public void rebuildItems(){
                            // Never create the single-player ItemSeq whose remove() writes to local bases.
                            items=new ItemSeq();
                            if(itemDisplay!=null)itemDisplay.visible=false;
                        }
                    };
                    remote.view.infoTable.touchable=Touchable.disabled;
                    mod.bind(remote);
                }
                original=ui.research;
                ui.research=remote;
                count=state.rules.researched.size;
            }
            if(count!=state.rules.researched.size){
                count=state.rules.researched.size;
                if(remote.isShown()){
                    float x=remote.view.panX,y=remote.view.panY,z=remote.view.scaleX;
                    remote.rebuildTree(remote.lastNode);
                    remote.view.panX=x;
                    remote.view.panY=y;
                    remote.view.setScale(z);
                }
            }
        });
        Events.on(ResetEvent.class,e -> restore());
    }
    private void restore(){
        if(original==null)return;
        if(remote.isShown())remote.hide(null);
        if(ui.research==remote)ui.research=original;
        original=null;
    }
}
