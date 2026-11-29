package com.rieno.gadgetsandgizmos.neoforge.client;

import com.rieno.gadgetsandgizmos.lib.client.render.GuiTextureRegion;
import com.rieno.gadgetsandgizmos.lib.client.ui.PaintedEditableListModal;
import com.rieno.gadgetsandgizmos.lib.client.ui.PaintedEditableListModal.Placement;
import com.rieno.gadgetsandgizmos.lib.client.ui.PaintedListModal;
import com.rieno.gadgetsandgizmos.lib.client.ui.PaintedListModal.Region;
import net.minecraft.resources.ResourceLocation;

// The bound headwear list uses the generic modal, target entries and the linker rename and remove buttons
final class CTBoundHeadwearModalAppearance{
    private CTBoundHeadwearModalAppearance(){}

    static final PaintedEditableListModal.Appearance DEFAULT = new PaintedEditableListModal.Appearance(
            modal("generic_modal", 280, 240, 0, 0, 280, 240), modal("target_modal_entry", 200, 34, 0, 0, 200, 34),
            linker(16, 240), linker(0, 240), modal("target_modal_tick_cross", 32, 15, 0, 0, 15, 15),
            new PaintedEditableListModal.Layout(new Region(4, 1, 258, 11), new Region(10, 23, 260, 14),
                    new Region(10, 44, 256, 168), new Region(264, 1, 10, 12), new Region(5, 227, 270, 11),
                    new Region(267, 44, 3, 168), 3),
            new PaintedEditableListModal.RowLayout(new Placement(5, 10, 13, 13), new Placement(62, 4, 132, 26),
                    new Placement(26, 11, 13, 13), new Placement(41, 10, 15, 15)),
            new PaintedListModal.Colors(0xA8000000, 0xFFFFFFFF, 0xFFAAAAAA, 0xFF303030, 0xFF404040, 0xFFE5BA64));

    private static GuiTextureRegion modal(String name, int textureWidth, int textureHeight, int u, int v, int width, int height){
        return new GuiTextureRegion(ResourceLocation.fromNamespaceAndPath("createthrusters", "textures/gui/modals/" + name + ".png"),
                textureWidth, textureHeight, u, v, width, height);
    }

    private static GuiTextureRegion linker(int u, int v){
        return new GuiTextureRegion(ResourceLocation.fromNamespaceAndPath("createthrusters", "textures/gui/linker_gui.png"),
                256, 256, u, v, 13, 13);
    }
}
