package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.CreateThrusters;
import com.rieno.gadgetsandgizmos.lib.discovery.SubLevelBlockEntityCollector;
import com.rieno.gadgetsandgizmos.lib.item.ItemSelectionConfig;
import com.rieno.gadgetsandgizmos.lib.physics.SubLevelTypeApi;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

// Classify the moving payload rather than any bearing or piston carried inside its parent ship
public final class GravitationalAttunementSubLevelTypes{
    private static final Set<ResourceLocation> KNOWN = Arrays.stream(Kind.values()).map(Kind::id)
            .collect(java.util.stream.Collectors.toUnmodifiableSet());
    private static final ResourceLocation SWIVEL_LINK = ResourceLocation.fromNamespaceAndPath("simulated", "swivel_bearing_link_block");
    private GravitationalAttunementSubLevelTypes(){}

    public enum Kind{
        SWIVEL_BEARING("swivel_bearing"),
        THRUSTER_BEARING("thruster_bearing"),
        VECTOR_BEARING("vector_bearing"),
        AILERON_BEARING("aileron_bearing"),
        SCISSOR_PISTON("scissor_piston"),
        GANTRY_CARRIAGE("gantry_carriage"),
        SCM_SHIP("scm_ship"),
        STANDALONE("standalone");

        private final ResourceLocation id;
        Kind(String path){ id = ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, path); }
        public ResourceLocation id(){ return id; }
        public Component label(){ return Component.translatable("createthrusters.gravitational_attunement.type." + id.getPath()); }
    }

    public static List<ItemSelectionConfig.Option> options(){
        return Arrays.stream(Kind.values()).map(kind -> new ItemSelectionConfig.Option(kind.id(), kind.label())).toList();
    }

    public static boolean accepts(ItemStack boots, SubLevel body){
        Set<ResourceLocation> selected = ItemSelectionConfig.selected(boots, GravitationalAttunementEnchantment.KEY.location());
        return SubLevelTypeApi.types(body).stream().filter(KNOWN::contains).allMatch(selected::contains);
    }

    public static Set<ResourceLocation> classify(SubLevel body){
        var kinds = new LinkedHashSet<ResourceLocation>();
        boolean scm = false;
        for(var block : SubLevelBlockEntityCollector.getBlockEntities(body)){
            if(block instanceof AdvancedContraptionControllerBlockEntity controller && controller.hasShipControlModule()) scm = true;
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block.getBlockState().getBlock());
            if(id.equals(SWIVEL_LINK)) kinds.add(Kind.SWIVEL_BEARING.id());
            if(!id.getNamespace().equals(CreateThrusters.MOD_ID)) continue;
            switch(id.getPath()){
                case "thruster_bearing_link" -> kinds.add(Kind.THRUSTER_BEARING.id());
                case "vector_bearing_link" -> kinds.add(Kind.VECTOR_BEARING.id());
                case "aileron_bearing_link" -> kinds.add(Kind.AILERON_BEARING.id());
                case "scissor_piston_link" -> kinds.add(Kind.SCISSOR_PISTON.id());
                case "physics_gantry_carriage" -> {
                    if(block instanceof PhysicsGantryCarriageBlockEntity carriage && carriage.isSubLevelAssembled()) kinds.add(Kind.GANTRY_CARRIAGE.id());
                }
            }
        }
        if(kinds.isEmpty()) kinds.add(scm ? Kind.SCM_SHIP.id() : Kind.STANDALONE.id());
        return Set.copyOf(kinds);
    }
}
