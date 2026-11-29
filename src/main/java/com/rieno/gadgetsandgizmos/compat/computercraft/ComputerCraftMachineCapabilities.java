package com.rieno.gadgetsandgizmos.compat.computercraft;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import dan200.computercraft.api.peripheral.PeripheralCapability;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

// Register machinery bindings after the optional implementation mods are available
final class ComputerCraftMachineCapabilities{
    private ComputerCraftMachineCapabilities(){}
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           FUNCTIONS
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    static void register(RegisterCapabilitiesEvent evt){
        registerPropulsion(evt);
        registerBearings(evt);
        registerControllers(evt);
        registerToolsAndNavigation(evt);
        registerOptionalMachines(evt);
    }
    // Register the displays
    static void registerDisplays(RegisterCapabilitiesEvent evt) {

        // Consumer integration: addon_ComputerCraftMachineCapabilities_1
        if(com.rieno.gadgetsandgizmos.registry.CTBlockEntities.COMPUTE_MODULE != null) evt.registerBlockEntity(PeripheralCapability.get(),
                com.rieno.gadgetsandgizmos.registry.CTBlockEntities.COMPUTE_MODULE.get(),
                (com.rieno.gadgetsandgizmos.content.ComputeModuleBlockEntity module, net.minecraft.core.Direction side) ->
                        com.rieno.gadgetsandgizmos.lib.compat.computercraft.ComputeStoragePeripheral.of(module,
                                () -> module.multiblock().members().stream().map(pos ->
                                        com.rieno.gadgetsandgizmos.lib.control.UpgradeModuleConnections.find(module.getLevel(), pos))
                                        .filter(java.util.Objects::nonNull).toList()));
        if (com.rieno.gadgetsandgizmos.registry.CTBlockEntities.ACC_DISPLAY != null) {
            evt.registerBlockEntity(PeripheralCapability.get(), com.rieno.gadgetsandgizmos.registry.CTBlockEntities.ACC_DISPLAY.get(),
                    (com.rieno.gadgetsandgizmos.content.AccDisplayBlockEntity be, net.minecraft.core.Direction side) -> new AccDisplayPeripheral(be));
        }
        if (com.rieno.gadgetsandgizmos.registry.CTBlockEntities.UNIVERSAL_DISPLAY_ADAPTER != null) {
            evt.registerBlockEntity(PeripheralCapability.get(),
                    com.rieno.gadgetsandgizmos.registry.CTBlockEntities.UNIVERSAL_DISPLAY_ADAPTER.get(),
                    (com.rieno.gadgetsandgizmos.content.UniversalDisplayAdapterBlockEntity be, net.minecraft.core.Direction side) ->
                            new UniversalDisplayAdapterPeripheral(be));
        }
    
        // End consumer integration: addon_ComputerCraftMachineCapabilities_1
}

    // Register the propulsion blocks
    private static void registerPropulsion(RegisterCapabilitiesEvent evt) {

        // Consumer integration: addon_ComputerCraftMachineCapabilities_2
        if (com.rieno.gadgetsandgizmos.registry.CTBlockEntities.THRUSTER != null) {
            evt.registerBlockEntity(PeripheralCapability.get(), com.rieno.gadgetsandgizmos.registry.CTBlockEntities.THRUSTER.get(),
                    (com.rieno.gadgetsandgizmos.content.ThrusterBlockEntity be, net.minecraft.core.Direction side) -> new ThrusterPeripheral(be));
        }
        if (com.rieno.gadgetsandgizmos.registry.CTBlockEntities.RCS_THRUSTER != null) {
            evt.registerBlockEntity(PeripheralCapability.get(), com.rieno.gadgetsandgizmos.registry.CTBlockEntities.RCS_THRUSTER.get(),
                    (com.rieno.gadgetsandgizmos.content.RcsThrusterBlockEntity be, net.minecraft.core.Direction side) -> new RcsThrusterPeripheral(be));
        }
    
        // End consumer integration: addon_ComputerCraftMachineCapabilities_2
}

    // Register the bearings
    private static void registerBearings(RegisterCapabilitiesEvent evt) {

        // Consumer integration: addon_ComputerCraftMachineCapabilities_3
        if (com.rieno.gadgetsandgizmos.registry.CTBlockEntities.THRUSTER_BEARING != null) {
            evt.registerBlockEntity(PeripheralCapability.get(), com.rieno.gadgetsandgizmos.registry.CTBlockEntities.THRUSTER_BEARING.get(),
                    (com.rieno.gadgetsandgizmos.content.ThrusterBearingBlockEntity be, net.minecraft.core.Direction side) -> new ThrusterBearingPeripheral(be));
        }
        if (com.rieno.gadgetsandgizmos.registry.CTBlockEntities.VECTOR_BEARING != null) {
            evt.registerBlockEntity(PeripheralCapability.get(), com.rieno.gadgetsandgizmos.registry.CTBlockEntities.VECTOR_BEARING.get(),
                    (com.rieno.gadgetsandgizmos.content.VectorBearingBlockEntity be, net.minecraft.core.Direction side) -> new VectorBearingPeripheral(be));
        }
        if (com.rieno.gadgetsandgizmos.registry.CTBlockEntities.AILERON_BEARING != null) {
            evt.registerBlockEntity(PeripheralCapability.get(), com.rieno.gadgetsandgizmos.registry.CTBlockEntities.AILERON_BEARING.get(),
                    (com.rieno.gadgetsandgizmos.content.AileronBearingBlockEntity be, net.minecraft.core.Direction side) -> new AileronBearingPeripheral(be));
        }
    
        // End consumer integration: addon_ComputerCraftMachineCapabilities_3
}

    // Register the controllers
    private static void registerControllers(RegisterCapabilitiesEvent evt) {

        // Consumer integration: addon_ComputerCraftMachineCapabilities_4
        if (com.rieno.gadgetsandgizmos.registry.CTBlockEntities.GYROSCOPE_LINK != null) {
            evt.registerBlockEntity(PeripheralCapability.get(), com.rieno.gadgetsandgizmos.registry.CTBlockEntities.GYROSCOPE_LINK.get(),
                    (com.rieno.gadgetsandgizmos.content.GyroscopeLinkBlockEntity be, net.minecraft.core.Direction side) -> new GyroscopeLinkPeripheral(be));
        }

        if (com.rieno.gadgetsandgizmos.registry.CTBlockEntities.BIDIRECTIONAL_GEARBOX != null) {
            evt.registerBlockEntity(PeripheralCapability.get(), com.rieno.gadgetsandgizmos.registry.CTBlockEntities.BIDIRECTIONAL_GEARBOX.get(),
                    (com.rieno.gadgetsandgizmos.content.BiDirectionalGearboxBlockEntity be, net.minecraft.core.Direction side) -> new BiDirectionalGearboxPeripheral(be));
        }


        if (com.rieno.gadgetsandgizmos.registry.CTBlockEntities.ANALOGUE_JOYSTICK != null) {
            evt.registerBlockEntity(PeripheralCapability.get(), com.rieno.gadgetsandgizmos.registry.CTBlockEntities.ANALOGUE_JOYSTICK.get(),
                    (com.rieno.gadgetsandgizmos.content.AnalogueJoystickBlockEntity be, net.minecraft.core.Direction side) -> new AnalogueJoystickPeripheral(be));
        }
    
        // End consumer integration: addon_ComputerCraftMachineCapabilities_4
}

    // Register the tools and navigation blocks
    private static void registerToolsAndNavigation(RegisterCapabilitiesEvent evt) {

        // Consumer integration: addon_ComputerCraftMachineCapabilities_5
        if (com.rieno.gadgetsandgizmos.registry.CTBlockEntities.CLAW != null) {
            evt.registerBlockEntity(PeripheralCapability.get(), com.rieno.gadgetsandgizmos.registry.CTBlockEntities.CLAW.get(),
                    (com.rieno.gadgetsandgizmos.content.ClawBlockEntity be, net.minecraft.core.Direction side) -> new ClawPeripheral(be));
        }
        if (com.rieno.gadgetsandgizmos.registry.CTBlockEntities.ADVANCED_NAVIGATION_TABLE != null) {
            evt.registerBlockEntity(PeripheralCapability.get(), com.rieno.gadgetsandgizmos.registry.CTBlockEntities.ADVANCED_NAVIGATION_TABLE.get(),
                    (com.rieno.gadgetsandgizmos.content.AdvancedNavigationTableBlockEntity be, net.minecraft.core.Direction side) -> new NavigationTablePeripheral(be, be));
        }
    
        // End consumer integration: addon_ComputerCraftMachineCapabilities_5
}

    // Register the optional machines
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void registerOptionalMachines(RegisterCapabilitiesEvent evt) {
        BuiltInRegistries.BLOCK_ENTITY_TYPE.getOptional(ResourceLocation.parse("simulated:throttle_lever"))
                .ifPresent(type -> evt.registerBlockEntity(PeripheralCapability.get(), (BlockEntityType) type,
                        (be, side) -> new SimulatedThrottleLeverPeripheral(be)));

        try {
            Class<?> simTypesClass = Class.forName("dev.simulated_team.simulated.index.SimBlockEntityTypes");
            Object ropeWinchEntry = simTypesClass.getField("ROPE_WINCH").get(null);
            Object ropeWinchType = ropeWinchEntry.getClass().getMethod("get").invoke(ropeWinchEntry);
            // Consumer integration: addon_ComputerCraftMachineCapabilities_6
            if (ropeWinchType instanceof BlockEntityType<?> blockEntityType) {
                evt.registerBlockEntity(PeripheralCapability.get(), (BlockEntityType) blockEntityType,
                        (be, side) -> be instanceof RopeWinchPeripheralBridge bridge
                                ? new RopeWinchCablePeripheral(bridge)
                                : null);
            }
            // End consumer integration: addon_ComputerCraftMachineCapabilities_6
        } catch (Exception ignored) {
        }

        BuiltInRegistries.BLOCK_ENTITY_TYPE.getOptional(ResourceLocation.parse("offroad:wheel_mount"))
                .ifPresent(type -> evt.registerBlockEntity(PeripheralCapability.get(), (BlockEntityType) type,
                        (be, side) -> new WheelMountPeripheral(be)));

        BuiltInRegistries.BLOCK_ENTITY_TYPE.getOptional(ResourceLocation.parse("simulated:directional_gearshift"))
                .ifPresent(type -> evt.registerBlockEntity(PeripheralCapability.get(), (BlockEntityType) type,
                        (be, side) -> be instanceof BlockEntity blockEntity
                                ? new DirectionalGearshiftPeripheral(blockEntity)
                                : null));
        registerExternalMachine(evt, "simulated:laser_pointer", "laser_pointer");
        registerExternalMachine(evt, "simulated:laser_sensor", "laser_sensor");
        registerExternalMachine(evt, "simulated:ir_sensor", "laser_sensor");
        registerExternalMachine(evt, "simulated:analogue_transmission", "analogue_transmission");
        registerExternalMachine(evt, "simulated:simple", "analogue_transmission");
        registerExternalMachine(evt, "simulated:redstone_accumulator", "redstone_accumulator");
        registerExternalMachine(evt, "simulated:redstone_inductor", "redstone_inductor");
        registerExternalMachine(evt, "simulated:redstone_magnet", "redstone_magnet");
        registerExternalMachine(evt, "simulated:optical_sensor", "optical_sensor");
        registerExternalMachine(evt, "simulated:docking_connector", "docking_connector");
        registerExternalMachine(evt, "simulated:altitude_sensor", "altitude_sensor");

        // ------------------------------------AERONAUTICS MACHINES------------------------------------
        registerExternalMachine(evt, "aeronautics:adjustable_burner", "hot_air_burner");
        registerExternalMachine(evt, "aeronautics:steam_vent", "steam_vent");
        registerExternalMachine(evt, "aeronautics:mounted_potato_cannon", "mounted_potato_cannon");

        // ------------------------------------AEROWORKS SERVOS------------------------------------
        registerAeroworksServo(evt, "aeroworks:mechanical_servo");
        registerAeroworksServo(evt, "aeroworks:stepper_servo");

        // ------------------------------------GENERIC CREATE MACHINES------------------------------------
        BuiltInRegistries.BLOCK_ENTITY_TYPE.forEach(type -> {
            ResourceLocation id = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type);
            if (id != null && "create_connected".equals(id.getNamespace())) {
                evt.registerBlockEntity(PeripheralCapability.get(), (BlockEntityType) type,
                        (be, side) -> be instanceof BlockEntity blockEntity
                                ? new CreateConnectedPeripheral(blockEntity)
                                : null);
            }
        });
    }

    // Register the external machine
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void registerExternalMachine(RegisterCapabilitiesEvent evt, String blockEntityId, String peripheralType) {
        BuiltInRegistries.BLOCK_ENTITY_TYPE.getOptional(ResourceLocation.parse(blockEntityId))
                .ifPresent(type -> evt.registerBlockEntity(PeripheralCapability.get(), (BlockEntityType) type,
                        (be, side) -> be instanceof BlockEntity blockEntity
                                ? new ExternalMachinePeripheral(blockEntity, peripheralType)
                                : null));
    }

    // Register the aeroworks servo
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void registerAeroworksServo(
            RegisterCapabilitiesEvent evt,
            String blockEntityId
    ) {
        BuiltInRegistries.BLOCK_ENTITY_TYPE.getOptional(ResourceLocation.parse(blockEntityId))
                .ifPresent(type -> evt.registerBlockEntity(
                        PeripheralCapability.get(), (BlockEntityType) type,
                        (be, side) -> be instanceof BlockEntity blockEntity
                                ? new AeroworksServoPeripheral(blockEntity)
                                : null));
    }
}
