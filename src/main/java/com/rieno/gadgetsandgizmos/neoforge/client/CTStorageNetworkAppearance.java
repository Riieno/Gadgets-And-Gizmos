package com.rieno.gadgetsandgizmos.neoforge.client;

import com.rieno.gadgetsandgizmos.lib.client.render.GuiTextureRegion;
import com.rieno.gadgetsandgizmos.lib.client.ui.StorageNetworkEditor;
import net.minecraft.client.gui.Font;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import java.util.List;
import java.util.function.Consumer;

// Reuse the documentation modal's distinct sidebar, header fields and storage content area.
final class CTStorageNetworkAppearance{
    private CTStorageNetworkAppearance(){}
    static StorageNetworkEditor editor(Font font, CompoundTag initial, List<StorageNetworkEditor.Member> members,
            Consumer<CompoundTag> saved, Runnable closed){
        var ticks = ResourceLocation.fromNamespaceAndPath("createthrusters", "textures/gui/modals/target_modal_tick_cross.png");
        return new StorageNetworkEditor(CTAnalogueControllerAppearance.STYLE,
                row(), new GuiTextureRegion(ticks, 32, 15, 16, 0, 15, 15), new GuiTextureRegion(ticks, 32, 15, 0, 0, 15, 15),
                font, initial, members, saved, closed).withAppearance(CTHelpModalAppearance.DOCUMENTATION);
    }

    private static com.rieno.gadgetsandgizmos.lib.client.render.GuiNineSlice row(){
        var texture = ResourceLocation.fromNamespaceAndPath("createthrusters", "textures/gui/modals/target_modal_entry.png");
        int[] x = {0, 58, 198}, y = {0, 2, 32}, widths = {2, 140, 2}, heights = {2, 30, 2};
        GuiTextureRegion[] parts = new GuiTextureRegion[9];
        for(int row = 0; row < 3; row++) for(int col = 0; col < 3; col++)
            parts[row * 3 + col] = new GuiTextureRegion(texture, 200, 34, x[col], y[row], widths[col], heights[row]);
        return new com.rieno.gadgetsandgizmos.lib.client.render.GuiNineSlice(parts[0], parts[1], parts[2], parts[3], parts[4], parts[5], parts[6], parts[7], parts[8]);
    }
}
