package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.config.CTConfigs;
import com.rieno.gadgetsandgizmos.lib.item.ItemStorageData;
import com.rieno.gadgetsandgizmos.lib.item.RemovableItemStorage;
import com.rieno.gadgetsandgizmos.util.CTInteractionGestures;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import java.util.List;

// Edit targets through a removable cassette while keeping the legacy linker independent.
public final class NetworkLinkerItem extends ContraptionNetworkLinkerItem implements RemovableItemStorage{
    public NetworkLinkerItem(Properties properties){ super(properties); }
    @Override public boolean canInstallInController(){ return false; }
    @Override public ItemStack storageItem(ItemStack carrier){
        ItemStack storage = ItemStorageData.inserted(carrier);
        return storage.getItem() instanceof LinkerCassetteItem ? storage : ItemStack.EMPTY;
    }
    @Override public void storageItem(ItemStack carrier, ItemStack storage){
        if(storage.isEmpty() || storage.getItem() instanceof LinkerCassetteItem) ItemStorageData.insert(carrier, storage);
    }

    public static boolean canEdit(ItemStack stack){
        return CTConfigs.newControllerContentEnabled() && !ItemStorageData.resolve(stack).isEmpty();
    }

    private boolean ready(Player player, InteractionHand hand){
        if(CTInteractionGestures.shouldOpenConfigMenu(player) || canEdit(player.getItemInHand(hand))) return true;
        if(!player.level().isClientSide) player.displayClientMessage(Component.translatable(
                CTConfigs.newControllerContentEnabled() ? "item.createthrusters.network_linker.requires_cassette"
                        : "item.createthrusters.network_linker.disabled").withStyle(ChatFormatting.RED), true);
        return false;
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand){
        return ready(player, hand) ? super.use(level, player, hand) : InteractionResultHolder.fail(player.getItemInHand(hand));
    }
    @Override public InteractionResult useOn(UseOnContext context){
        return context.getPlayer() != null && ready(context.getPlayer(), context.getHand()) ? super.useOn(context) : InteractionResult.FAIL;
    }
    @Override public InteractionResult useOnContraptionDiagram(Entity diagram, SubLevel subLevel, Player player, InteractionHand hand){
        return ready(player, hand) ? super.useOnContraptionDiagram(diagram, subLevel, player, hand) : InteractionResult.FAIL;
    }
    @Override public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected){
        if(!storageItem(stack).isEmpty()) super.inventoryTick(stack, level, entity, slot, selected);
    }
    @Override protected void openConfiguration(Level level, Player player, InteractionHand hand, ItemStack stack){
        if(player instanceof ServerPlayer serverPlayer){
            serverPlayer.openMenu(new SimpleMenuProvider((id, inventory, user) -> new NetworkLinkerMenu(id, inventory, hand),
                    stack.getHoverName()), buffer -> buffer.writeEnum(hand));
        }
    }
    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag){
        if(storageItem(stack).isEmpty()) tooltip.add(Component.translatable("item.createthrusters.network_linker.requires_cassette").withStyle(ChatFormatting.GRAY));
        else super.appendHoverText(stack, context, tooltip, flag);
    }
}
