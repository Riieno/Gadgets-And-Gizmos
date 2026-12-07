package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.lib.device.WirelessDevices;
import com.rieno.gadgetsandgizmos.lib.sound.WirelessSpeakerBlockEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import java.util.UUID;

public final class SpeakerItem extends BlockItem{
    public SpeakerItem(Block block, Properties properties){ super(block, properties); }
    @Override public void appendHoverText(ItemStack stack, TooltipContext ctx, java.util.List<Component> lines, TooltipFlag flags){
        super.appendHoverText(stack, ctx, lines, flags);
        lines.add(Component.translatable("createthrusters.text.speaker_bind_hint").withStyle(net.minecraft.ChatFormatting.GRAY));
        lines.add(Component.translatable("createthrusters.text.speaker_place_hint").withStyle(net.minecraft.ChatFormatting.GRAY));
        lines.add(Component.translatable("createthrusters.text.speaker_unbind_hint").withStyle(net.minecraft.ChatFormatting.GRAY));
    }
    public static boolean bind(Player player, UUID speakerId, UUID tabletId){
        if(player.level().isClientSide || player.getServer() == null) return false;
        boolean accepted = WirelessDevices.get(player.getServer()).bind(speakerId, tabletId, "createthrusters:speaker", "Speaker");
        player.displayClientMessage(Component.translatable(accepted ? "createthrusters.text.speaker_bound" : "createthrusters.text.device_limit"), true);
        return accepted;
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand){
        ItemStack stack = player.getItemInHand(hand);
        if(!player.isShiftKeyDown()) return super.use(level, player, hand);
        if(!level.isClientSide && player.getServer() != null){
            UUID id = WirelessSpeakerBlockEntity.itemId(stack);
            var store = WirelessDevices.get(player.getServer()); var device = id == null ? null : store.device(id);
            if(device != null) store.unbind(id, device.tabletId());
            player.displayClientMessage(Component.translatable("createthrusters.text.speaker_unbound"), true);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
