package com.rieno.gadgetsandgizmos.mixin;

import com.rieno.gadgetsandgizmos.content.ComputeModuleBlockEntity;
import com.rieno.gadgetsandgizmos.lib.interaction.BlockHoverDetails;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.equipment.goggles.GogglesItem;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;

// Keep Create equipment contracts outside the module's common class hierarchy
@Mixin(ComputeModuleBlockEntity.class)
public abstract class ComputeModuleCreateContractsMixin implements IHaveGoggleInformation, BlockHoverDetails{
    @Override public boolean hoverDetailsInEquipment(Player player){
        return GogglesItem.isWearingGoggles(player);
    }
}
