package com.rieno.gadgetsandgizmos.compat.computercraft;

import com.rieno.gadgetsandgizmos.compat.computercraft.api.GadgetsPeripheral;
import com.rieno.gadgetsandgizmos.compat.computercraft.api.PeripheralTypeDoc;
import com.rieno.gadgetsandgizmos.compat.computercraft.api.PeripheralDoc;
import com.rieno.gadgetsandgizmos.content.WorldHologramProjectorBlockEntity;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;

import java.util.Map;

// ComputerCraft marshals these server-thread snapshots as tables for JSON and websocket export
@PeripheralTypeDoc({"world_hologram_projector"})
public final class WorldHologramPeripheral extends GadgetsPeripheral<WorldHologramProjectorBlockEntity>{
    public WorldHologramPeripheral(WorldHologramProjectorBlockEntity target){ super(target, "world_hologram_projector"); }
    @PeripheralDoc(name = "getData", signature = "getData(): table", description = "Returns terrain, surface block states, living entities, sublevels, settings and observation timestamps. Unloaded chunks are omitted.")
    @LuaFunction(mainThread = true) public final Map<String, Object> getData() throws LuaException{ return requireTarget().surveyData(); }
    @PeripheralDoc(name = "getHeightmap", signature = "getHeightmap(): table", description = "Returns chunk tables containing world x,z column heights and observation ticks.")
    @LuaFunction(mainThread = true) public final Map<String, Object> getHeightmap() throws LuaException{ return requireTarget().survey().heightmap(); }
    @PeripheralDoc(name = "getBlockmap", signature = "getBlockmap(): table", description = "Returns the surface block registry ID, height and block-state properties for each surveyed column.")
    @LuaFunction(mainThread = true) public final Map<String, Object> getBlockmap() throws LuaException{ return requireTarget().survey().blockmap(); }
    @PeripheralDoc(name = "getEntities", signature = "getEntities(): table", description = "Returns living entities indexed by UUID with name, type, world position, velocity and health.")
    @LuaFunction(mainThread = true) public final Map<String, Object> getEntities() throws LuaException{ return requireTarget().survey().entityMap(); }
    @PeripheralDoc(name = "getSublevels", signature = "getSublevels(): table", description = "Returns nearby sublevels indexed by UUID, with world bounds, position, velocity and orientation quaternion x,y,z,w.")
    @LuaFunction(mainThread = true) public final Map<String, Object> getSublevels() throws LuaException{ return requireTarget().survey().sublevelMap(); }
    @PeripheralDoc(name = "getSubLevels", signature = "getSubLevels(): table", description = "Alias for getSublevels.")
    @LuaFunction(mainThread = true) public final Map<String, Object> getSubLevels() throws LuaException{ return getSublevels(); }
    @PeripheralDoc(name = "getChunkData", signature = "getChunkData(chunkX:number, chunkZ:number): table", description = "Returns one chunk's heightmap and blockmap for bounded websocket messages. An unavailable chunk returns loaded=false.")
    @LuaFunction(mainThread = true) public final Map<String, Object> getChunkData(int x, int z) throws LuaException{ return requireTarget().survey().chunkData(x, z); }
}
