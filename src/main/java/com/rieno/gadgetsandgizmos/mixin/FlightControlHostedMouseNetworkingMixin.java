package com.rieno.gadgetsandgizmos.mixin;

import com.rieno.gadgetsandgizmos.lib.physics.HostedBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

// Keep Flight Control's native mouse lease and rebase handshake for hosted controllers
@Pseudo
@Mixin(targets = "ace.flight.neoforge.FlightNetworkingNeoForge", remap = false)
public abstract class FlightControlHostedMouseNetworkingMixin{
    @WrapOperation(method = "lambda$handleSetMouseFlightTarget$0", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/Level;getBlockEntity(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/entity/BlockEntity;"))
    private static BlockEntity createThrusters$mouseTarget(Level level, BlockPos pos, Operation<BlockEntity> original){
        BlockEntity component = HostedBlockEntities.resolve(level, pos);
        return component == null ? original.call(level, pos) : component;
    }
}
