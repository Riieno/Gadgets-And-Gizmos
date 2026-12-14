package com.rieno.gadgetsandgizmos.compat.xaero;

import com.mojang.math.Axis;
import com.rieno.gadgetsandgizmos.neoforge.client.ClientShipMap;
import com.simibubi.create.foundation.gui.AllGuiTextures;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import xaero.map.gui.TooltipButton;
import java.util.List;

/** Create's overlay switch, with the ship icon and local account preference. */
final class ShipNetworkOverlayButton extends TooltipButton {
    ShipNetworkOverlayButton() {
        super(3, 46, AllGuiTextures.TRAINMAP_TOGGLE_PANEL.getWidth(), AllGuiTextures.TRAINMAP_TOGGLE_PANEL.getHeight(),
                Component.translatable("createthrusters.ship_network_overlay"),
                button -> ClientShipMap.toggleOverlay(), ShipNetworkOverlayButton::tooltip);
    }
    private static CreateMapTooltip tooltip() {
        return new CreateMapTooltip(List.of(
                Component.translatable("createthrusters.ship_network_overlay").withStyle(ChatFormatting.GOLD),
                Component.translatable(ClientShipMap.overlayEnabled() ? "options.on" : "options.off").withStyle(ChatFormatting.AQUA),
                Component.translatable("createthrusters.ship_network_overlay.description").withStyle(ChatFormatting.GRAY)));
    }
    @Override public Component getMessage() {
        return Component.translatable("createthrusters.ship_network_overlay").append(": ")
                .append(Component.translatable(ClientShipMap.overlayEnabled() ? "options.on" : "options.off"));
    }
    @Override public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int x = getX(), y = getY();
        AllGuiTextures.TRAINMAP_TOGGLE_PANEL.render(graphics, x, y);
        // Replace the train glyph inside the existing Create backplate.
        graphics.fill(x + 2, y + 2, x + 17, y + 12, 0xFF171711);
        var pose = graphics.pose();
        pose.pushPose(); pose.translate(x + 9, y + 7, 1);
        pose.mulPose(Axis.ZP.rotationDegrees(-90)); pose.scale(.75F, .75F, 1);
        graphics.blit(XaeroShipMap.AIRSHIP_ICON, -8, -8, 0, 0, 16, 16, 16, 16);
        pose.popPose();
        (ClientShipMap.overlayEnabled() ? AllGuiTextures.TRAINMAP_TOGGLE_ON : AllGuiTextures.TRAINMAP_TOGGLE_OFF)
                .render(graphics, x + 18, y + 3);
        if (isHoveredOrFocused()) graphics.renderOutline(x, y, width, height, 0x88FFFFFF);
    }
}
