package coopcampaign;

import mindustry.content.Blocks;
import mindustry.game.Team;
import mindustry.world.*;
import mindustry.world.blocks.environment.Floor;
import java.util.*;
import static mindustry.Vars.*;

/** One-shot terrain planner for a new duel. Never run against a saved world. */
final class DuelTerrain{
    private static final int halfWidth=2, margin=3, pad=Battle.radius;
    final int w=world.width(),h=world.height(),cx=w/2,cy=h/2,mid=cy*w+cx;
    private final int[] steps={1,-1,w,-w};
    private final int[] blocked=new int[(w+1)*(h+1)];
    private final boolean[] open=new boolean[w*h];
    private final Random random;

    DuelTerrain(Random random){
        this.random=random;
        // Summed-area table. Score the entire building pad and the full road width.
        for(int y=0;y<h;y++){
            int count=0;
            for(int x=0;x<w;x++){
                Tile t=world.tile(x,y);
                if(t.build!=null)throw new IllegalStateException("Unexpected structure in new duel");
                if(x>=margin+halfWidth&&x<w-margin-halfWidth&&y>=margin+halfWidth&&y<h-margin-halfWidth&&t.block()==Blocks.air&&dry(t)){
                    open[y*w+x]=true;
                }else count++;
                blocked[(y+1)*(w+1)+x+1]=count+blocked[y*(w+1)+x+1];
            }
        }
    }
    static boolean dry(Tile t){
        Floor f=t.floor();
        return f.hasSurface()&&f.placeableOn&&!f.isDeep()&&f.damageTaken<=0;
    }
    private int cost(int x,int y,int radius){
        int left=x-radius,right=x+radius+1,top=(y-radius)*(w+1),bottom=(y+radius+1)*(w+1);
        return blocked[bottom+right]-blocked[bottom+left]-blocked[top+right]+blocked[top+left];
    }
    private int flip(int pos){return 2*mid-pos;}
    private int pair(){
        double best=Double.NEGATIVE_INFINITY,offset=random.nextDouble()*Math.PI;
        int result=-1,edge=margin+pad+1;
        for(int i=0;i<64;i++){
            double a=offset+i*Math.PI/64;
            for(int j=0;j<=7;j++){
                double r=.425-.025*j;
                int dx=(int)(Math.cos(a)*r*w),dy=(int)(Math.sin(a)*r*h);
                double distance=2*Math.hypot(dx,dy);
                if(distance<Math.max(60,.48*Math.min(w,h))||cx-Math.abs(dx)<edge||cy-Math.abs(dy)<edge||
                    cx+Math.abs(dx)>=w-edge||cy+Math.abs(dy)>=h-edge)continue;
                int l=cost(cx+dx,cy+dy,pad),rgt=cost(cx-dx,cy-dy,pad);
                // Penalize the worse site as well as the total excavation.
                double score=distance/Math.min(w,h)-(l+rgt+Math.max(l,rgt))/1800.0+random.nextDouble()*.055;
                if(score>best){best=score;result=mid+dy*w+dx;}
            }
        }
        if(result<0)throw new IllegalStateException("Insufficient duel spawn separation");
        return random.nextBoolean()?result:flip(result);
    }
    // If the midpoint is inside a rock mass or on an island, tie it into the
    // largest natural ground component too. A fully flooded map has no such tile.
    private int mainland(){
        int best=0,anchor=mid;
        int[] queue=new int[w*h];
        for(int i=0;i<open.length;i++)if(open[i]){
            int len=1,nearest=i;
            queue[0]=i;open[i]=false;
            for(int k=0;k<len;k++){
                int p=queue[k];
                if(distance(p,mid)<distance(nearest,mid))nearest=p;
                for(int d:steps)if(open[p+d]){
                    open[p+d]=false;queue[len++]=p+d;
                }
            }
            if(len>best){best=len;anchor=nearest;}
        }
        return anchor;
    }
    private int distance(int a,int b){return Math.abs(a%w-b%w)+Math.abs(a/w-b/w);}
    private static final class Node implements Comparable<Node>{
        final int p,g,f;
        Node(int p,int g,int f){this.p=p;this.g=g;this.f=f;}
        public int compareTo(Node other){return f!=other.f?Integer.compare(f,other.f):Integer.compare(other.g,g);}
    }
    // Four-neighbour A*. A mirrored pair pays for the obstacles on BOTH sides.
    // Every step costs at least 20. The extra charge favors natural valleys.
    private List<Integer> route(int end,boolean mirror){
        int[] dist=new int[w*h],prev=new int[w*h];
        Arrays.fill(dist,Integer.MAX_VALUE);dist[mid]=0;
        PriorityQueue<Node> q=new PriorityQueue<>();
        q.add(new Node(mid,0,0));
        while(!q.isEmpty()){
            Node n=q.poll();
            if(n.g!=dist[n.p])continue;
            if(n.p==end){
                List<Integer> route=new ArrayList<>();
                for(int p=end;;p=prev[p]){
                    route.add(p);
                    if(p==mid)return route;
                }
            }
            for(int d:steps){
                int p=n.p+d,x=p%w,y=p/w;
                if(x<margin+halfWidth||y<margin+halfWidth||x>=w-margin-halfWidth||y>=h-margin-halfWidth)continue;
                int cut=cost(x,y,halfWidth);
                if(mirror){
                    int mx=2*cx-x,my=2*cy-y;
                    if(mx<margin+halfWidth||my<margin+halfWidth||mx>=w-margin-halfWidth||my>=h-margin-halfWidth)continue;
                    cut+=cost(mx,my,halfWidth);
                }
                int next=n.g+20+cut;
                if(next>=dist[p])continue;
                dist[p]=next;prev[p]=n.p;q.add(new Node(p,next,next+20*distance(p,end)));
            }
        }
        throw new IllegalStateException("No route to duel center");
    }
    private void clear(int x,int y){
        Tile t=world.tile(x,y);
        if(t==null||x<margin||y<margin||x>=w-margin||y>=h-margin)return;
        if(t.build!=null)throw new IllegalStateException("Duel route would overwrite a building");
        if(t.block()!=Blocks.air)t.setBlock(Blocks.air);
        if(!dry(t))t.setFloor((Floor)Blocks.stone);
    }
    private void widen(int p){
        for(int dx=-halfWidth;dx<=halfWidth;dx++)for(int dy=-halfWidth;dy<=halfWidth;dy++)
            clear(p%w+dx,p/w+dy);
    }
    private void soften(int p){
        // Rounded shoulders outside the guaranteed 29x29 pad. Leave dry floors and ores intact.
        for(int side=0;side<4;side++){
            double phase=random.nextDouble()*Math.PI*2;
            for(int i=-pad;i<=pad;i++){
                int depth=(int)Math.round((3+1.5*Math.sin(phase+i*.43))*(1-i*i/(double)(pad*pad)));
                for(int j=1;j<=depth;j++){
                    int off=(side<2?1:-1)*(pad+j);
                    clear(p%w+(side%2==0?off:i),p/w+(side%2==0?i:off));
                }
            }
        }
    }
    void generate(Battle battle){
        int a=pair(),b=flip(a),anchor=mainland();
        List<Integer> road=route(a,true);
        for(int p:road){widen(p);widen(flip(p));}
        if(anchor!=mid)for(int p:route(anchor,false))widen(p);
        soften(a);soften(b);
        battle.land(world.tile(a%w,a/w),0,"shard",true);
        battle.land(world.tile(b%w,b/w),1,"shard",true);
        world.addDarkness(world.tiles);
        // Recheck actual placement rules after both cores and their protection radii exist.
        for(int p:road){
            check(p,a,Team.sharded);
            check(flip(p),b,Team.crux);
        }
    }
    private void check(int p,int start,Team team){
        if(Math.max(Math.abs(p%w-start%w),Math.abs(p/w-start/w))<=6)return;
        for(int dx=-halfWidth;dx<=halfWidth;dx++)for(int dy=-halfWidth;dy<=halfWidth;dy++){
            int x=p%w+dx,y=p/w+dy;
            Tile t=world.tile(x,y);
            if(t.block()!=Blocks.air||!dry(t)||!Build.validPlace(Blocks.conveyor,team,x,y,0,false))
                throw new IllegalStateException("Blocked duel approach at "+x+","+y);
        }
    }
}
