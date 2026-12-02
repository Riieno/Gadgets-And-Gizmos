package com.rieno.gadgetsandgizmos.neoforge.client;

import com.rieno.gadgetsandgizmos.content.GravitationalAttunementEnchantment;
import com.rieno.gadgetsandgizmos.lib.client.render.GuiTextureRegion;
import com.rieno.gadgetsandgizmos.lib.client.tooltip.EnchantedBookTooltips;
import com.rieno.gadgetsandgizmos.lib.client.ui.ItemSelectionConfigScreen;
import com.rieno.gadgetsandgizmos.lib.client.ui.PaintedListModal;
import com.rieno.gadgetsandgizmos.lib.client.ui.PaintedListModal.Region;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import java.util.Locale;

// Connect Gravitational Attunement's live key label and item eligibility to the shared item selection editor
public final class GravitationalAttunementClient{
    private GravitationalAttunementClient(){}

    public static void register(){
        var panel = texture("generic_modal", 280, 240, 0, 0, 280, 240);
        var row = texture("target_modal_entry", 200, 34, 0, 0, 200, 34);
        var layout = new PaintedListModal.Layout(new Region(4, 1, 258, 11), new Region(10, 28, 256, 184),
                new Region(264, 1, 10, 12), new Region(5, 227, 270, 11), new Region(267, 28, 3, 184), 3);
        var appearance = new PaintedListModal.Appearance(panel, row, layout,
                new PaintedListModal.Colors(0xA8000000, 0xFFFFFFFF, 0xFFAAAAAA, 0xFF303030, 0xFF404040, 0xFFE5BA64));
        ItemSelectionConfigScreen.register(GravitationalAttunementEnchantment.KEY.location(), new ItemSelectionConfigScreen.Appearance(
                Component.translatable("createthrusters.gravitational_attunement.configure"), Component.translatable("createthrusters.gravitational_attunement.selection_hint"),
                appearance, texture("target_modal_tick_cross", 32, 15, 17, 0, 15, 15),
                texture("target_modal_tick_cross", 32, 15, 0, 0, 15, 15), 62));
    }

    public static void tick(){
        if(CTActionKeys.GRAVITATIONAL_ATTUNEMENT_CONFIG.sample(true).wasPressed(1)) ItemSelectionConfigScreen.open(GravitationalAttunementEnchantment.KEY.location());
    }

    public static void tooltip(ItemTooltipEvent event){
        EnchantedBookTooltips.appendDescription(event.getItemStack(), GravitationalAttunementEnchantment.KEY,
                Component.translatable("enchantment.createthrusters.gravitational_attunement.desc").withStyle(ChatFormatting.GRAY), event.getToolTip());
        if(!GravitationalAttunementEnchantment.isConfigurableBoots(event.getItemStack())) return;
        event.getToolTip().add(Component.translatable("createthrusters.gravitational_attunement.configure_hint",
                Component.literal(CTActionKeys.GRAVITATIONAL_ATTUNEMENT_CONFIG.label().getString().toUpperCase(Locale.ROOT)).withStyle(ChatFormatting.YELLOW))
                .withStyle(ChatFormatting.GRAY));
    }

    private static GuiTextureRegion texture(String name, int width, int height, int u, int v, int drawWidth, int drawHeight){
        return new GuiTextureRegion(ResourceLocation.fromNamespaceAndPath("createthrusters", "textures/gui/modals/" + name + ".png"),
                width, height, u, v, drawWidth, drawHeight);
    }
}
