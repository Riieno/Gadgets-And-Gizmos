package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.lib.control.ControllerLinker;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import java.util.List;

// Carry the target database independently of the handheld linker.
public final class LinkerCassetteItem extends Item implements ControllerLinker{
    public LinkerCassetteItem(Properties properties){ super(properties); }

    @Override public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected){
        super.inventoryTick(stack, level, entity, slot, selected);
        ContraptionNetworkLinkerItem.observeInventory(stack, level, entity, slot);
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag){
        tooltip.add(Component.translatable("item.createthrusters.cassette.description").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.createthrusters.contraption_network_linker.tooltip.count",
                ContraptionNetworkLinkerData.readClientTargets(stack).size()).withStyle(ChatFormatting.DARK_GRAY));
    }
}
