package com.rieno.gadgetsandgizmos.content;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.lib.inventory.SingleItemSlotInventory;
import com.rieno.gadgetsandgizmos.lib.interaction.BlockHoverDetails;
import com.rieno.gadgetsandgizmos.lib.interaction.SlottedInventoryInspection;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import com.rieno.gadgetsandgizmos.lib.multiblock.ConnectedBlockGroup;
import com.rieno.gadgetsandgizmos.lib.view.BlockShapeInteractionTarget;
import com.rieno.gadgetsandgizmos.registry.CTBlockEntities;
import com.rieno.gadgetsandgizmos.registry.CTBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

// Persist five independent single-item slots and the SCM packed underneath this module
public class ComputeModuleBlockEntity extends BlockEntity implements com.rieno.gadgetsandgizmos.lib.control.ComputeClusterMonitor.Source,
        com.rieno.gadgetsandgizmos.lib.sound.AmbientSoundSources.Source,
        com.rieno.gadgetsandgizmos.lib.control.ComputeOverclocking.Source,
        com.rieno.gadgetsandgizmos.lib.power.ElectricalConsumer,
        com.rieno.gadgetsandgizmos.lib.control.ComputeDimensionalLinks.Source,
        com.rieno.gadgetsandgizmos.lib.control.ControlModuleCarrier, com.rieno.gadgetsandgizmos.lib.multiblock.MultiblockOutlineTargets.Source,
        com.rieno.gadgetsandgizmos.lib.blockentity.BlockEntityModelLayers, com.rieno.gadgetsandgizmos.lib.blockentity.BlockEntityLightLayers,
        com.rieno.gadgetsandgizmos.lib.blockentity.RemovableBlockLayers, com.rieno.gadgetsandgizmos.lib.blockentity.BlockEntityItemLayers, BlockHoverDetails{
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           CONSTANTS
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    public static final List<TagKey<Item>> UPGRADE_TAGS = java.util.stream.IntStream.rangeClosed(1, 5)
            .mapToObj(idx -> TagKey.<Item>create(Registries.ITEM,
                    ResourceLocation.fromNamespaceAndPath("createthrusters", "compute_module/slot_" + idx))).toList();
    private final SingleItemSlotInventory inventory = new SingleItemSlotInventory(5,
            (slot, stack) -> validUpgrade(slot, stack), this::inventoryChanged);
    private final SingleItemSlotInventory upperInventory = new SingleItemSlotInventory(5,
            (slot, stack) -> validUpgrade(slot, stack), slot -> inventoryChanged(slot + 5));
    private BlockState upperState;
    private CompoundTag shipModuleData = new CompoundTag();
    private static final double OVERCLOCK_IDLE_TEMPERATURE = 43;
    private final com.rieno.gadgetsandgizmos.lib.control.ComputeThermalState thermal = new com.rieno.gadgetsandgizmos.lib.control.ComputeThermalState();
    private boolean lastOverclocked, lastShutdown, localGravityActive;
    private int lastThermalTemperature = Integer.MIN_VALUE, lastThermalDraw = -1, lastThermalEnergy = -1, lastThermalCoolant = -1;
    private List<? extends com.rieno.gadgetsandgizmos.lib.control.ComputeOverclocking.Source> powerCluster = List.of(this);
    private final net.neoforged.neoforge.fluids.capability.IFluidHandler coolantFlow =
            new com.rieno.gadgetsandgizmos.lib.control.ComputeCoolantFlow(this, () -> powerCluster);
    public net.neoforged.neoforge.fluids.capability.IFluidHandler coolantFlow(){ return coolantFlow; }
    private int requestedPower;
    private int dimensionalLinkPower;
    private boolean loading;
    private long inventoryRevision;
    @Override public long inventoryRevision(){ return inventoryRevision; }
    private boolean contentsReleased;
    private final int[] mediaUsage = new int[10];
    private com.rieno.gadgetsandgizmos.lib.control.ComputeMonitorSnapshot monitorSnapshot = com.rieno.gadgetsandgizmos.lib.control.ComputeMonitorSnapshot.NONE;

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                           FUNCTIONS
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    public ComputeModuleBlockEntity(BlockPos pos, BlockState state){
        super(CTBlockEntities.COMPUTE_MODULE.get(), pos, state);
        upperState = state.getBlock().defaultBlockState();
        com.rieno.gadgetsandgizmos.lib.control.ComputeMediaIndicators.track(this);
        com.rieno.gadgetsandgizmos.lib.control.ComputeClusterMonitor.track(this);
        com.rieno.gadgetsandgizmos.lib.control.ComputeOverclocking.track(this);
        com.rieno.gadgetsandgizmos.lib.control.ComputeDimensionalLinks.track(this);
    }
    @Override public boolean computeMonitorEnabled(){
        return com.rieno.gadgetsandgizmos.config.CTConfigs.COMMON_SPEC.isLoaded()
                && com.rieno.gadgetsandgizmos.config.CTConfigs.COMMON.computeModuleTopBlockDisplay.get();
    }
    @Override public com.rieno.gadgetsandgizmos.lib.control.ComputeMonitorSnapshot computeMonitorSnapshot(){ return monitorSnapshot; }
    @Override public void updateComputeMonitor(com.rieno.gadgetsandgizmos.lib.control.ComputeMonitorSnapshot snapshot){
        if(monitorSnapshot.equals(snapshot)) return;
        monitorSnapshot = snapshot;
        if(level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }
    @Override public boolean enabled(){ return com.rieno.gadgetsandgizmos.registry.CTFeatureToggles.isBlockEnabled("compute_module"); }
    private static boolean validUpgrade(int slot, ItemStack stack){
        if(slot == 4 && stack.getItem() instanceof LinkerCassetteItem) return true;
        if(slot == 4 && com.rieno.gadgetsandgizmos.lib.item.EnchantmentItems.stores(stack, GravitationalAttunementEnchantment.KEY)) return true;
        return stack.is(UPGRADE_TAGS.get(slot)) && (!(stack.getItem() instanceof com.rieno.gadgetsandgizmos.lib.control.ComputeUpgradeItem item) || item.enabled());
    }
    @Override public com.rieno.gadgetsandgizmos.lib.control.ComputeThermalState thermalState(){ return thermal; }
    @Override public com.rieno.gadgetsandgizmos.lib.control.ComputePowerDemand.Settings powerSettings(){
        var config = com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER;
        boolean loaded = com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER_SPEC.isLoaded();
        double ratio = com.rieno.gadgetsandgizmos.lib.power.powergrid.PowerGridUnits.fePerWatt();
        if(!Double.isFinite(ratio) || ratio <= 0) ratio = loaded ? config.computeFePerWatt.get() : 10;
        return new com.rieno.gadgetsandgizmos.lib.control.ComputePowerDemand.Settings(
                loaded ? config.computeTier1Watts.get() : 70, loaded ? config.computeTier2Watts.get() : 140,
                loaded ? config.computeTier3Watts.get() : 240, ratio);
    }
    @Override public int loadFeAtLimit(){
        return com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER_SPEC.isLoaded()
                ? com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER.overclockLoadFeAtLimit.get() : 20000;
    }
    @Override public void powerDemand(List<? extends com.rieno.gadgetsandgizmos.lib.control.ComputeOverclocking.Source> modules, int energyPerTick){
        powerCluster = modules;
        requestedPower = energyPerTick;
    }
    @Override public net.neoforged.neoforge.energy.IEnergyStorage electricalInput(){ return thermal.energyInput(); }
    @Override public net.neoforged.neoforge.energy.IEnergyStorage dimensionalLinkEnergy(){ return thermal.energy(); }
    @Override public int dimensionalLinkEnergyPerTick(){ return EnderLinkItem.energyPerTick(); }
    @Override public boolean dimensionalLinkAvailable(){ return enabled() && !thermal.shutdown(); }
    @Override public void dimensionalLinkDemand(int cost, List<? extends com.rieno.gadgetsandgizmos.lib.control.ComputeDimensionalLinks.Source> cluster){
        dimensionalLinkPower = cost;
        powerCluster = cluster.stream().filter(com.rieno.gadgetsandgizmos.lib.control.ComputeOverclocking.Source.class::isInstance)
                .map(com.rieno.gadgetsandgizmos.lib.control.ComputeOverclocking.Source.class::cast).toList();
        synchronizePower();
    }
    @Override public void dimensionalLinkChanged(boolean active){ syncModule(2); }
    public boolean hasEnderLink(){ return com.rieno.gadgetsandgizmos.lib.control.ComputeDimensionalLinks.installedCluster(this); }
    @Override public List<? extends BlockEntity> electricalMembers(){
        return powerCluster.stream().filter(BlockEntity.class::isInstance).map(BlockEntity.class::cast).toList();
    }
    @Override public double requiredVoltage(){ return 240; }
    @Override public double demandWatts(){
        return !thermal.shutdown() ? com.rieno.gadgetsandgizmos.lib.control.ComputePowerDemand.watts(
                (int)Math.min(Integer.MAX_VALUE, (long)(overclockSettings().enabled() ? requestedPower : 0) + dimensionalLinkPower), powerSettings()) : 0;
    }
    @Override public void synchronizePower(){
        if(com.rieno.gadgetsandgizmos.lib.power.powergrid.PowerGridUnits.available())
            com.rieno.gadgetsandgizmos.lib.power.powergrid.PowerGridConsumers.synchronize(this);
    }
    @Override public com.rieno.gadgetsandgizmos.lib.control.ComputeOverclocking.Settings overclockSettings(){
        var config = com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER;
        boolean loaded = com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER_SPEC.isLoaded();
        double warmup = loaded ? config.overclockWarmupHeatMultiplier.get() : 4;
        double sustained = loaded ? config.overclockSustainedHeatMultiplier.get() : 2.5;
        double heat = (loaded ? config.overclockHeatPerFullLoad.get() : .1) * 1.1;
        double start = loaded ? config.overclockHeatWarmupStart.get() : 40;
        double end = Math.max(start + .01, loaded ? config.overclockHeatWarmupEnd.get() : 75);
        heat *= com.rieno.gadgetsandgizmos.lib.control.ComputeThermalState.cpuHeatMultiplier(thermal.temperature(), warmup, sustained, start, end);
        return new com.rieno.gadgetsandgizmos.lib.control.ComputeOverclocking.Settings(
                loaded && config.moduleOverclocking.get(), loaded ? config.overclockFePerQuantum.get() : 10,
                loaded ? config.overclockLoadQuantumMicros.get() : 5, loaded ? config.overclockMultiplier.get() : 1.25,
                heat, loaded ? config.overclockPassiveCooling.get() : .0005);
    }
    @Override public com.rieno.gadgetsandgizmos.lib.control.ComputeCooling.Settings coolingSettings(){
        return com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER_SPEC.isLoaded()
                ? com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER.coolingSettings()
                : com.rieno.gadgetsandgizmos.lib.control.ComputeCooling.Settings.DEFAULT;
    }
    @Override public com.rieno.gadgetsandgizmos.lib.control.ComputeCooling.BoilerSettings boilerSettings(){
        return com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER_SPEC.isLoaded()
                ? com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER.boilerSettings()
                : com.rieno.gadgetsandgizmos.lib.control.ComputeCooling.BoilerSettings.DEFAULT;
    }
    @Override public int temperatureFeAtSeething(){
        return com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER_SPEC.isLoaded()
                ? com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER.overclockTemperatureFeAtSeething.get() : 9500;
    }
    @Override public double temperatureFeReference(){
        return com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER_SPEC.isLoaded()
                ? com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER.overclockTemperatureFeReference.get() : 90;
    }
    @Override public com.rieno.gadgetsandgizmos.lib.control.ComputeCooling.BoilerSettings boilerCoolingSettings(){
        return com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER_SPEC.isLoaded()
                ? com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER.boilerCoolingSettings()
                : com.rieno.gadgetsandgizmos.lib.control.ComputeCooling.BoilerSettings.TRANSFER_REFERENCE;
    }
    @Override public com.rieno.gadgetsandgizmos.lib.control.ComputeOverclockDemand.Settings demandSettings(){
        return com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER_SPEC.isLoaded()
                ? com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER.demandSettings()
                : com.rieno.gadgetsandgizmos.lib.control.ComputeOverclockDemand.Settings.DEFAULT;
    }
    @Override public double heatExponent(){
        return com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER_SPEC.isLoaded()
                ? com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER.overclockHeatExponent.get() : 3;
    }
    @Override public com.rieno.gadgetsandgizmos.lib.control.ComputeCooling.TransferSettings transferSettings(){
        var settings = com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER_SPEC.isLoaded()
                ? com.rieno.gadgetsandgizmos.config.CTConfigs.SERVER.transferSettings()
                : com.rieno.gadgetsandgizmos.lib.control.ComputeCooling.TransferSettings.DEFAULT.withTemperatureBoostLimit(10);
        return thermal.overclocked() ? settings.withAmbientTemperature(OVERCLOCK_IDLE_TEMPERATURE) : settings;
    }
    @Override public void thermalChanged(){
        setChanged();
        int temperature = (int)Math.round(thermal.temperature() * 10);
        int draw = thermal.energyPerTick(), energy = thermal.energy().getEnergyStored(), coolant = thermal.coolantStored();
        boolean changed = temperature != lastThermalTemperature || draw != lastThermalDraw || energy != lastThermalEnergy || coolant != lastThermalCoolant;
        if(level != null && (lastOverclocked != thermal.overclocked() || lastShutdown != thermal.shutdown()
                || changed && Math.floorMod(level.getGameTime() + worldPosition.asLong(), 20L) == 0)){
            lastThermalTemperature = temperature; lastThermalDraw = draw; lastThermalEnergy = energy; lastThermalCoolant = coolant;
            syncModule(6);
        }
        lastOverclocked = thermal.overclocked(); lastShutdown = thermal.shutdown();
    }
    public boolean hasGravityBook(){
        return inventories().stream().anyMatch(slots -> com.rieno.gadgetsandgizmos.lib.item.EnchantmentItems.stores(slots.getStackInSlot(4), GravitationalAttunementEnchantment.KEY));
    }
    @Override public void overclockTick(boolean active){
        if(level == null || level.isClientSide) return;
        if(active && !thermal.shutdown() && thermal.temperature() < OVERCLOCK_IDLE_TEMPERATURE){
            thermal.synchronize(OVERCLOCK_IDLE_TEMPERATURE, false);
        }
        var body = active && hasGravityBook() ? com.rieno.gadgetsandgizmos.lib.physics.SableLevelApi.containing(this) : null;
        if(body == null) com.rieno.gadgetsandgizmos.lib.physics.SubLevelGravityEmitters.remove(this, level);
        else com.rieno.gadgetsandgizmos.lib.physics.SubLevelGravityEmitters.publish(this, body, GravitationalAttunementEnchantment.configuredUp(body));
        boolean next = body != null && com.rieno.gadgetsandgizmos.lib.physics.SubLevelGravityEmitters.active(body);
        if(next != localGravityActive){ localGravityActive = next; syncModule(); }
    }
    private void addLocalGravityStatus(List<Component> lines){
        if(level == null) return;
        boolean installed = false, active = false;
        for(var pos : multiblock().members()){
            var module = find(level, pos);
            if(module == null) continue;
            installed |= module.hasGravityBook(); active |= module.localGravityActive;
        }
        if(installed) lines.add(Component.translatable("createthrusters.compute_module.local_gravity",
                Component.translatable(active ? "createthrusters.compute_module.gravity_active" : "createthrusters.compute_module.gravity_inactive"))
                .withStyle(active ? ChatFormatting.GREEN : ChatFormatting.GRAY));
    }
    @Override public @Nullable BlockHoverDetails.Details hoverDetails(Vec3 localHit){
        if(!enabled()) return null;
        var layers = new ArrayList<SlottedInventoryInspection.Layer>();
        for(int layer = 0; layer < inventories().size(); layer++){
            double offset = layer == 1 || getBlockState().getValue(ComputeModuleBlock.ON_SCM) ? .5D : 0;
            layers.add(new SlottedInventoryInspection.Layer(inventory(layer), offset));
        }
        var contents = SlottedInventoryInspection.contents(layers, ComputeModuleBlock.SLOTS, getBlockState().getValue(ComputeModuleBlock.FACING));
        var selected = SlottedInventoryInspection.hovered(contents, localHit);
        var lines = new ArrayList<Component>();
        if(selected != null){
            lines.add(Component.translatable("createthrusters.compute_module.hover.slot", selected.index() + 1).withStyle(ChatFormatting.AQUA));
            lines.add(selected.item().getHoverName().copy().withStyle(ChatFormatting.WHITE));
            if(layers.size() > 1) lines.add(moduleLayerLabel(selected.layer()));
            addLocalGravityStatus(lines);
            lines.add(Component.translatable("createthrusters.compute_module.hover.remove").withStyle(ChatFormatting.GRAY));
            return new BlockHoverDetails.Details(lines, selected.shape(), 0x70D9FF);
        }
        lines.add(Component.translatable("block.createthrusters.compute_module").withStyle(ChatFormatting.AQUA));
        addClusterSummary(lines);
        addLocalGravityStatus(lines);
        if(contents.isEmpty()) lines.add(Component.translatable("createthrusters.compute_module.hover.empty").withStyle(ChatFormatting.GRAY));
        for(int layer = 0; layer < layers.size(); layer++){
            int selectedLayer = layer;
            var installed = contents.stream().filter(slot -> slot.layer() == selectedLayer).toList();
            if(installed.isEmpty()) continue;
            if(layers.size() > 1) lines.add(moduleLayerLabel(layer));
            for(var slot : installed) lines.add(Component.translatable("createthrusters.compute_module.hover.installed", slot.index() + 1,
                    slot.item().getHoverName()).withStyle(ChatFormatting.WHITE));
        }
        return new BlockHoverDetails.Details(lines, Shapes.empty(), 0x70D9FF);
    }
    // The optional Create contract delegates its tooltip to the shared hover API
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking){
        if(!enabled()) return false;
        return com.rieno.gadgetsandgizmos.lib.interaction.BlockHoverTargets.appendTooltip(this, tooltip, isPlayerSneaking,
                Component.translatable("block.createthrusters.compute_module").withStyle(ChatFormatting.AQUA),
                Component.translatable("createthrusters.compute_module.hover.sneak").withStyle(ChatFormatting.DARK_GRAY));
    }

    // Total the hardware of every module in this connected cluster
    private void addClusterSummary(List<Component> lines){
        if(level == null) return;
        List<com.rieno.gadgetsandgizmos.lib.control.UpgradeModule> cluster = new ArrayList<>();
        int modules = 0;
        for(BlockPos pos : multiblock().members()){
            var module = find(level, pos);
            if(module == null) continue;
            cluster.add(module);
            modules += module.moduleCount();
        }
        lines.add(Component.translatable("createthrusters.compute_module.hover.cluster", modules).withStyle(ChatFormatting.GRAY));
        int cores = 0;
        long mhz = 0, ram = 0, ssd = 0;
        for(var item : com.rieno.gadgetsandgizmos.lib.control.ComputeResources.hardware(cluster)){
            switch(item.kind()){
                case CPU -> { cores += item.cores(); mhz = Math.max(mhz, item.capacity()); }
                case RAM -> ram += item.capacity();
                case SSD -> ssd += item.capacity();
                case MINIDISK -> {}
            }
        }
        var operating = com.rieno.gadgetsandgizmos.lib.control.ComputeOverclocking.telemetry(cluster);
        if(Boolean.TRUE.equals(operating.get("overclocked")) || Boolean.TRUE.equals(operating.get("thermal_shutdown"))){
            lines.add(Component.translatable(Boolean.TRUE.equals(operating.get("thermal_shutdown"))
                    ? "createthrusters.compute_module.thermal_shutdown" : "createthrusters.compute_module.overclocked").withStyle(ChatFormatting.GOLD));
            lines.add(Component.translatable("createthrusters.compute_module.temperature",
                    String.format(java.util.Locale.ROOT, "%.1f", ((Number)operating.get("temperature")).doubleValue())).withStyle(ChatFormatting.WHITE));
        }
        if(cores > 0) lines.add(Component.translatable("createthrusters.compute_module.hover.cluster_cpu", cores, mhz).withStyle(ChatFormatting.WHITE));
        if(ram > 0) lines.add(Component.translatable("createthrusters.compute_module.hover.cluster_ram", bytes(ram)).withStyle(ChatFormatting.WHITE));
        if(ssd > 0) lines.add(Component.translatable("createthrusters.compute_module.hover.cluster_ssd", bytes(ssd)).withStyle(ChatFormatting.WHITE));
    }

    private static String bytes(long amount){
        double val = amount;
        String[] units = {"B", "KB", "MB", "GB"};
        int unit = 0;
        while(val >= 1024 && unit < units.length - 1){ val /= 1024; unit++; }
        return (val == Math.rint(val) ? String.valueOf((long)val) : String.format(java.util.Locale.ROOT, "%.1f", val)) + " " + units[unit];
    }

    private static Component moduleLayerLabel(int layer){
        return Component.translatable(layer == 0 ? "createthrusters.compute_module.hover.lower" : "createthrusters.compute_module.hover.upper")
                .withStyle(ChatFormatting.GRAY);
    }
    public SingleItemSlotInventory inventory(){ return inventory; }
    @Override public void mediaUsage(int layer, int slot, int status){
        int index = layer * 5 + slot;
        if(mediaUsage[index] == status) return;
        mediaUsage[index] = status; syncModule();
    }
    @Override public List<com.rieno.gadgetsandgizmos.lib.blockentity.BlockEntityLightLayers.Light> lightLayers(){
        return List.of();
    }
    @Override public List<com.rieno.gadgetsandgizmos.lib.blockentity.BlockEntityItemLayers.ItemLayer> itemLayers(){
        var layers = new ArrayList<com.rieno.gadgetsandgizmos.lib.blockentity.BlockEntityItemLayers.ItemLayer>();
        for(int layer = 0; layer < inventories().size(); layer++){
            ItemStack stack = inventory(layer).getStackInSlot(4);
            if(stack.isEmpty() || stack.getItem() instanceof LinkerCassetteItem
                    || stack.getItem() instanceof com.rieno.gadgetsandgizmos.lib.control.DimensionalLinkUpgrade
                    || com.rieno.gadgetsandgizmos.lib.item.EnchantmentItems.stores(stack, GravitationalAttunementEnchantment.KEY)) continue;
            double offset = layer == 1 || getBlockState().getValue(ComputeModuleBlock.ON_SCM) ? .5D : 0;
            double right = .5D;
            layers.add(new com.rieno.gadgetsandgizmos.lib.blockentity.BlockEntityItemLayers.ItemLayer(stack,
                    new net.minecraft.world.phys.Vec3((4.5D - right) / 16, 3.5D / 16 + offset, 1.25D / 16),
                    getBlockState().getValue(ComputeModuleBlock.FACING), new net.minecraft.world.phys.Vec3(4D / 14, 4D / 14, 1), 90));
        }
        return List.copyOf(layers);
    }
    @Override public List<com.rieno.gadgetsandgizmos.lib.blockentity.BlockEntityItemLayers.InsertedItemLayer> insertedItemLayers(){
        var layers = new ArrayList<com.rieno.gadgetsandgizmos.lib.blockentity.BlockEntityItemLayers.InsertedItemLayer>();
        for(int layer = 0; layer < inventories().size(); layer++){
            ItemStack stack = inventory(layer).getStackInSlot(4);
            if(!(stack.getItem() instanceof LinkerCassetteItem)) continue;
            double offset = layer == 1 || getBlockState().getValue(ComputeModuleBlock.ON_SCM) ? .5D : 0;
            layers.add(new com.rieno.gadgetsandgizmos.lib.blockentity.BlockEntityItemLayers.InsertedItemLayer(
                    stack, CassetteSlots.MODEL, CassetteSlots.COMPUTE, getBlockState().getValue(ComputeModuleBlock.FACING),
                    net.minecraft.core.Direction.SOUTH, offset, CassetteSlots.INSERTION));
        }
        return List.copyOf(layers);
    }

    @Override public List<ItemStack> targetMedia(){
        var media = new ArrayList<ItemStack>();
        for(var slots : inventories()){
            ItemStack stack = slots.getStackInSlot(4);
            if(stack.getItem() instanceof LinkerCassetteItem) media.add(stack);
        }
        return List.copyOf(media);
    }
    @Override public List<com.rieno.gadgetsandgizmos.lib.blockentity.BlockEntityModelLayers.PartialLayer> partialModelLayers(){
        var layers = new ArrayList<com.rieno.gadgetsandgizmos.lib.blockentity.BlockEntityModelLayers.PartialLayer>();
        for(int layer = 0; layer < inventories().size(); layer++){
            ItemStack media = inventory(layer).getStackInSlot(4);
            boolean ender = media.getItem() instanceof com.rieno.gadgetsandgizmos.lib.control.DimensionalLinkUpgrade;
            if(!ender && !com.rieno.gadgetsandgizmos.lib.item.EnchantmentItems.stores(media, GravitationalAttunementEnchantment.KEY)) continue;
            double offset = layer == 1 || getBlockState().getValue(ComputeModuleBlock.ON_SCM) ? .5D : 0;
            layers.add(new com.rieno.gadgetsandgizmos.lib.blockentity.BlockEntityModelLayers.PartialLayer(
                    ResourceLocation.fromNamespaceAndPath("createthrusters", "block/compute_module/" + (ender ? "ender_upgrade" : "book")), new Vec3(0, offset, 0),
                    getBlockState().getValue(ComputeModuleBlock.FACING)));
        }
        return List.copyOf(layers);
    }
    public SingleItemSlotInventory inventory(int layer){
        if(layer == 0) return inventory;
        if(layer == 1 && getBlockState().getValue(ComputeModuleBlock.STACKED)) return upperInventory;
        throw new IndexOutOfBoundsException("No module in layer " + layer);
    }
    @Override public List<SingleItemSlotInventory> inventories(){
        return getBlockState().getValue(ComputeModuleBlock.STACKED) ? List.of(inventory, upperInventory) : List.of(inventory);
    }

    public BlockState upperModuleState(){
        return upperState.setValue(ComputeModuleBlock.FACING, getBlockState().getValue(ComputeModuleBlock.FACING))
                .setValue(ComputeModuleBlock.ON_SCM, false).setValue(ComputeModuleBlock.STACKED, false);
    }

    @Override public boolean hasRemovableLayer(){
        return getBlockState().getValue(ComputeModuleBlock.STACKED) || hasShipControlModule();
    }

    // Remove one compute half while retaining the lower module and its stored upgrades
    @Override public @Nullable com.rieno.gadgetsandgizmos.lib.blockentity.RemovableBlockLayers.RemovedLayer removeTopLayer(){
        if(level == null || level.isClientSide || level.getBlockEntity(worldPosition) != this || !hasRemovableLayer()) return null;
        boolean stacked = getBlockState().getValue(ComputeModuleBlock.STACKED);
        var storage = stacked ? upperInventory : inventory;
        List<ItemStack> contents = new ArrayList<>();
        for(int idx = 0; idx < storage.getSlots(); idx++){
            ItemStack stack = storage.getStackInSlot(idx);
            if(!stack.isEmpty()) contents.add(stack.copy());
        }
        ItemStack component = new ItemStack(getBlockState().getBlock());
        if(stacked){
            BlockState remaining = getBlockState().setValue(ComputeModuleBlock.STACKED, false);
            if(!level.setBlock(worldPosition, remaining, 3)) return null;
            setBlockState(remaining);
            loading = true;
            try{
                for(int idx = 0; idx < upperInventory.getSlots(); idx++) upperInventory.setStackInSlot(idx, ItemStack.EMPTY);
            }finally{ loading = false; }
            upperState = remaining.getBlock().defaultBlockState();
            syncModule();
        }else{
            if(CTBlocks.SHIP_CONTROL_MODULE == null) return null;
            BlockState remaining = CTBlocks.SHIP_CONTROL_MODULE.get().defaultBlockState()
                    .setValue(ShipControlModuleBlock.FACING, getBlockState().getValue(ComputeModuleBlock.FACING));
            CompoundTag data = shipModuleData.copy();
            if(!com.rieno.gadgetsandgizmos.lib.blockentity.BlockEntityContentsDrops.preserve(this,
                    () -> level.setBlock(worldPosition, remaining, 3))) return null;
            BlockEntity restored = level.getBlockEntity(worldPosition);
            if(restored != null){
                restored.loadWithComponents(data, level.registryAccess());
                restored.setChanged();
                level.sendBlockUpdated(worldPosition, remaining, remaining, 3);
            }
        }
        return new com.rieno.gadgetsandgizmos.lib.blockentity.RemovableBlockLayers.RemovedLayer(component, contents);
    }

    public void setUpperSlotLit(int slot, boolean lit){
        if(level == null || level.isClientSide || !getBlockState().getValue(ComputeModuleBlock.STACKED)) return;
        upperState = upperModuleState().setValue(ComputeModuleBlock.SLOT_LIT.get(slot), lit);
        syncModule();
    }

    @Override public List<com.rieno.gadgetsandgizmos.lib.blockentity.BlockEntityModelLayers.Layer> modelLayers(){
        return getBlockState().getValue(ComputeModuleBlock.STACKED)
                ? List.of(new com.rieno.gadgetsandgizmos.lib.blockentity.BlockEntityModelLayers.Layer(upperModuleState(), new net.minecraft.world.phys.Vec3(0, .5D, 0)))
                : List.of();
    }
    @Override public boolean hasControlModule(){ return hasShipControlModule(); }
    @Override public boolean isControlModuleSupported(){
        return hasControlModule() && level != null
                && level.hasChunkAt(worldPosition.below())
                && getBlockState().canSurvive(level, worldPosition);
    }
    @Override public @Nullable UUID controlModulePlacerId(){ return shipModulePlacerId(); }
    @Override public boolean interact(net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand, net.minecraft.world.phys.BlockHitResult hit){
        return level != null && ComputeModuleBlock.interact(level, worldPosition, player, hand, hit);
    }

    public boolean hasShipControlModule(){ return getBlockState().getValue(ComputeModuleBlock.ON_SCM); }
    public @Nullable UUID shipModulePlacerId(){ return shipModuleData.hasUUID("Placer") ? shipModuleData.getUUID("Placer") : null; }
    public void setShipModuleData(CompoundTag data){ shipModuleData = data.copy(); setChanged(); }

    @Override public void onLoad(){
        super.onLoad();
        com.rieno.gadgetsandgizmos.lib.control.ComputeDimensionalLinks.track(this);
        com.rieno.gadgetsandgizmos.lib.sound.AmbientSoundSources.track(this);
        BlockShapeInteractionTarget.register(this);
        if(level == null || level.isClientSide) return;
        for(var slots : inventories()) for(int slot = 0; slot < slots.getSlots(); slot++){
            var stack = slots.getStackInSlot(slot);
            if(stack.getItem() instanceof LinkerCassetteItem){ observeCassette(stack); setChanged(); }
            if(stack.getItem() instanceof com.rieno.gadgetsandgizmos.lib.control.ComputeUpgradeItem item && item.media()){
                com.rieno.gadgetsandgizmos.lib.script.PortableMedia.id(stack); setChanged();
            }
        }
        BlockState state = getBlockState();
        for(int idx = 0; idx < 4; idx++){
            state = state.setValue(ComputeModuleBlock.SLOT_INSTALLED.get(idx), !inventory.getStackInSlot(idx).isEmpty());
            upperState = upperState.setValue(ComputeModuleBlock.SLOT_INSTALLED.get(idx), !upperInventory.getStackInSlot(idx).isEmpty());
        }
        if(state != getBlockState()) level.setBlock(worldPosition, state, 3);
    }

    // Resolve both standalone modules and the live snapshot beneath an embedded ACC
    @Override public void setRemoved(){
        com.rieno.gadgetsandgizmos.lib.control.ComputeDimensionalLinks.untrack(this);
        super.setRemoved();
    }

    @Override public void onChunkUnloaded(){
        com.rieno.gadgetsandgizmos.lib.control.ComputeDimensionalLinks.untrack(this);
        super.onChunkUnloaded();
    }

    public static @Nullable ComputeModuleBlockEntity find(Level level, BlockPos pos){
        var module = com.rieno.gadgetsandgizmos.lib.control.UpgradeModuleConnections.find(level, pos);
        return module instanceof ComputeModuleBlockEntity compute ? compute : null;
    }

    @Override public java.util.Collection<BlockPos> outlineBlocks(){ return multiblock().members(); }

    public ConnectedBlockGroup multiblock(){
        return ConnectedBlockGroup.discover(worldPosition, pos -> level != null && level.isLoaded(pos),
                pos -> find(level, pos) != null, 4096);
    }

    @Override public com.rieno.gadgetsandgizmos.lib.sound.AmbientSoundSources.Snapshot ambientSoundSnapshot(){
        var group = multiblock();
        int modules = 0;
        boolean allowed = enabled() && group.complete();
        for(var pos : group.members()){
            var member = find(level,pos);
            if(member != null) modules += member.moduleCount();
            if(accAt(pos)) allowed = false;
            for(var side : net.minecraft.core.Direction.values()) if(accAt(pos.relative(side))) allowed = false;
        }
        var bounds = new net.minecraft.world.phys.AABB(Vec3.atLowerCornerOf(group.min()),Vec3.atLowerCornerOf(group.max().offset(1,1,1)));
        return new com.rieno.gadgetsandgizmos.lib.sound.AmbientSoundSources.Snapshot(
                com.rieno.gadgetsandgizmos.registry.CTSoundEvents.COMPUTE_CLUSTER.get(),group.members(),bounds,
                ambientSoundRange(),allowed && modules >= 2 ? .35F : 0);
    }

    private boolean accAt(BlockPos pos){
        return level != null && level.isLoaded(pos) && (level.getBlockEntity(pos) instanceof AdvancedContraptionControllerBlockEntity
                || level.getBlockState(pos).getBlock() instanceof AdvancedContraptionControllerBlock);
    }

    // Synchronize occupied parts and their default lights after a slot changes
    private void inventoryChanged(int slot){
        inventoryRevision++;
        if(loading || level == null || level.isClientSide) return;
        com.rieno.gadgetsandgizmos.lib.control.ComputeDimensionalLinks.invalidate(this);
        level.invalidateCapabilities(worldPosition);
        boolean upper = slot >= 5;
        int idx = slot % 5;
        ItemStack installed = (upper ? upperInventory : inventory).getStackInSlot(idx);
        if(installed.getItem() instanceof LinkerCassetteItem) observeCassette(installed);
        if(installed.getItem() instanceof com.rieno.gadgetsandgizmos.lib.control.ComputeUpgradeItem item && item.media())
            com.rieno.gadgetsandgizmos.lib.script.PortableMedia.id(installed);
        boolean occupied = !installed.isEmpty();
        BlockState state = (upper ? upperModuleState() : getBlockState()).setValue(ComputeModuleBlock.SLOT_LIT.get(idx), occupied);
        if(idx < 4) state = state.setValue(ComputeModuleBlock.SLOT_INSTALLED.get(idx), occupied);
        if(upper) upperState = state;
        else{
            setBlockState(state);
            if(level.getBlockEntity(worldPosition) == this) level.setBlock(worldPosition, state, 3);
        }
        syncModule();
    }

    private void syncModule(){ syncModule(3); }
    private void observeCassette(ItemStack stack){
        ContraptionNetworkLinkerData.ensureStoredIdentity(stack);
        var serverLevel = com.rieno.gadgetsandgizmos.lib.physics.SableLevelApi.serverLevel(level);
        if(serverLevel != null) ContraptionNetworkLinkerTracker.get(serverLevel.getServer()).observeLinker(serverLevel, stack);
    }
    private void syncModule(int flags){
        if(level == null || level.isClientSide || isRemoved()
                || level instanceof net.minecraft.server.level.ServerLevel server && !server.getServer().isRunning()) return;
        BlockEntity owner = com.rieno.gadgetsandgizmos.lib.physics.WorldSpaces.loadedBlockEntity(level,
                com.rieno.gadgetsandgizmos.lib.physics.WorldSpaces.containingId(this), worldPosition);
        if(owner == null) return;
        setChanged();
        if(owner == this) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), flags);
        else if(com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockEntities.save(this)) return;
        else if(owner instanceof com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockEntityProvider controller)
            controller.setEmbeddedBlockState(getBlockState(), null, saveWithFullMetadata(level.registryAccess()));
    }

    public List<ItemStack> takeRemovalDrops(){
        if(contentsReleased) return List.of();
        List<ItemStack> drops = contentsDrops();
        contentsReleased = true;
        boolean previous = loading;
        loading = true;
        try{ com.rieno.gadgetsandgizmos.lib.blockentity.BlockEntityContentsDrops.drain(inventories()); }
        finally{ loading = previous; }
        return drops;
    }
    public List<ItemStack> contentsDrops(){
        if(contentsReleased) return List.of();
        List<ItemStack> drops = new ArrayList<>();
        for(var storage : inventories()){
            for(int idx = 0; idx < storage.getSlots(); idx++){
                ItemStack stack = storage.getStackInSlot(idx);
                if(!stack.isEmpty()) drops.add(stack.copy());
            }
        }
        if(getBlockState().getValue(ComputeModuleBlock.STACKED)) drops.add(new ItemStack(getBlockState().getBlock()));
        if(hasShipControlModule() && CTBlocks.SHIP_CONTROL_MODULE != null) drops.add(new ItemStack(CTBlocks.SHIP_CONTROL_MODULE.get()));
        return drops;
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider){
        super.saveAdditional(tag, provider);
        tag.put("Thermal", thermal.save(provider));
        tag.putBoolean("LocalGravityActive", localGravityActive);
        tag.put("Inventory", inventory.serializeNBT(provider));
        tag.putIntArray("MediaUsage", mediaUsage);
        if(getBlockState().getValue(ComputeModuleBlock.STACKED)){
            tag.put("UpperInventory", upperInventory.serializeNBT(provider));
            tag.put("UpperState", net.minecraft.nbt.NbtUtils.writeBlockState(upperModuleState()));
        }
        if(!shipModuleData.isEmpty()) tag.put("ShipModule", shipModuleData.copy());
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider){
        super.loadAdditional(tag, provider);
        inventoryRevision++;
        thermal.load(tag.getCompound("Thermal"), provider);
        localGravityActive = tag.getBoolean("LocalGravityActive");
        loading = true;
        try{
            inventory.deserializeNBT(provider, tag.getCompound("Inventory"));
            upperInventory.deserializeNBT(provider, tag.getCompound("UpperInventory"));
        }
        finally{ loading = false; }
        upperState = tag.contains("UpperState")
                ? net.minecraft.nbt.NbtUtils.readBlockState(provider.lookupOrThrow(Registries.BLOCK), tag.getCompound("UpperState"))
                : getBlockState().getBlock().defaultBlockState();
        shipModuleData = tag.getCompound("ShipModule").copy();
        int[] usage = tag.getIntArray("MediaUsage");
        java.util.Arrays.fill(mediaUsage, 0); System.arraycopy(usage, 0, mediaUsage, 0, Math.min(usage.length, mediaUsage.length));
        monitorSnapshot = com.rieno.gadgetsandgizmos.lib.control.ComputeMonitorSnapshot.fromTag(
                tag.getCompound(com.rieno.gadgetsandgizmos.lib.control.ComputeMonitorSnapshot.TAG));
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider provider){
        var tag = saveWithoutMetadata(provider);
        tag.put(com.rieno.gadgetsandgizmos.lib.control.ComputeMonitorSnapshot.TAG, monitorSnapshot.toTag());
        return tag;
    }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){ return ClientboundBlockEntityDataPacket.create(this); }
}
