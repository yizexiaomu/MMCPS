package coopcampaign;

import arc.*;
import arc.util.*;
import arc.util.io.PropertiesUtils;

import mindustry.mod.Plugin;
import mindustry.server.ServerControl;
import java.io.*;
import java.nio.charset.StandardCharsets;
import static mindustry.Vars.*;

/** Loads on the stock dedicated server. No engine classes or patched launcher in this JAR. */
public final class CampaignPlugin extends Plugin{
    public CampaignPlugin(){
        if(!headless) return;
        // Vanilla headless skips locale loading. Seed names before base content is built.
        try(InputStream in=getClass().getResourceAsStream("/coopcampaign/bundle_zh_CN.properties")){
            if(in!=null) PropertiesUtils.load(Core.bundle.getProperties(),new InputStreamReader(in,StandardCharsets.UTF_8));
        }catch(IOException e){Log.err(e);}
    }
    @Override public void init(){
        if(!headless) return;
        ServerControl server = null;
        for(ApplicationListener listener : Core.app.getListeners()){
            if(listener instanceof ServerControl) server = (ServerControl)listener;
        }
        if(server == null){ Log.err("Coop Campaign requires a dedicated server."); return; }
        CampaignServer campaign=new CampaignServer(server);
        Core.app.addListener(campaign);
        CampaignClock.install(campaign);
        Log.info("Coop Campaign 0.1.2-dev | Mindustry @ | active. Type campaign to start or resume.",mindustry.core.Version.buildString());
    }
}
