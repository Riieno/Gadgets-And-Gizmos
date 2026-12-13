package com.rieno.gadgetsandgizmos.compat.jade;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.content.ThrusterBlock;
import com.rieno.gadgetsandgizmos.content.ThrusterBlockEntity;
import com.rieno.gadgetsandgizmos.content.SmartBatteryBlock;
import com.rieno.gadgetsandgizmos.content.SmartBatteryBlockEntity;
import com.rieno.gadgetsandgizmos.content.SmartContainerConversions;
import com.rieno.gadgetsandgizmos.content.SmartContainerTablets;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.JadeIds;
import snownee.jade.api.theme.IThemeHelper;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;

// Register the addon Jade plugin
@WailaPlugin
public final class CreateThrustersJadePlugin implements IWailaPlugin {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Register the Create Thrusters jade plugin
    @Override
    public void register(IWailaCommonRegistration registration) {
        registration.registerBlockDataProvider(ThrusterJadeProvider.INSTANCE, ThrusterBlockEntity.class);
        registration.registerBlockDataProvider(SmartBatteryJadeProvider.INSTANCE, SmartBatteryBlockEntity.class);
    }

    // Register the client
    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(ThrusterJadeProvider.INSTANCE, ThrusterBlock.class);
        registration.registerBlockComponent(SmartBatteryJadeProvider.INSTANCE, SmartBatteryBlock.class);
        // Prefix converted storage with Smart while keeping the block's own name
        registration.addTooltipCollectedCallback((box, accessor) -> {
            if(accessor instanceof BlockAccessor bearing && bearing.getBlockEntity() != null
                    && com.rieno.gadgetsandgizmos.lib.kinetics.BearingAttachments.maglev(bearing.getBlockEntity())){
                box.getTooltip().replace(JadeIds.CORE_OBJECT_NAME,
                        IThemeHelper.get().title(com.rieno.gadgetsandgizmos.lib.kinetics.BearingAttachments.displayName(bearing.getBlockEntity())));
                return;
            }
            if(!(accessor instanceof BlockAccessor block) || block.getBlockEntity() == null
                    || SmartContainerTablets.nativeSmart(block.getBlockEntity())
                    || !SmartContainerConversions.converted(block.getBlockEntity())) return;
            box.getTooltip().replace(JadeIds.CORE_OBJECT_NAME,
                    IThemeHelper.get().title(SmartContainerConversions.displayName(block.getBlockEntity())));
        });
    }
}
