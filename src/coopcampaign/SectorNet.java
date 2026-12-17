package coopcampaign;

import arc.util.*;
import mindustry.gen.*;
import mindustry.net.*;
import java.lang.reflect.Field;
import java.util.*;
import static mindustry.Vars.*;

/** Route before Packet.handled() resolves local entity IDs. Keep every connection on the original socket. */
final class SectorNet extends Net{
    final Net base;
    final Parallel multi;
    final Map<Class<?>,Field> payloads=new HashMap<>();
    SectorNet(Net orig,Parallel hub){
        super(Reflect.get(Net.class,orig,"provider"));
        base=orig;multi=hub;
    }
    @Override public boolean active(){return base.active();}
    @Override public boolean server(){return base.server();}
    @Override public boolean client(){return base.client();}
    @Override public void closeServer(){multi.shutdown();base.closeServer();}
    @Override public void dispose(){multi.shutdown();base.dispose();}
    @Override public void reset(){multi.shutdown();base.reset();}
    @Override public Iterable<NetConnection> getConnections(){return base.getConnections();}
    @Override public void send(Object obj,boolean reliable){sendExcept(null,obj,reliable);}
    @Override public void sendExcept(NetConnection except,Object obj,boolean reliable){
        for(NetConnection c:base.getConnections())if(c!=except && !multi.moved.containsKey(c))c.send(obj,reliable);
    }
    public void send(Object obj,Iterable<NetConnection> peers,boolean reliable){
        for(NetConnection c:peers)if(!multi.moved.containsKey(c))c.send(obj,reliable);
    }
    @Override public void handleServerReceived(NetConnection c,Packet packet){
        Parallel.Visit visit=multi.moved.get(c);
        if(visit==null){
            if(packet instanceof Packets.ConnectPacket){
                Packets.ConnectPacket info=(Packets.ConnectPacket)packet;
                for(NetConnection away:multi.moved.keySet()){
                    if(Objects.equals(away.uuid,info.uuid) || Objects.equals(away.usid,info.usid)){
                        c.kick(Packets.KickReason.idInUse);return;
                    }
                }
                int cap=netServer.admins.getPlayerLimit();
                if(cap>0 && multi.count()>=cap && !netServer.admins.isAdmin(info.uuid,info.usid)){
                    c.kick(Packets.KickReason.playerLimit);return;
                }
            }
            base.handleServerReceived(c,packet);return;
        }
        if(packet instanceof Packets.Disconnect){
            multi.detach(c);base.handleServerReceived(c,packet);return;
        }
        if(c.kicked||c.hasDisconnected||!c.hasConnected||c.player==null)return;
        String kind=packet.getClass().getSimpleName();
        if(kind.equals("MenuChooseCallPacket") || kind.equals("ServerPacketReliableCallPacket")){
            multi.refresh(c);
            multi.scope(visit.room.sector,()->base.handleServerReceived(c,packet));return;
        }
        if(!packet.getClass().getName().startsWith("mindustry.gen.") || kind.equals("AdminRequestCallPacket"))return;
        try{
            Field f=payloads.get(packet.getClass());
            if(f==null){f=packet.getClass().getDeclaredField("DATA");f.setAccessible(true);payloads.put(packet.getClass(),f);}
            byte[] bytes=(byte[])f.get(packet);
            visit.room.queue("input",visit.id,Net.getPacketId(packet),bytes);
        }catch(ReflectiveOperationException e){throw new IllegalStateException("Sector input "+kind,e);}
    }
}
