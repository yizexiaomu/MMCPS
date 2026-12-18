package coopcampaign;

import java.util.Locale;
import static mindustry.Vars.*;
import mindustry.gen.Groups;

/** Single writer. The coordinator reads one immutable sample, never live entities. */
final class SectorMeter{
    private long start=System.nanoTime(),busy,peak;
    private int frames;
    double load,tps,average;
    private volatile String line="…";
    void frame(long now,long elapsed){
        frames++;busy+=elapsed;peak=Math.max(peak,elapsed);
        long window=now-start;
        if(window<1_000_000_000L)return;
        int buildings=0;
        for(mindustry.game.Teams.TeamData team:state.teams.getActive())buildings+=team.buildings.size;
        tps=state.isPaused()?0d:frames*1e9/window;average=busy/1e6/frames;load=(double)busy/window;
        line=String.format(Locale.ROOT,"%.1f TPS · %.2f / %.2f ms · U %d · B %d",
            state.isPaused()?0d:frames*1e9/window,busy/1e6/frames,peak/1e6,Groups.unit.size(),buildings);
        start=now;busy=peak=frames=0;
    }
    String text(){return line;}
}
