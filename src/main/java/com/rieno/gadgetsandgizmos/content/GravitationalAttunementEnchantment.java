package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.CreateThrusters;
import com.rieno.gadgetsandgizmos.lib.discovery.SubLevelBlockEntityCollector;
import com.rieno.gadgetsandgizmos.lib.physics.SubLevelGravityApi;
import com.rieno.gadgetsandgizmos.lib.item.ItemSelectionConfig;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.village.WandererTradesEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;

// Keep Gravitational Attunement's equipment, SCM selection and acquisition rules in the addon
public final class GravitationalAttunementEnchantment{
    public static final ResourceKey<Enchantment> KEY = ResourceKey.create(Registries.ENCHANTMENT,
            ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "gravitational_attunement"));

    private GravitationalAttunementEnchantment(){}

    public static void register(){
        ItemSelectionConfig.register(KEY.location(), GravitationalAttunementEnchantment::isConfigurableBoots,
                List.of(EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.FEET), GravitationalAttunementSubLevelTypes.options());
        com.rieno.gadgetsandgizmos.lib.physics.SubLevelTypeApi.register(KEY.location(), GravitationalAttunementSubLevelTypes::classify);
        SubLevelGravityApi.register(KEY.location(), GravitationalAttunementEnchantment::isWearing, GravitationalAttunementEnchantment::configuredUp,
                (player, body) -> GravitationalAttunementSubLevelTypes.accepts(player.getItemBySlot(EquipmentSlot.FEET), body));
    }

    private static boolean isWearing(Player player){
        return isConfigurableBoots(player.getItemBySlot(EquipmentSlot.FEET));
    }

    public static boolean isConfigurableBoots(ItemStack stack){
        Equipable equipment = Equipable.get(stack);
        if(stack.isEmpty() || equipment == null || equipment.getEquipmentSlot() != EquipmentSlot.FEET) return false;
        for(var enchantment : stack.getEnchantments().entrySet()){
            if(enchantment.getKey().is(KEY) && enchantment.getIntValue() > 0) return true;
        }
        return false;
    }

    // A configured SCM's authored up takes precedence over the plot's default positive Y
    static @Nullable Vec3 configuredUp(SubLevel body){
        return SubLevelBlockEntityCollector.getBlockEntities(body, AdvancedContraptionControllerBlockEntity.class).stream()
                .map(AdvancedContraptionControllerBlockEntity.class::cast)
                .filter(controller -> controller.hasShipControlModule() && controller.getScmConfigurationProfile().mapId() != null)
                .min(Comparator.comparing(AdvancedContraptionControllerBlockEntity::getBlockPos))
                .map(controller -> controller.getScmOrientation().upVector()).orElse(null);
    }

    // The rare trade must first be selected, then pass a one-percent availability roll
    public static void addTrades(WandererTradesEvent event){
        event.getRareTrades().add((trader, random) -> {
            if(random.nextInt(100) != 0) return null;
            var enchantment = trader.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolder(KEY);
            if(enchantment.isEmpty()) return null;
            ItemStack book = EnchantedBookItem.createForEnchantment(new EnchantmentInstance(enchantment.get(), 1));
            book.set(DataComponents.RARITY, Rarity.RARE);
            return new MerchantOffer(new ItemCost(Items.EMERALD, 48), book, 1, 1, 0);
        });
    }
}
