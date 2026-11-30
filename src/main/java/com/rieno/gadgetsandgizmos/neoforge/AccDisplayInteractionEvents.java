package com.rieno.gadgetsandgizmos.neoforge;

import com.rieno.gadgetsandgizmos.content.AccDisplayBlock;
import com.rieno.gadgetsandgizmos.lib.view.ViewInteractionContext;
import com.rieno.gadgetsandgizmos.lib.view.ViewReference;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import com.rieno.gadgetsandgizmos.lib.compat.OptionalSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

// Keep empty-hand screen controls safe from creative and survival block damage
@OptionalSubscriber(modid = "createthrusters", inferDependencies = false)
public final class AccDisplayInteractionEvents{
    private AccDisplayInteractionEvents(){}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void attack(PlayerInteractEvent.LeftClickBlock event){
        if(!event.getEntity().getMainHandItem().isEmpty()) return;
        var display = AccDisplayBlock.findDisplay(event.getLevel(), event.getPos());
        if(display == null || event.getFace() != display.getBlockState().getValue(AccDisplayBlock.FACING)) return;
        if(display.getBlockState().getBlock() instanceof com.rieno.gadgetsandgizmos.content.AccDisplaySlabBlock
                && event.getEntity().pick(event.getEntity().blockInteractionRange(), 1, false) instanceof net.minecraft.world.phys.BlockHitResult hit
                && !com.rieno.gadgetsandgizmos.content.AccDisplaySlabBlock.screenHit(display, hit)) return;
        event.setCanceled(true);
        if(event.getLevel().isClientSide || event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START) return;
        var target = ViewInteractionContext.pick(event.getEntity());
        if(target != null && target.reference().equals(ViewReference.of(display)))
            display.interact(event.getEntity(), target.localHit(event.getLevel()), 0);
    }
}
