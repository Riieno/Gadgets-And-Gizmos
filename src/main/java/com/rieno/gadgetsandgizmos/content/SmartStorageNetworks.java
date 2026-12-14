package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.lib.control.ComputeDimensionalLinks;
import com.rieno.gadgetsandgizmos.lib.inventory.StorageNetworkGroups;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.ItemStack;
import java.util.UUID;

// Bind reusable groups to storage addresses and the ACC's removable target media.
public final class SmartStorageNetworks{
    public static final String TAG = "StorageNetworks";
    private SmartStorageNetworks(){}
    public static StorageNetworkGroups groups(ItemStack media, boolean client){
        var result = new StorageNetworkGroups(); result.read(ContraptionNetworkLinkerData.storageRootSnapshot(media, client).getCompound(TAG)); return result;
    }
    public static boolean installed(AdvancedContraptionControllerBlockEntity controller){
        return controller.getComputeModules().stream().anyMatch(module -> module instanceof ComputeDimensionalLinks.Source source
                && ComputeDimensionalLinks.installedCluster(source));
    }
    public static String identity(String dimension, UUID body, BlockPos pos){ return dimension + "|" + body + "|" + pos.asLong(); }
    public static String normalize(AdvancedContraptionControllerBlockEntity controller, String id){
        try{
            String[] parts = id.split("\\|", 3); if(parts.length != 3) return id;
            var level = com.rieno.gadgetsandgizmos.lib.control.DimensionalControlAccess.loadedDimension(controller.getLevel(), parts[0]);
            if(level == null) return id;
            var body = "null".equals(parts[1]) ? null : UUID.fromString(parts[1]);
            var storage = com.rieno.gadgetsandgizmos.lib.physics.WorldSpaces.find(level, body, BlockPos.of(Long.parseLong(parts[2])), true);
            return storage == null ? id : SmartContainerManifest.storageIdentity(storage);
        }catch(IllegalArgumentException ex){ return id; }
    }
    public static CompoundTag members(AdvancedContraptionControllerBlockEntity controller){
        CompoundTag result = new CompoundTag(); ListTag entries = new ListTag();
        for(var storage : SmartContainerManifest.linkedStorage(controller)){
            CompoundTag entry = new CompoundTag(); entry.putString("Id", SmartContainerManifest.storageIdentity(storage));
            entry.putString("Label", storage.getBlockState().getBlock().getName().getString());
            var position = com.rieno.gadgetsandgizmos.lib.physics.WorldSpaces.toWorldPosition(storage, storage.getBlockPos().getCenter());
            entry.putString("Detail", storage.getLevel().dimension().location() + " " + BlockPos.containing(position).toShortString()); entries.add(entry);
        }
        result.put("Members", entries); return result;
    }
}
