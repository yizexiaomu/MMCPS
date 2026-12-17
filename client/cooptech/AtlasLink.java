package cooptech;

import arc.*;
import arc.scene.ui.*;
import mindustry.game.EventType.*;
import mindustry.ui.dialogs.PlanetDialog;
import static mindustry.Vars.*;

/** Only redirect the game's own planet-map entry while a compatible remote world is active. */
final class AtlasLink{
    static String channel(){return Compat.channel("coop-atlas-");}
    private PlanetDialog previous, entry;
    private AtlasScreen map;

    static boolean active(){return channel()!=null;}
    static String epoch(){return state.rules.tags.get(channel());}
    void install(){
        for(String suffix:Compat.protocols){
            final String id="coop-atlas-"+suffix;
            netClient.addPacketHandler(id,message -> {
                if(!id.equals(channel()) || message==null)return;
                if(message.equals("open "+epoch())) open();
                else if(map!=null && map.isShown())map.receive(message);
            });
        }
        Events.run(Trigger.update,() -> {
            if(active()){
                if(previous==null){
                    if(entry==null){
                        entry=new PlanetDialog(){
                            @Override public Dialog show(){ return active()?open():super.show(); }
                            @Override public void toggle(){
                                if(!active()) super.toggle();
                                else if(map!=null && map.isShown()) map.hide(null);
                                else open();
                            }
                        };
                    }
                    previous=ui.planet;
                    ui.planet=entry;
                }
            }else restore();
        });
        Events.on(ResetEvent.class,e -> restore());
    }
    private Dialog open(){
        if(map==null) map=new AtlasScreen();
        if(!map.isShown()) map.openMap();
        return map;
    }
    private void restore(){
        if(map!=null && map.isShown()) map.hide(null);
        if(previous!=null && ui.planet==entry) ui.planet=previous;
        previous=null;
    }
}
