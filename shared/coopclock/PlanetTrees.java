package coopclock;

import mindustry.content.TechTree;
import mindustry.content.TechTree.TechNode;
import mindustry.type.*;

/** Some script mods register technology roots but leave Planet.techTree unset.
 * Never reparent nodes or remove an objective. Prefer explicit associations. */
public final class PlanetTrees{
    private PlanetTrees(){}
    public static TechNode primary(Planet p){
        if(p==null)return null;
        if(p.techTree!=null)return p.techTree;
        for(TechNode n:TechTree.roots)if(n.planet==p)return n;
        if(p.minfo.mod!=null)for(TechNode n:TechTree.roots)
            if(n.planet==null&&n.content.minfo.mod==p.minfo.mod)return n;
        return path(p);
    }
    private static TechNode path(Planet p){
        if(p.sectors.size==0||p.startSector<0||p.startSector>=p.sectors.size)return null;
        SectorPreset start=p.getStartSector().preset;
        if(start==null)return null;
        TechNode node=start.techNode;int remaining=TechTree.all.size;
        while(node!=null&&node.parent!=null&&remaining-->0)node=node.parent;
        return remaining<0?null:node;
    }
    public static boolean accepts(Planet p,TechNode root){
        if(root==null||p==null)return false;
        if(root==primary(p)||root.planet==p)return true;
        if(p.minfo.mod==null)return false;
        if(root==path(p))return true;
        // Only use the unassigned roots of this mod if the mod supplies a
        // single playable planet. Multiple planets need explicit associations.
        if(root.planet!=null||root.content.minfo.mod!=p.minfo.mod)return false;
        for(Planet other:mindustry.Vars.content.planets())
            if(other!=p&&other.minfo.mod==p.minfo.mod&&other.accessible&&other.sectors.size>0&&other.generator!=null)return false;
        return true;
    }
}
