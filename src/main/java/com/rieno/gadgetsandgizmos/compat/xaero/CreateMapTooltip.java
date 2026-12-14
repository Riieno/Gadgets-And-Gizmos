package com.rieno.gadgetsandgizmos.compat.xaero;

import com.simibubi.create.foundation.gui.RemovedGuiUtils;
import com.simibubi.create.infrastructure.config.AllConfigs;
import net.createmod.catnip.gui.element.BoxElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import xaero.lib.client.gui.widget.Tooltip;
import java.util.List;

/** Let Xaero schedule the hover, then draw it with Create's own tooltip renderer and configured colors. */
final class CreateMapTooltip extends Tooltip {
    private final List<Component> lines;
    CreateMapTooltip(List<Component> lines) {
        super(Component.empty());
        this.lines = List.copyOf(lines);
    }
    @Override public void drawBox(GuiGraphics graphics, int mouseX, int mouseY, int screenWidth, int screenHeight) {
        var config = AllConfigs.client();
        boolean customColors = config.overlayCustomColor.get();
        int background = customColors ? config.overlayBackgroundColor.get() : BoxElement.COLOR_VANILLA_BACKGROUND.getRGB();
        int top = customColors ? config.overlayBorderColorTop.get() : BoxElement.COLOR_VANILLA_BORDER.getFirst().getRGB();
        int bottom = customColors ? config.overlayBorderColorBot.get() : BoxElement.COLOR_VANILLA_BORDER.getSecond().getRGB();
        RemovedGuiUtils.drawHoveringText(graphics, lines, mouseX, mouseY, screenWidth, screenHeight,
                Math.min(300, Math.max(80, screenWidth - 24)), background, top, bottom, Minecraft.getInstance().font);
    }
    @Override public String getPlainText() { return String.join(" ", lines.stream().map(Component::getString).toList()); }
}
