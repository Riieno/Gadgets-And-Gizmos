package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.lib.access.WorldAccessPolicy;
import com.rieno.gadgetsandgizmos.lib.geometry.ModelInsertionPose;
import com.rieno.gadgetsandgizmos.lib.geometry.ModelMountPose;
import com.rieno.gadgetsandgizmos.lib.inventory.SlotItemTransfers;
import com.rieno.gadgetsandgizmos.lib.physics.WorldSpaces;
import com.rieno.gadgetsandgizmos.lib.scm.ShipPermission;
import com.rieno.gadgetsandgizmos.lib.view.ViewInteractionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;

// Keep physical cassette access separate from controller menus and embedded compute-module slots.
public final class ControllerCassetteInteraction{
    private ControllerCassetteInteraction(){}

    public static InteractionResult interact(Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit){
        if(player.isSpectator() || !player.mayBuild()
                || !(level.getBlockEntity(pos) instanceof AnalogueContraptionControllerBlockEntity controller)
                || !(controller.getBlockState().getBlock() instanceof AnalogueContraptionControllerBlock block)) return InteractionResult.PASS;
        if(!controller.isControllerDataAvailable()){
            if(!level.isClientSide) player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    "createthrusters.controller.data_unavailable"), true);
            return InteractionResult.FAIL;
        }
        var held = player.getItemInHand(hand);
        if(held.is(Tags.Items.TOOLS_WRENCH) || held.getItem() instanceof ContraptionNetworkLinkerItem
                || held.getItem() instanceof ComputeModuleBlockItem) return InteractionResult.PASS;
        var installed = controller.getStoredLinker();
        boolean insert = installed.isEmpty() && held.getItem() instanceof LinkerCassetteItem;
        if(!insert && !(installed.getItem() instanceof LinkerCassetteItem)) return InteractionResult.PASS;

        var perspective = ViewInteractionContext.perspective(player);
        Vec3 eye = perspective == null ? player.getEyePosition() : perspective.pose().position();
        double range = perspective == null ? player.blockInteractionRange() : perspective.range();
        if(eye.distanceToSqr(WorldSpaces.toWorldPosition(controller, hit.getLocation())) > (range + .5D) * (range + .5D))
            return InteractionResult.PASS;
        Vec3 start = WorldSpaces.toLocalPosition(controller, eye).subtract(pos.getX(), pos.getY(), pos.getZ());
        Vec3 end = hit.getLocation().subtract(pos.getX(), pos.getY(), pos.getZ());
        if(insert){
            // A click on an embedded module still belongs to its own inventory.
            if(ComputeModuleBlockEntity.find(level, pos) != null
                    && block.getControllerShape(controller.getBlockState()).clip(start, end.add(end.subtract(start).normalize().scale(.001D)), BlockPos.ZERO) == null)
                return InteractionResult.PASS;
        }else if(!hitsCassette(controller, start, end)) return InteractionResult.PASS;

        if(player instanceof ServerPlayer server && (!WorldAccessPolicy.canAccessLocal(server, server.serverLevel(),
                WorldSpaces.containingId(controller), pos)
                || !ShipPermissions.allows(server, level, pos, ShipPermission.INTERACT))) return InteractionResult.FAIL;
        boolean changed = insert
                ? SlotItemTransfers.insertOne(controller.getLinkerSlotHandler(), 0, held, !player.isCreative(), level.isClientSide)
                : SlotItemTransfers.extractToPlayer(controller.getLinkerSlotHandler(), 0, player, level.isClientSide);
        return changed ? InteractionResult.sidedSuccess(level.isClientSide) : InteractionResult.FAIL;
    }

    private static boolean hitsCassette(AnalogueContraptionControllerBlockEntity controller, Vec3 start, Vec3 end){
        var state = controller.getBlockState();
        Direction normal = state.getValue(AnalogueContraptionControllerBlock.FACING);
        Direction forward = normal.getAxis().isVertical() ? state.getValue(AnalogueContraptionControllerBlock.HORIZONTAL_FACING) : Direction.UP;
        double offset = state.getValue(AnalogueContraptionControllerBlock.EMBEDDED_SLAB)
                ? state.getValue(AnalogueContraptionControllerBlock.MOUNT_OFFSET) / (double)ControllerEmbeddedMount.PIXELS_PER_BLOCK : 0;
        var mount = new ModelMountPose(normal, forward, offset);
        return ModelInsertionPose.hitsExposed(CassetteSlots.controllerSlot(controller), CassetteSlots.MODEL_BOUNDS,
                CassetteSlots.INSERTION, Direction.SOUTH, mount.toModel(start), mount.toModel(end));
    }
}
