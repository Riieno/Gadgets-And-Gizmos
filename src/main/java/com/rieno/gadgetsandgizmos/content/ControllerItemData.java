package com.rieno.gadgetsandgizmos.content;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS                                                        
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.registry.CTBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;
import java.util.UUID;

// Store controller items through the same manifest data used by placed controllers
public final class ControllerItemData{
    private ControllerItemData(){}


    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           FUNCTIONS                                                       
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Read the controller data
    public static CompoundTag readControllerData(ItemStack stack) {
        return readControllerData(stack, null);
    }

    // Read the controller data
    public static CompoundTag readControllerData(ItemStack stack, @Nullable Level level) {
        if (stack == null || stack.isEmpty()) {
            return new CompoundTag();
        }
        CompoundTag stored = stack.getOrDefault(DataComponents.BLOCK_ENTITY_DATA, CustomData.EMPTY).copyTag();
        if (level != null && level.isClientSide) {
            return stored;
        }
        ControllerManifestStore.ManifestSnapshot snapshot =
                ControllerManifestStore.loadControllerFromMetadata(stored, level);
        if (snapshot != null) {
            return controllerData(snapshot);
        }
        return stored;
    }

    // Save the controller data to stack if changed
    static boolean saveControllerDataToStackIfChanged(ItemStack stack,
                                                      CompoundTag controllerData,
                                                      boolean advanced,
                                                      @Nullable Level level,
                                                      BlockPos ownerPos,
                                                      @Nullable java.util.UUID subLevelId) {
        if (stack == null || stack.isEmpty() || controllerData == null
                || level == null || level.isClientSide) {
            return false;
        }

        CompoundTag data = controllerData.copy();
        clearControllerMetadata(data);
        data.remove("id");
        CompoundTag existingTag =
                stack.getOrDefault(DataComponents.BLOCK_ENTITY_DATA, CustomData.EMPTY).copyTag();
        String manifestId = ControllerManifestStore.controllerManifestId(existingTag);
        ControllerManifestStore.ManifestSnapshot existing =
                manifestId.isBlank() ? null : ControllerManifestStore.loadController(manifestId, level);

        if (existing != null && controllerData(existing).equals(data)) {
            CompoundTag metadata = controllerMetadata(existing, advanced);
            if (!metadata.equals(existingTag)) {
                stack.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(metadata));
                return true;
            }
            return false;
        }

        int revision = existing == null ? 0 : existing.revision();
        ControllerManifestStore.ManifestSnapshot saved = ControllerManifestStore.saveController(
                manifestId,
                advanced ? "advanced_controller" : "base_controller",
                level,
                ownerPos == null ? BlockPos.ZERO : ownerPos,
                subLevelId,
                data,
                data.getCompound("AdvancedDraftGraph"),
                data.getCompound("AdvancedActiveGraph"),
                revision);
        if (saved == null) {
            return false;
        }
        stack.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(controllerMetadata(saved, advanced)));
        return true;
    }

    // Get the controller data
    private static CompoundTag controllerData(ControllerManifestStore.ManifestSnapshot snapshot) {
        CompoundTag data = snapshot.controllerData();
        if (!snapshot.draftGraph().isEmpty()) {
            data.put("AdvancedDraftGraph", snapshot.draftGraph());
        }
        if (!snapshot.activeGraph().isEmpty()) {
            data.put("AdvancedActiveGraph", snapshot.activeGraph());
        }
        return data;
    }

    // Get the controller metadata
    private static CompoundTag controllerMetadata(ControllerManifestStore.ManifestSnapshot snapshot,
                                                  boolean advanced) {
        CompoundTag metadata = new CompoundTag();
        ControllerManifestStore.writeControllerMetadata(metadata, snapshot);
        BlockEntity.addEntityType(metadata, advanced
                ? CTBlockEntities.ADVANCED_CONTRAPTION_CONTROLLER.get()
                : CTBlockEntities.ANALOGUE_CONTRAPTION_CONTROLLER.get());
        return metadata;
    }

    // Clear the controller metadata
    private static void clearControllerMetadata(CompoundTag tag) {
        tag.remove(ControllerManifestStore.TAG_CONTROLLER_MANIFEST_ID);
        tag.remove(ControllerManifestStore.TAG_CONTROLLER_MANIFEST_REVISION);
        tag.remove(ControllerManifestStore.TAG_CONTROLLER_MANIFEST_HASH);
        tag.remove(ControllerManifestStore.TAG_CONTROLLER_MANIFEST_STORAGE_VERSION);
    }
}
