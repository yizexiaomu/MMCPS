package coopcampaign;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Main-thread transaction scope. Workers serialize concurrently, then resume before fsync. */
final class SectorBatch implements AutoCloseable{
    final List<Room> members=new ArrayList<>();
    SectorBatch(Collection<Room> selected){
        try{
            for(Room r:new LinkedHashSet<>(selected)){
                if(r.failed)throw new IllegalStateException("Unavailable "+r.name);
                r.hold();members.add(r);
            }
            for(Room r:members)r.fence();
        }catch(RuntimeException ex){close();throw ex;}
    }
    void stage(Path d,boolean pvp)throws IOException{
        Map<Room,Future<Object>> writes=new LinkedHashMap<>();
        for(Room r:members)writes.put(r,r.submit("save"));
        for(Room r:members){
            try{
                Object meta=r.await(writes.get(r),"save");
                if(!pvp)r.applyMeta(meta);
                Path target=pvp?r.campaign.war.worldFile(r.sector):r.campaign.file(r.sector).file().toPath();
                Files.copy(r.stage,d.resolve(target.getFileName()));
                r.lastSnapshot=arc.util.Time.millis();
            }catch(RuntimeException ex){r.failed=true;throw new IOException("Sector snapshot "+r.name,ex);}
        }
    }
    public void close(){for(Room r:members)r.release();members.clear();}
}
