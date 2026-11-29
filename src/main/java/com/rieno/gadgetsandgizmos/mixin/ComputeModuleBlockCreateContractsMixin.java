package com.rieno.gadgetsandgizmos.mixin;

import com.rieno.gadgetsandgizmos.content.ComputeModuleBlock;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;

// Attach Create wrench pickup to the neutral module only when Create is installed
@Mixin(ComputeModuleBlock.class)
public abstract class ComputeModuleBlockCreateContractsMixin implements IWrenchable{
    @Override public InteractionResult onSneakWrenched(BlockState state, UseOnContext ctx){
        InteractionResult res = ((ComputeModuleBlock)(Object)this).sneakWrench(state, ctx,
                () -> IWrenchable.playRemoveSound(ctx.getLevel(), ctx.getClickedPos()));
        return res != InteractionResult.PASS ? res : IWrenchable.super.onSneakWrenched(state, ctx);
    }
}
