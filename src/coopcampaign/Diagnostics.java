package coopcampaign;

import arc.*;
import arc.util.*;
import mindustry.ctype.*;
import mindustry.mod.Mods;
import java.util.*;
import static mindustry.Vars.*;

/** Inspect the actual registry and keep a version baseline across restarts. */
final class Diagnostics{
    private static final String key="coop-mod-baseline";
    final CampaignServer g;
    final List<String> warnings=new ArrayList<>();
    final SortedMap<String,String> installed=new TreeMap<>();
    String signature;
    Diagnostics(CampaignServer game){
        g=game;
        try{scan();}catch(Exception e){warn("扫描失败 · "+e.getClass().getSimpleName());}
    }
    void warn(String text){warnings.add(text);Log.warn("MMCPS mods @",text);}
    void scan(){
        Set<String> ids=new HashSet<>();
        for(Mods.LoadedMod m:mods.list()){
            if(!ids.add(m.name))warn("重复模组 "+m.name);
            if(m.missingDependencies!=null)for(String dep:m.missingDependencies)warn("缺少依赖 "+m.name+" → "+dep);
            if(m.hasContentErrors())warn("内容错误 "+m.name+" × "+m.erroredContent.size);
            if(!m.isSupported())warn("版本不兼容 "+m.name+" · "+m.meta.minGameVersion);
            if(!m.enabled())warn("未启用 "+m.name+" · "+m.state);
            if(ModProfile.local(m))installed.put(m.name,String.valueOf(m.meta.version));
        }
        for(arc.struct.Seq<Content> entries:content.getContentMap()){
            Set<String> names=new HashSet<>();
            for(int i=0;i<entries.size;i++){
                Content c=entries.get(i);
                if(c.id!=i)warn("内容编号冲突 "+c+" #"+c.id);
                if(c instanceof MappableContent&&!names.add(((MappableContent)c).name))warn("内容重名 "+c);
            }
        }
        signature=ModProfile.signature();
        String prior=Core.settings.getString(key,"");
        for(String line:prior.split("\n")){
            String[] pair=line.split("\t",2);
            if(pair.length!=2)continue;
            if(!installed.containsKey(pair[0]))warn("缺少上次的模组 "+pair[0]);
            else if(!pair[1].equals(installed.get(pair[0])))warn("模组版本变化 "+pair[0]+" "+pair[1]+" → "+installed.get(pair[0]));
        }
        if(!Core.settings.has(key))accept();
    }
    void accept(){
        StringBuilder b=new StringBuilder();
        installed.forEach((k,v)->b.append(k).append('\t').append(v).append('\n'));
        Core.settings.put(key,b.toString());Core.settings.forceSave();
        warnings.removeIf(x->x.startsWith("缺少上次的模组")||x.startsWith("模组版本变化"));
    }
    String report(){
        List<String> all=new ArrayList<>(warnings);
        for(Room r:g.multi.monitor.rooms().values()){
            if(!r.fingerprint.isEmpty()&&!r.fingerprint.equals(signature))all.add("注册表不一致 "+r.name);
            if(r.failed)all.add("故障 "+r.name);
        }
        StringBuilder b=new StringBuilder("模组诊断 · ").append(mindustry.core.Version.buildString()).append(" · ").append(installed.size()).append(" · ").append(all.size()).append(" 项提示");
        for(String line:all)b.append("\n").append(line);
        installed.forEach((name,version)->b.append("\n").append(name).append(" · ").append(version));
        if(signature!=null)b.append("\nID · ").append(signature.substring(0,12));
        return b.toString();
    }
}
