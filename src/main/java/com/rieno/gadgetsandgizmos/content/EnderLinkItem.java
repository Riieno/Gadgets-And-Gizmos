package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.lib.control.DimensionalLinkUpgrade;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import java.util.List;

// Removable dimensional access media; power and cluster ownership are handled by the library
public final class EnderLinkItem extends Item implements DimensionalLinkUpgrade{
    public EnderLinkItem(Properties properties){ super(properties); }
    public static int energyPerTick(){
        return com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER_SPEC.isLoaded()
                ? com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER.enderLinkFePerTick.get()
                : com.rieno.gadgetsandgizmos.lib.control.ComputeDimensionalLinks.ENERGY_PER_TICK;
    }
    @Override public boolean enabled(){ return com.rieno.gadgetsandgizmos.registry.CTFeatureToggles.isItemEnabled("ender_link"); }
    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag){
        super.appendHoverText(stack, context, lines, flag);
        lines.add(Component.translatable("item.createthrusters.ender_link.description").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.createthrusters.ender_link.sublevels").withStyle(ChatFormatting.RED));
        lines.add(Component.translatable("item.createthrusters.ender_link.power", energyPerTick()).withStyle(ChatFormatting.DARK_GRAY));
    }
}
