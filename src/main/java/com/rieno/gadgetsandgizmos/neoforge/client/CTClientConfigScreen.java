package com.rieno.gadgetsandgizmos.neoforge.client;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.CreateThrusters;
import com.rieno.gadgetsandgizmos.config.CTConfigs;
import com.rieno.gadgetsandgizmos.lib.client.ui.ItemIconButton;
import com.rieno.gadgetsandgizmos.registry.CTBlocks;
import com.simibubi.create.infrastructure.gui.OpenCreateMenuButton;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.createmod.catnip.config.ui.BaseConfigScreen;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

// Draw and handle the CT Client Config screen
public final class CTClientConfigScreen {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the CT client config
    private CTClientConfigScreen() {
    }

    // Register the CT client config
    public static void register(ModContainer modContainer) {
        BaseConfigScreen.setDefaultActionFor(CreateThrusters.MOD_ID, screen -> screen.withSpecs(
                CTConfigs.CLIENT_SPEC,
                CTConfigs.COMMON_SPEC,
                CTConfigs.SERVER_SPEC));
        modContainer.registerExtensionPoint(IConfigScreenFactory.class,
                (container, parent) -> com.rieno.gadgetsandgizmos.lib.client.render.GuiTextShadows.manage(new ConfigurationScreen(container, parent)));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CTClientConfigScreen::addMenuButton);
    }

    // Place the config button to the left wherever Create adds its own button
    private static void addMenuButton(ScreenEvent.Init.Post evt){
        for(var listener : evt.getListenersList()){
            if(!(listener instanceof OpenCreateMenuButton anchor)) continue;
            evt.addListener(new ItemIconButton(anchor.getX() - anchor.getWidth() - 4, anchor.getY(),
                    anchor.getWidth(), anchor.getHeight(), Component.translatable("createthrusters.menu.config"),
                    CTBlocks.ADVANCED_CONTRAPTION_CONTROLLER.get().asItem().getDefaultInstance(),
                    button -> Minecraft.getInstance().setScreen(com.rieno.gadgetsandgizmos.lib.client.render.GuiTextShadows.manage(
                            new BaseConfigScreen(evt.getScreen(), CreateThrusters.MOD_ID)))));
            return;
        }
    }
}
