package com.rieno.gadgetsandgizmos.mixin;

import com.rieno.gadgetsandgizmos.lib.kinetics.BearingAttachments;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// The displaced control marker has no visible or selectable block at the child's offset
@Mixin(targets = "dev.simulated_team.simulated.content.blocks.swivel_bearing.link_block.SwivelBearingPlateBlock", remap = false)
public abstract class SwivelBearingLinkShapeMixin{
    @ModifyArg(method = "<init>", at = @At(value = "INVOKE", target = "Lcom/simibubi/create/content/kinetics/base/DirectionalKineticBlock;<init>(Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;)V"), index = 0)
    private static BlockBehaviour.Properties createthrusters$dynamicShape(BlockBehaviour.Properties properties){ return properties.dynamicShape(); }
    @Inject(method = {"getShape", "getCollisionShape"}, at = @At("HEAD"), cancellable = true)
    private void createthrusters$hiddenLink(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context, CallbackInfoReturnable<VoxelShape> ci){
        if(BearingAttachments.linkAnchored(level.getBlockEntity(pos))) ci.setReturnValue(Shapes.empty());
    }
}
