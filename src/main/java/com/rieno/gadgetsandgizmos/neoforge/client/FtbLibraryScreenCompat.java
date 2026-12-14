package com.rieno.gadgetsandgizmos.neoforge.client;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.lib.client.compat.FtbLibraryScreens;

// Select addon screens that must not acquire FTB sidebar widgets.
public final class FtbLibraryScreenCompat {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the ftb library screen compat
    private FtbLibraryScreenCompat() {
    }

    // Exclude tablet screens before offscreen initialization can acquire FTB sidebar widgets.
    public static boolean registerAdvancedControllerScreenBlacklist() {
        return FtbLibraryScreens.excludeSidebar(AdvancedContraptionControllerScreen.class, DiagnosticTabletScreen.class);
    }
}
