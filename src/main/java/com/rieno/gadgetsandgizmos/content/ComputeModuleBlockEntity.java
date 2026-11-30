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
    private boolean loading;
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
        return stack.is(UPGRADE_TAGS.get(slot)) && (!(stack.getItem() instanceof com.rieno.gadgetsandgizmos.lib.control.ComputeUpgradeItem item) || item.enabled());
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
            lines.add(Component.translatable("createthrusters.compute_module.hover.remove").withStyle(ChatFormatting.GRAY));
            return new BlockHoverDetails.Details(lines, selected.shape(), 0x70D9FF);
        }
        lines.add(Component.translatable("block.createthrusters.compute_module").withStyle(ChatFormatting.AQUA));
        addClusterSummary(lines);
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
        var lights = new ArrayList<com.rieno.gadgetsandgizmos.lib.blockentity.BlockEntityLightLayers.Light>();
        for(int layer = 0; layer < inventories().size(); layer++) for(int slot = 0; slot < 5; slot++){
            var stack = inventory(layer).getStackInSlot(slot);
            if(!(stack.getItem() instanceof com.rieno.gadgetsandgizmos.lib.control.ComputeUpgradeItem item) || !item.media()) continue;
            if(!(layer == 1 ? upperModuleState() : getBlockState()).getValue(ComputeModuleBlock.SLOT_LIT.get(slot))) continue;
            double x = slot == 4 ? 2 : 13 - slot * 2;
            double offset = layer == 1 || getBlockState().getValue(ComputeModuleBlock.ON_SCM) ? .5D : 0;
            lights.add(new com.rieno.gadgetsandgizmos.lib.blockentity.BlockEntityLightLayers.Light(x / 16, 5D / 16, 1D / 16, 1D / 16,
                    offset, getBlockState().getValue(ComputeModuleBlock.FACING), com.rieno.gadgetsandgizmos.lib.control.ComputeMediaIndicators.color(mediaUsage[layer * 5 + slot])));
        }
        return List.copyOf(lights);
    }
    @Override public List<com.rieno.gadgetsandgizmos.lib.blockentity.BlockEntityItemLayers.ItemLayer> itemLayers(){
        var layers = new ArrayList<com.rieno.gadgetsandgizmos.lib.blockentity.BlockEntityItemLayers.ItemLayer>();
        for(int layer = 0; layer < inventories().size(); layer++){
            ItemStack stack = inventory(layer).getStackInSlot(4);
            if(stack.isEmpty()) continue;
            double offset = layer == 1 || getBlockState().getValue(ComputeModuleBlock.ON_SCM) ? .5D : 0;
            layers.add(new com.rieno.gadgetsandgizmos.lib.blockentity.BlockEntityItemLayers.ItemLayer(stack,
                    new net.minecraft.world.phys.Vec3(4.5D / 16, 3.5D / 16 + offset, 1.25D / 16),
                    getBlockState().getValue(ComputeModuleBlock.FACING), new net.minecraft.world.phys.Vec3(5D / 14, 5D / 14, 1), 90));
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
    @Override public @Nullable UUID controlModulePlacerId(){ return shipModulePlacerId(); }
    @Override public boolean interact(net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand, net.minecraft.world.phys.BlockHitResult hit){
        return level != null && ComputeModuleBlock.interact(level, worldPosition, player, hand, hit);
    }

    public boolean hasShipControlModule(){ return getBlockState().getValue(ComputeModuleBlock.ON_SCM); }
    public @Nullable UUID shipModulePlacerId(){ return shipModuleData.hasUUID("Placer") ? shipModuleData.getUUID("Placer") : null; }
    public void setShipModuleData(CompoundTag data){ shipModuleData = data.copy(); setChanged(); }

    @Override public void onLoad(){
        super.onLoad();
        BlockShapeInteractionTarget.register(this);
        if(level == null || level.isClientSide) return;
        for(var slots : inventories()) for(int slot = 0; slot < slots.getSlots(); slot++){
            var stack = slots.getStackInSlot(slot);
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
    public static @Nullable ComputeModuleBlockEntity find(Level level, BlockPos pos){
        var module = com.rieno.gadgetsandgizmos.lib.control.UpgradeModuleConnections.find(level, pos);
        return module instanceof ComputeModuleBlockEntity compute ? compute : null;
    }

    @Override public java.util.Collection<BlockPos> outlineBlocks(){ return multiblock().members(); }

    public ConnectedBlockGroup multiblock(){
        return ConnectedBlockGroup.discover(worldPosition, pos -> level != null && level.isLoaded(pos),
                pos -> find(level, pos) != null, 4096);
    }

    // Synchronize occupied parts and their default lights after a slot changes
    private void inventoryChanged(int slot){
        if(loading || level == null || level.isClientSide) return;
        boolean upper = slot >= 5;
        int idx = slot % 5;
        ItemStack installed = (upper ? upperInventory : inventory).getStackInSlot(idx);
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

    private void syncModule(){
        setChanged();
        if(level == null || level.isClientSide) return;
        BlockEntity owner = level.getBlockEntity(worldPosition);
        if(owner == this) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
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
