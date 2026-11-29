package com.rieno.gadgetsandgizmos.compat.computercraft;

import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerBlockEntity;
import com.rieno.gadgetsandgizmos.lib.compat.computercraft.ComputerScriptHost;
import com.rieno.gadgetsandgizmos.lib.compat.computercraft.ComputerCraftScriptSession;
import com.rieno.gadgetsandgizmos.lib.script.ScriptTerminal;
import dan200.computercraft.api.filesystem.WritableMount;
import dan200.computercraft.api.peripheral.IPeripheral;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

// Bind ACC ownership and targets to the shared optional native CC runtime
public final class ComputerCraftLuaComputer extends ComputerCraftScriptSession{
    public ComputerCraftLuaComputer(AdvancedContraptionControllerBlockEntity controller, UUID id){
        this(controller, id, null);
    }

    public ComputerCraftLuaComputer(AdvancedContraptionControllerBlockEntity controller, UUID id, WritableMount mount){
        super(new ComputerScriptHost(){
            @Override public MinecraftServer server(){ return controller.getLevel().getServer(); }
            @Override public Level level(){ return controller.getLevel(); }
            @Override public Vec3 worldPosition(){
                return com.rieno.gadgetsandgizmos.lib.physics.WorldSpaces.projectOut(level(),
                        com.rieno.gadgetsandgizmos.lib.physics.WorldSpaces.toWorldPosition(controller,
                                Vec3.atCenterOf(controller.getBlockPos())));
            }
            @Override public java.util.List<com.rieno.gadgetsandgizmos.lib.control.ComputeResources.Volume> media() throws java.io.IOException{ return controller.getComputeVolumes(); }
            @Override public IPeripheral peripheral(){ return new AdvancedContraptionControllerPeripheral(controller); }
            @Override public boolean canAccess(ServerPlayer player){
                return com.rieno.gadgetsandgizmos.content.ShipPermissions.allows(player, controller,
                        com.rieno.gadgetsandgizmos.lib.scm.ShipPermission.INTERACT)
                        && com.rieno.gadgetsandgizmos.lib.access.WorldAccessPolicy.canAccessLocal(player, player.serverLevel(),
                        com.rieno.gadgetsandgizmos.compat.simulated.SimulatedHelper.getContainingSubLevelId(controller), controller.getBlockPos());
            }
            @Override public void publishMonitor(String name, UUID session, ScriptTerminal frame){
                var target = ComputerCraftPeripheralBridge.of(controller).terminalTarget(name);
                if(target == null) return;
                com.rieno.gadgetsandgizmos.lib.script.ScriptTerminalFrames.publish(server(), target, session, frame);
// Consumer integration: addon_ComputerCraftLuaComputer_1
if(target instanceof com.rieno.gadgetsandgizmos.content.AccDisplayBlockEntity display) display.queueDisplayRefresh();

if(target instanceof com.rieno.gadgetsandgizmos.content.UniversalDisplayAdapterBlockEntity adapter) adapter.queueComputerCraftFrame();
// End consumer integration: addon_ComputerCraftLuaComputer_1

            }
        }, id, mount);
    }

    // Let LuaJ use native addon calls without moving player code out of the selected interpreter
    public static com.rieno.gadgetsandgizmos.lib.script.ScriptHost luaJHost(AdvancedContraptionControllerBlockEntity controller,
            UUID id, com.rieno.gadgetsandgizmos.lib.script.ScriptHost fallback){
        var bridge = ComputerCraftPeripheralBridge.of(controller);
        return new com.rieno.gadgetsandgizmos.lib.compat.computercraft.ComputerCraftLuaJHost(fallback, id,
                () -> (net.minecraft.server.level.ServerLevel)controller.getLevel(),
                () -> com.rieno.gadgetsandgizmos.lib.physics.WorldSpaces.toWorldPosition(controller,
                        net.minecraft.world.phys.Vec3.atCenterOf(controller.getBlockPos())),
                new AdvancedContraptionControllerPeripheral(controller), () -> { bridge.hub.refresh(); return bridge.hub.devices(); });
    }

    // Read completion metadata through the same hub used by peripheral.wrap
    public static List<com.rieno.gadgetsandgizmos.lib.script.ScriptPeripheral> peripherals(AdvancedContraptionControllerBlockEntity controller){
        var bridge = ComputerCraftPeripheralBridge.of(controller); bridge.hub.refresh(); return bridge.hub.catalog();
    }

    public static net.minecraft.nbt.CompoundTag peripheralCatalog(AdvancedContraptionControllerBlockEntity controller){
        var bridge = ComputerCraftPeripheralBridge.of(controller);
        bridge.hub.refresh();
        var tag = new net.minecraft.nbt.CompoundTag(); var peripherals = new net.minecraft.nbt.ListTag(); var targets = new net.minecraft.nbt.ListTag();
        bridge.hub.catalog().forEach(peripheral -> peripherals.add(peripheral.toTag()));

        bridge.selections.values().forEach(target -> targets.add(target.toTag()));
        tag.put("Peripherals", peripherals); tag.put("Targets", targets); return tag;
    }

}
