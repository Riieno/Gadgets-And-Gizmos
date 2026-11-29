package com.rieno.gadgetsandgizmos.content;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

// Place advanced controllers through the shared controller item behavior
public class AdvancedContraptionControllerBlockItem extends AnalogueContraptionControllerBlockItem {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Place above a packed SCM and compute pair instead of capturing the module as a target
    @Override
    public net.minecraft.world.InteractionResult useOn(net.minecraft.world.item.context.UseOnContext ctx){
        var support = ctx.getLevel().getBlockState(ctx.getClickedPos());
        if(support.getBlock() instanceof com.rieno.gadgetsandgizmos.lib.control.ComputerMountSurface surface
                && surface.computerMountHeight(support) == 16 && ctx.getClickedFace() == surface.computerFace(support))
            return place(new net.minecraft.world.item.context.BlockPlaceContext(ctx));
        return super.useOn(ctx);
    }

    // Initialize the advanced contraption controller block item
    public AdvancedContraptionControllerBlockItem(Block block, Item.Properties properties) {
        super(block, properties);
    }
}
