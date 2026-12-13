package com.rieno.gadgetsandgizmos.content.advanced;

import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerBlockEntity;
import com.rieno.gadgetsandgizmos.content.ShipPermissions;
import com.rieno.gadgetsandgizmos.lib.access.WorldAccessPolicy;
import com.rieno.gadgetsandgizmos.lib.control.ComputeResources;
import com.rieno.gadgetsandgizmos.lib.physics.WorldSpaces;
import com.rieno.gadgetsandgizmos.lib.scm.ShipPermission;
import com.rieno.gadgetsandgizmos.lib.script.ScriptFileService;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// Authorize compute media through the ACC's live physical and linker connections
public final class AccComputeStorage{
    private AccComputeStorage(){}
    public static Map<String, ScriptFileService.Root> roots(AdvancedContraptionControllerBlockEntity controller, ServerPlayer player) throws IOException{
        var level = controller.getLevel();
        if(level == null || level.getServer() == null) return Map.of();
        Map<String, ScriptFileService.Root> roots = new LinkedHashMap<>();
        com.rieno.gadgetsandgizmos.lib.script.ScriptFileStorage rom = net.neoforged.fml.ModList.get().isLoaded("computercraft")
                ? com.rieno.gadgetsandgizmos.lib.compat.computercraft.ComputerCraftRomStorage.create(level.getServer())
                : new com.rieno.gadgetsandgizmos.lib.script.ScriptResourceStorage(level.getServer().getResourceManager(),
                        net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("computercraft", "lua/rom"));
        roots.put("rom", new ScriptFileService.Root("ROM (addon templates)", rom));
        for(var volume : controller.getComputeBudget().volumes(level.getServer(), volumes(controller, player))) roots.put("compute:" + volume.id(), new ScriptFileService.Root(volume.label(),
                new com.rieno.gadgetsandgizmos.lib.script.ScriptMountedStorage(volume.storage()).mount("rom", rom),
                List.of(new ScriptFileService.Folder(volume.label(), ""))));
        return roots;
    }
    public static List<ComputeResources.Volume> volumes(AdvancedContraptionControllerBlockEntity controller, ServerPlayer player) throws IOException{
        var level = controller.getLevel();
        if(level == null || level.getServer() == null) return List.of();
        return ComputeResources.volumes(level.getServer(), () -> controller.getComputeModules().stream().filter(module ->
                module instanceof BlockEntity entity && entity.getLevel() != null
                        && WorldAccessPolicy.canAccessLocal(player, player.serverLevel(), WorldSpaces.containingId(entity), entity.getBlockPos())
                        && ShipPermissions.allows(player, entity.getLevel(), entity.getBlockPos(), ShipPermission.INTERACT)).toList());
    }
    public static CompoundTag handle(AdvancedContraptionControllerBlockEntity controller, ServerPlayer player, CompoundTag request){
        try{
            var roots = roots(controller, player);
            if(request.getString("Action").equals("catalog")) return ScriptFileService.catalog(roots);
            if(request.getString("Action").startsWith("preview")) return com.rieno.gadgetsandgizmos.lib.script.ScriptFilePreviews.handle(
                    controller, player, request, roots, (id, storage) -> AccLuaHost.preview(controller, id,
                            new com.rieno.gadgetsandgizmos.lib.script.ScriptAvailableStorage(storage, () -> !controller.isRemoved()
                                    && WorldAccessPolicy.canAccessLocal(player, player.serverLevel(), WorldSpaces.containingId(controller), controller.getBlockPos())
                                    && ShipPermissions.allows(player, controller, ShipPermission.INTERACT))),
                    result -> com.rieno.gadgetsandgizmos.neoforge.network.CTPayloadTransfers.CHANNEL.sendToPlayer(player,
                            new com.rieno.gadgetsandgizmos.neoforge.network.AdvancedControllerFilesPayload(
                                    com.rieno.gadgetsandgizmos.lib.menuconfig.MenuConfigTarget.of(controller.getBlockPos(), WorldSpaces.containingId(controller)), result)), () -> {});
            if(request.getString("Action").equals("reveal")){
                if(player.server.isDedicatedServer() || !player.server.isSingleplayerOwner(player.getGameProfile()))
                    throw new IOException("File explorer is available to the single-player host only");
                return ScriptFileService.reveal(roots, request);
            }
            return ScriptFileService.handle(roots, request);
        }catch(IOException | IllegalArgumentException ex){
            var result = request.copy(); result.putBoolean("Success", false); result.putString("Message", ex.getMessage()); return result;
        }
    }
}
