package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.lib.item.HeldItemStorageMenu;
import com.rieno.gadgetsandgizmos.registry.CTMenuTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;

public final class NetworkLinkerMenu extends HeldItemStorageMenu{
    public static final int WIDTH = 246, HEIGHT = 225;
    public static final Layout LAYOUT = new Layout(65, 49, 35, 142, 200);
    public NetworkLinkerMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buffer){ this(id, inventory, buffer.readEnum(InteractionHand.class)); }
    public NetworkLinkerMenu(int id, Inventory inventory, InteractionHand hand){
        super(CTMenuTypes.NETWORK_LINKER.get(), id, inventory, hand, stack -> stack.getItem() instanceof LinkerCassetteItem, LAYOUT);
    }
    @Override protected void storageChanged(net.minecraft.world.item.ItemStack storage){
        if(storage.isEmpty() || inventory.player.level().isClientSide) return;
        ContraptionNetworkLinkerData.ensureStoredIdentity(storage);
        if(inventory.player instanceof net.minecraft.server.level.ServerPlayer player)
            com.rieno.gadgetsandgizmos.neoforge.network.ContraptionNetworkLinkerSnapshotPayload.sendIfChanged(player, storage);
    }
}
