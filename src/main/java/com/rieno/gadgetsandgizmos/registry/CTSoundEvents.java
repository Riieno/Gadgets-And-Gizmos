package com.rieno.gadgetsandgizmos.registry;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.CreateThrusters;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// Register addon sound events
public final class CTSoundEvents {
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           Constants
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    public static final DeferredRegister<SoundEvent> REGISTRAR =
            DeferredRegister.create(Registries.SOUND_EVENT, CreateThrusters.MOD_ID);

    public static final DeferredHolder<SoundEvent, SoundEvent> THRUSTER_IDLE =
            register("block.thruster.idle");
    public static final DeferredHolder<SoundEvent, SoundEvent> THRUSTER_BEAM =
            register("block.thruster.beam");
    public static final DeferredHolder<SoundEvent, SoundEvent> COMPUTE_CLUSTER =
            register("block.compute_module.cluster");
    public static final DeferredHolder<SoundEvent, SoundEvent> THRUSTER_HEAT =
            register("block.thruster.heat");
    public static final DeferredHolder<SoundEvent, SoundEvent> RATCHET_GEAR_CLICK =
            register("block.ratchet_gear.click");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_DISC_KINETIC_CURRENCY =
            register("music_disc.kinetic_currency");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_DISC_TWISTED_ALIVE =
            register("music_disc.twisted_alive");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_DISC_UNPLUG_THE_EARTH =
            register("music_disc.unplug_the_earth");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_DISC_ALVEOLI_ALVEOLAR =
            register("music_disc.alveoli_alveolar");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_DISC_DREGS_DAGGERS =
            register("music_disc.dregs_daggers");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_DISC_2232 =
            register("music_disc.2232");

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Initialize the CT sound events
    private CTSoundEvents() {
    }

    // Register the CT sound events
    private static DeferredHolder<SoundEvent, SoundEvent> register(String path) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, path);
        return REGISTRAR.register(path, () -> SoundEvent.createVariableRangeEvent(id));
    }
}
