package cooptech;

import arc.Core;
import arc.input.KeyCode;
import arc.scene.Element;
import arc.math.geom.Vec2;
import java.lang.reflect.*;
import mindustry.input.Binding;
import mindustry.type.*;
import static mindustry.Vars.*;

/** Select the protocol from this world, independently of the game's build number. */
final class Compat{
    private Compat(){}
    private static Field optional(Class<?> type,String name){
        try{return type.getField(name);}catch(NoSuchFieldException ignored){return null;}
    }
    static final String[] protocols={"160","157"};
    static String protocol(){
        if(!net.client() || !state.isGame() || !state.isCampaign() || state.getSector()==null)return null;
        for(String suffix:protocols) if("1".equals(state.rules.tags.get("coop-tech-"+suffix))) return suffix;
        return null;
    }
    static String channel(String prefix){
        String suffix=protocol();
        if(suffix==null)return null;
        String key=prefix+suffix;
        return state.rules.tags.containsKey(key)?key:null;
    }
    private static final Field required=optional(SectorPreset.class,"requireUnlock"),
        hidden=optional(SectorPreset.class,"showHidden"), zoom=optional(Planet.class,"maxZoom"),
        delta=optional(mindustry.Vars.class,"maxDeltaClient"), map=optional(Binding.class,"planetMap");
    static final float deltaLimit=limit();
    private static float limit(){
        try{return delta==null?6f:delta.getFloat(null);}catch(IllegalAccessException e){return 6f;}
    }
    static boolean visible(SectorPreset p){
        if(p==null)return false;
        try{return required==null || required.getBoolean(p) || hidden!=null && hidden.getBoolean(p);}
        catch(IllegalAccessException e){return true;}
    }
    static float maxZoom(Planet p){
        try{return zoom==null?1.8f:Math.min(1.8f,zoom.getFloat(p));}
        catch(IllegalAccessException e){return 1.8f;}
    }
    // The game already uses its own binding to open the map. Respect rebinding when closing too.
    static KeyCode mapKey(){
        try{
            Object axis;
            if(map!=null){
                Object key=map.get(null);
                axis=key.getClass().getField("value").get(key);
            }else{
                Object binding=Binding.class.getField("planet_map").get(null);
                Object keys=Core.class.getField("keybinds").get(null);
                axis=keys.getClass().getMethod("get",Class.forName("arc.KeyBinds$KeyBind")).invoke(keys,binding);
            }
            return (KeyCode)axis.getClass().getField("key").get(axis);
        }catch(ReflectiveOperationException | RuntimeException e){return KeyCode.n;}
    }
    private static final Vec2 cursor=new Vec2();
    static Element hover(){
        Vec2 p=Core.scene.screenToStageCoordinates(cursor.set(Core.input.mouseX(),Core.input.mouseY()));
        return Core.scene.hit(p.x,p.y,true);
    }
}
