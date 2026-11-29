package com.rieno.gadgetsandgizmos.registry;

import com.rieno.gadgetsandgizmos.lib.control.ComputeUpgradeItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

// Register addon-owned hardware tiers and the sixteen removable-media colours
public final class ComputeModuleUpgrades{
    // CPU clock speeds in MHz and core counts for each tier
    private static final long[] CPU_MHZ = {1000, 1000, 3200};
    private static final int[] CPU_CORES = {1, 2, 4};
    private ComputeModuleUpgrades(){}
    public static Map<String, DeferredItem<ComputeUpgradeItem>> register(DeferredRegister.Items registrar){
        Map<String, DeferredItem<ComputeUpgradeItem>> items = new LinkedHashMap<>();
        long mib = 1024L * 1024L;
        for(int tier = 1; tier <= 3; tier++){
            add(items, registrar, "cpu_tier_" + tier, ComputeUpgradeItem.Kind.CPU, tier, CPU_MHZ[tier - 1], CPU_CORES[tier - 1], -1);
            add(items, registrar, "ram_tier_" + tier, ComputeUpgradeItem.Kind.RAM, tier, (1L << (tier - 1)) * 1024 * mib, 1, -1);
            add(items, registrar, "ssd_tier_" + tier, ComputeUpgradeItem.Kind.SSD, tier, (1L << (tier - 1)) * 512 * 1024, 1, -1);
        }
        for(DyeColor color : DyeColor.values()) add(items, registrar, "minidisk_" + color.getName(),
                ComputeUpgradeItem.Kind.MINIDISK, 0, 480L * 1024, 1, color.getTextureDiffuseColor());
        return Collections.unmodifiableMap(items);
    }
    private static void add(Map<String, DeferredItem<ComputeUpgradeItem>> items, DeferredRegister.Items registrar,
            String id, ComputeUpgradeItem.Kind kind, int tier, long capacity, int cores, int color){
        items.put(id, registrar.register(id, () -> new ComputeUpgradeItem(new Item.Properties().stacksTo(1), kind, tier, capacity,
                cores, color, () -> CTFeatureToggles.isItemEnabled(id))));
    }
}
