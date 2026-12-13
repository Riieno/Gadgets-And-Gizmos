package com.rieno.gadgetsandgizmos.compat.computercraft;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.content.AnalogueContraptionControllerBlockEntity;
import com.rieno.gadgetsandgizmos.content.AdvancedContraptionControllerBlockEntity;
import com.rieno.gadgetsandgizmos.registry.CTBlockEntities;
import com.rieno.gadgetsandgizmos.lib.compat.computercraft.ContainerDataPeripheral;
import dan200.computercraft.api.ComputerCraftAPI;
import dan200.computercraft.api.peripheral.PeripheralCapability;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

// Register ComputerCraft peripherals only when ComputerCraft is available
public final class ComputerCraftCompatRegistrar {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the computer craft compat registrar
    private ComputerCraftCompatRegistrar() {
    }

    // Register the capabilities
    public static void registerCapabilities(RegisterCapabilitiesEvent evt) {
        com.rieno.gadgetsandgizmos.lib.compat.computercraft.ComputerCraftComputeMedia.register();
        ComputerCraftLuaComputer.install();
        ComputerCraftControllerFiles.install();
        ComputerCraftAPI.registerMediaProvider(com.rieno.gadgetsandgizmos.lib.compat.computercraft.PortableMediaProvider::of);

        ComputerCraftAPI.registerGenericSource(new ContainerDataPeripheral(
                ResourceLocation.fromNamespaceAndPath("createthrusters", "container_data")));
        ComputerCraftRednetEventBridge.install();
        ComputerCraftPeripheralBridge.install();
        if(CTBlockEntities.WORLD_HOLOGRAM_PROJECTOR != null)
            evt.registerBlockEntity(PeripheralCapability.get(), CTBlockEntities.WORLD_HOLOGRAM_PROJECTOR.get(),
                    (be, side) -> new WorldHologramPeripheral(be));
        if(CTBlockEntities.ANALOGUE_CONTRAPTION_CONTROLLER != null)
            evt.registerBlockEntity(PeripheralCapability.get(), CTBlockEntities.ANALOGUE_CONTRAPTION_CONTROLLER.get(),
                    (AnalogueContraptionControllerBlockEntity be, Direction side) -> new AnalogueContraptionControllerPeripheral(be));
        if(CTBlockEntities.ADVANCED_CONTRAPTION_CONTROLLER != null)
            evt.registerBlockEntity(PeripheralCapability.get(), CTBlockEntities.ADVANCED_CONTRAPTION_CONTROLLER.get(),
                    (AdvancedContraptionControllerBlockEntity be, Direction side) -> new AdvancedContraptionControllerPeripheral(be));
        if(CTBlockEntities.SPEAKER != null) evt.registerBlockEntity(PeripheralCapability.get(), CTBlockEntities.SPEAKER.get(),
                (be, side) -> (dan200.computercraft.api.peripheral.IPeripheral)be.peripheral());
        ComputerCraftMachineCapabilities.registerDisplays(evt);
        var mods = net.neoforged.fml.ModList.get();
        if(mods.isLoaded("create") && mods.isLoaded("sable") && mods.isLoaded("simulated"))
            ComputerCraftMachineCapabilities.register(evt);
    }

}
