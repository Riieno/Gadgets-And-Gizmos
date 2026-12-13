package com.rieno.gadgetsandgizmos.mixin;

import com.rieno.gadgetsandgizmos.content.AnalogueContraptionControllerBlock;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import org.spongepowered.asm.mixin.Mixin;

// Keep Create wrench behavior available without making it part of the common block hierarchy
@Mixin(AnalogueContraptionControllerBlock.class)
public abstract class DirectionalBlockCreateContractsMixin implements IWrenchable{
    @Override
    public net.minecraft.world.InteractionResult onSneakWrenched(net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.item.context.UseOnContext ctx){
        return ((AnalogueContraptionControllerBlock)(Object)this).sneakWrench(ctx,
                () -> IWrenchable.playRemoveSound(ctx.getLevel(), ctx.getClickedPos()));
    }
}
