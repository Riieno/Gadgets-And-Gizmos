package com.rieno.gadgetsandgizmos.content;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.simibubi.create.content.trains.schedule.ScheduleItem;
import com.rieno.gadgetsandgizmos.lib.create.schedule.ScheduleDestinationProvider;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

// Add addon schedule instructions to the standard Shipping schedule tooltip
public class ShippingScheduleItem extends ScheduleItem implements ScheduleDestinationProvider {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the shipping schedule item
    public ShippingScheduleItem(Item.Properties properties) {
        super(properties);
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Supply Ship Docks to the library's Create schedule autocomplete
    @Override
    public List<Destination> scheduleDestinations(ServerPlayer player, ItemStack schedule){
        return ShipDockRegistry.get(player.serverLevel().getServer())
                .allIn(player.serverLevel().dimension().location()).stream()
                .map(dock -> new Destination(dock.name(), (int)Math.min(Integer.MAX_VALUE,
                        dock.worldPosition().distanceTo(player.position())))).toList();
    }

    // Add the hover text
    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext ctx,
                                List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, ctx, tooltip, flag);
        CTTooltipHelper.addCreateDescription(this, tooltip);
        var schedule = getSchedule(ctx.registries(), stack);
        ShippingAutoRefuelSettings settings = ShippingAutoRefuelSettings.fromSchedule(schedule);
        if (settings.enabled()) {
            tooltip.add(Component.translatable("createthrusters.text.auto_refuel_below_1_s_at_2_s", settings.thresholdPercent(), settings.dockFilter()).withStyle(ChatFormatting.GREEN));
            tooltip.add(Component.translatable("createthrusters.text.the_first_manifest_instruction_is_active_for_the_full_schedule")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
