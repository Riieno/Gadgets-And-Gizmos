package com.rieno.gadgetsandgizmos.neoforge.client;

// Consumer integration: addon_CTClientFeatureVisibility_1
/*--------------------------------------------------------##---------------------------------------------------------
// End consumer integration: addon_CTClientFeatureVisibility_1

// Consumer integration: addon_CTClientFeatureVisibility_2
=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import net.minecraft.client.Minecraft;
// Hide disabled client features
public final class CTClientFeatureVisibility {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the CT client feature visibility
    private CTClientFeatureVisibility() {
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Functions
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Refresh the CT client feature visibility
    public static void refresh() {
        Minecraft minecraft = Minecraft.getInstance();
        if (!minecraft.isRunning()) {
            return;
        }

        minecraft.execute(() -> {
            com.rieno.gadgetsandgizmos.lib.client.inventory.CreativeTabContents.refresh();

            invokeOptionalRefresh("jei", "com.rieno.gadgetsandgizmos.compat.jei.CTJeiPlugin");
            invokeOptionalRefresh("emi", "com.rieno.gadgetsandgizmos.compat.emi.CTEmiPlugin");
        });
    }

    // Run the optional refresh
    private static void invokeOptionalRefresh(String modId, String className) {
        if (!net.neoforged.fml.ModList.get().isLoaded(modId)) {
            return;
        }
        try {
            Class<?> type = Class.forName(className, true, CTClientFeatureVisibility.class.getClassLoader());
            java.lang.reflect.Method method = type.getMethod("refreshHiddenItemsFromCurrentToggles");
            method.invoke(null);
        } catch (ReflectiveOperationException ignored) {
        }
// End consumer integration: addon_CTClientFeatureVisibility_2
    }
}
