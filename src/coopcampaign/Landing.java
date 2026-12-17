package coopcampaign;

import arc.files.Fi;
import mindustry.game.Team;
import mindustry.game.Teams.BlockPlan;
import mindustry.gen.Building;
import mindustry.io.SaveIO;
import mindustry.maps.SectorDamage;
import mindustry.type.Sector;
import mindustry.world.*;
import mindustry.world.blocks.power.PowerGraph;

import static mindustry.Vars.*;

/** Headless counterpart of the lost-sector branch in Control.playSector. */
final class Landing{
    private Landing(){}
    static void generate(Sector sector, Fi file){
        if(sector.save == null || sector.planet.clearSectorOnLose || Compat.clearOnLoss(sector)
            || sector.info.spawnPosition == 0 || !Compat.matches(sector)){
            world.loadSector(sector);
            return;
        }
        int spawnPos = sector.info.spawnPosition;
        Compat.restore(file,sector);
        Tile spawn = world.tile(spawnPos);
        if(spawn == null){
            logic.reset();
            world.loadSector(sector);
            return;
        }
        spawn.setBlock(sector.planet.defaultCore, state.rules.defaultTeam);
        SectorDamage.apply(1f);
        BlockPlan[] plans = state.rules.defaultTeam.data().plans.toArray(BlockPlan.class);
        Building[] survivors = state.rules.defaultTeam.data().buildings.toArray(Building.class);
        Building[] derelicts = Team.derelict.data().buildings.toArray(Building.class);
        logic.reset();
        Compat.regenerate(sector,spawnPos);
        for(Building b : Team.derelict.data().buildings.<Building>toArray(Building.class)) b.tile.remove();
        for(Building b : derelicts) place(b, Team.derelict);
        for(Building b : survivors){
            if(b.power != null){
                b.power.graph = new PowerGraph();
                b.power.links.clear();
            }
        }
        for(Building b : survivors) place(b,state.rules.defaultTeam);
        for(Building b : survivors) if(b.isValid()) b.updateProximity();
        for(BlockPlan plan : plans){
            Building b = world.build(plan.x,plan.y);
            if(b == null || b.block != Compat.block(plan) || b.tileX() != plan.x || b.tileY() != plan.y || b.team == state.rules.waveTeam){
                state.rules.defaultTeam.data().plans.add(plan);
            }
        }
    }
    private static void place(Building b, Team team){
        Tile tile = world.tile(b.tileX(),b.tileY());
        if(tile == null || tile.build != null || !Compat.canPlace(b,team)) return;
        if(team != Team.derelict) b.addPlan(false,true);
        tile.setBlock(b.block,team,b.rotation,() -> b);
        if(team != Team.derelict){
            b.changeTeam(Team.derelict);
            b.dropped();
        }
    }
}
