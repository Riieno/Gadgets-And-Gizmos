package com.rieno.gadgetsandgizmos.neoforge;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.content.ContraptionNetworkLinkerItem;
import com.rieno.gadgetsandgizmos.content.ShippingSchedulePilot;
import com.rieno.gadgetsandgizmos.lib.discovery.ControllerDiscoveryKind;
import com.rieno.gadgetsandgizmos.lib.discovery.ControllerDiscoveryService;
import com.rieno.gadgetsandgizmos.lib.discovery.INamedBlockEntity;
import com.rieno.gadgetsandgizmos.neoforge.network.ContraptionNetworkLinkerSnapshotPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.NameTagItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;


// Share ACC player lifecycle and linker interactions across distributions
public final class AccPlayerEvents{
    private AccPlayerEvents(){}
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           FUNCTIONS
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent evt){
        if(evt.getEntity() instanceof ServerPlayer player){
            com.rieno.gadgetsandgizmos.neoforge.AccSettingsSync.syncFeatureTogglesToPlayer(player);
            com.rieno.gadgetsandgizmos.neoforge.AccSettingsSync.syncGraphV2ThemeToPlayer(player);
        }
    }
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent evt){
        ContraptionNetworkLinkerSnapshotPayload.clearServerState(evt.getEntity().getUUID());
        if(com.rieno.gadgetsandgizmos.registry.CTBlocks.SHIP_CONTROL_MODULE != null)
            ShippingRouteOverlayService.forget(evt.getEntity().getUUID());
    }
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock evt){
        if(tryHandleLinkerFaceCapture(evt)) return;
        if(com.rieno.gadgetsandgizmos.registry.CTBlocks.SHIP_CONTROL_MODULE != null && ShippingSchedulePilot.tryInteract(evt)) return;
        if(!evt.getLevel().isClientSide) tryHandleSneakNameTagRename(evt);
    }
    public static void protectShippingPilots(LivingIncomingDamageEvent evt){
        if(com.rieno.gadgetsandgizmos.registry.CTBlocks.SHIP_CONTROL_MODULE != null && ShippingSchedulePilot.isPilot(evt.getEntity())
                && !(evt.getSource().getEntity() instanceof net.minecraft.world.entity.player.Player)) evt.setCanceled(true);
    }
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                            HELPERS
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    private static ControllerDiscoveryKind renameKind(BlockEntity target){
        if(target instanceof INamedBlockEntity) return ControllerDiscoveryKind.MACHINE;
        if(!com.rieno.gadgetsandgizmos.lib.compat.OptionalModules.isAvailable(
                "com.rieno.gadgetsandgizmos.lib.discovery.ControllerDiscoveryService")) return null;
        var node = ControllerDiscoveryService.classify(target, null, "world");
        return node == null || node.kind() == ControllerDiscoveryKind.UNKNOWN ? null : node.kind();
    }
    static boolean tryHandleLinkerFaceCapture(PlayerInteractEvent.RightClickBlock evt) {
        ItemStack held = evt.getItemStack();
        if(evt.getEntity() == null || !(held.getItem() instanceof ContraptionNetworkLinkerItem)){
            return false;
        }
        ContraptionNetworkLinkerItem linkerItem = (ContraptionNetworkLinkerItem) held.getItem();

        UseOnContext useContext = new UseOnContext(evt.getEntity(), evt.getHand(), evt.getHitVec());
        InteractionResult res = linkerItem.useOn(useContext);
        evt.setCancellationResult(res == InteractionResult.PASS ? InteractionResult.SUCCESS : res);
        evt.setCanceled(true);
        return true;
    }

    static boolean tryHandleSneakNameTagRename(PlayerInteractEvent.RightClickBlock evt) {
        if (evt.getEntity() == null) {
            return false;
        }
        ItemStack held = evt.getItemStack();
        if (!(held.getItem() instanceof NameTagItem) || !held.has(DataComponents.CUSTOM_NAME)) {
            return false;
        }

        BlockPos pos = evt.getPos();
        BlockEntity be = evt.getLevel().getBlockEntity(pos);
        if (be == null) {
            return false;
        }

        ControllerDiscoveryKind discoveryKind = renameKind(be);
        if (discoveryKind == null) {
            return false;
        }
        if (discoveryKind != ControllerDiscoveryKind.REDSTONE_LINK
            && discoveryKind != ControllerDiscoveryKind.WHEEL_MOUNT
            && !evt.getEntity().isCrouching()) {
            return false;
        }

        Component customName = held.get(DataComponents.CUSTOM_NAME);
        String name = customName != null ? customName.getString() : null;
        if (!com.rieno.gadgetsandgizmos.lib.discovery.BlockEntityNames.apply(be, name)) {
            return false;
        }

        if (!evt.getEntity().isCreative()) {
            held.shrink(1);
        }
        evt.getEntity().displayClientMessage(Component.translatable("createthrusters.text.renamed_to_1_s", (name == null ? "" : name)), true);
        evt.setCancellationResult(InteractionResult.SUCCESS);
        evt.setCanceled(true);
        return true;
    }
}
