package com.rieno.gadgetsandgizmos.neoforge.client;

import com.rieno.gadgetsandgizmos.lib.client.ui.GuiFonts;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;

// Choose ACC typography without replacing fonts used by other Minecraft screens
final class AccFonts{
    private static final ResourceLocation UI = id("quicksand_bold");
    private static final ResourceLocation DETAIL = id("open_sans");
    private static final ResourceLocation CODE = id("fira_mono");
    private static final ResourceLocation UNIFORM = ResourceLocation.withDefaultNamespace("uniform");

    private AccFonts(){}

    static Font ui(Font base){ return scoped(base, UI); }
    static Font detail(Font base){ return scoped(base, DETAIL); }
    static Font code(Font base){ return scoped(base, CODE); }

    private static Font scoped(Font base, ResourceLocation family){
        if(!AdvancedControllerThemePresets.customFonts()) return base;
        GuiFonts.linearFiltering(family, true);
        GuiFonts.linearFiltering(CODE, true);
        return GuiFonts.remap(base, Map.of(Style.DEFAULT_FONT, family, UNIFORM, CODE));
    }

    private static ResourceLocation id(String path){ return ResourceLocation.fromNamespaceAndPath("gadgetsngizmos", path); }
}
