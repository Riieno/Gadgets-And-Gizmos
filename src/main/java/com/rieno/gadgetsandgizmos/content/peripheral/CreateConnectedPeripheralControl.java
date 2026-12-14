package com.rieno.gadgetsandgizmos.content.peripheral;

import com.rieno.gadgetsandgizmos.compat.computercraft.api.PeripheralTypeDoc;
import net.minecraft.world.level.block.entity.BlockEntity;

@PeripheralTypeDoc(prefixes = "create_connected_")
public final class CreateConnectedPeripheralControl extends
        com.rieno.gadgetsandgizmos.lib.compat.createconnected.CreateConnectedPeripheralControl{
    public CreateConnectedPeripheralControl(BlockEntity blockEntity){
        super(blockEntity);
    }
}
