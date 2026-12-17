package com.rieno.gadgetsandgizmos.content;

import net.minecraft.network.chat.Component;

final class BiDirectionalGearboxFeedback{
    private static final String LANE_MODE_KEY =
            "createthrusters.text.gearbox_kinetic_mode_virtual_lanes_n_s_1_s_e_w_2_s_place_advanced_data_link_on_top_for_servo_ou";

    private BiDirectionalGearboxFeedback(){}

    static Component laneModes(BiDirectionalGearboxBlockEntity.LaneMode northSouth,
                               BiDirectionalGearboxBlockEntity.LaneMode eastWest){
        return Component.translatable(LANE_MODE_KEY, northSouth.name(), eastWest.name());
    }
}
