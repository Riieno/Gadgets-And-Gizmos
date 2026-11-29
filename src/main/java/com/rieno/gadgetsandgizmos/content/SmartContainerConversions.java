package com.rieno.gadgetsandgizmos.content;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.CreateThrusters;
import com.rieno.gadgetsandgizmos.lib.create.CreateStorageContainers;
import com.rieno.gadgetsandgizmos.lib.create.MultiFluidTanks;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.rieno.gadgetsandgizmos.lib.inventory.ContainerNetworkAccess;
import com.rieno.gadgetsandgizmos.lib.inventory.ContainerStorageNetworks;
import com.rieno.gadgetsandgizmos.lib.inventory.LocalResourceStorage;
import com.rieno.gadgetsandgizmos.lib.inventory.LocalResourceStorages;
import com.rieno.gadgetsandgizmos.lib.inventory.ResourceRouting;
import com.rieno.gadgetsandgizmos.lib.tablet.MountedTabletState;
import com.rieno.gadgetsandgizmos.lib.blockentity.StoredBlock;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Nameable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.attachment.AttachmentSyncHandler;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.util.INBTSerializable;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Supplier;

// Turn existing Create and Create addon storage into Smart Containers without replacing the block
public final class SmartContainerConversions{
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        CONSTANTS
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    public static final TagKey<Block> CONVERTIBLE = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "smart_convertible"));
    public static final TagKey<Block> NOT_CONVERTIBLE = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(CreateThrusters.MOD_ID, "smart_conversion_blacklist"));
    public static final DeferredRegister<AttachmentType<?>> REGISTRAR =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, CreateThrusters.MOD_ID);
    public static final Supplier<AttachmentType<Converted>> CONVERTED = REGISTRAR.register("smart_container",
            () -> AttachmentType.<CompoundTag, Converted>serializable(() -> new Converted()).sync(new Sync()).build());
    private static final ThreadLocal<int[]> BYPASS = ThreadLocal.withInitial(() -> new int[1]);
    private static final Set<BlockEntity> CLIENT_TRACKED = Collections.newSetFromMap(new WeakHashMap<>());
    private SmartContainerConversions(){}

    // Persist the converted kind and the mounted tablet's tab and presentation
    public static final class Converted implements INBTSerializable<CompoundTag>{
        private final MountedTabletState tablet = new MountedTabletState();
        private CreateStorageContainers.Kind kind = CreateStorageContainers.Kind.ITEMS;
        private ContainerNetworkAccess network;
        // The placed tablet consumed by the conversion, returned when the container converts back
        private CompoundTag storedTablet;

        public Converted(){ tablet.setPresentation(MountedTabletState.Presentation.TABLET); }

        Converted(CreateStorageContainers.Kind kind, MountedTabletState.Presentation presentation, String tab,
                  CompoundTag storedTablet){
            this();
            this.kind = kind == null ? CreateStorageContainers.Kind.ITEMS : kind;
            this.storedTablet = storedTablet == null ? null : storedTablet.copy();
            tablet.setPresentation(presentation);
            tablet.select(tab);
        }

        // Copy this conversion onto another member of the same multiblock
        Converted copy(){ return new Converted(kind, tablet.presentation(), tablet.tab(), storedTablet); }

        public MountedTabletState tablet(){ return tablet; }
        public CreateStorageContainers.Kind kind(){ return kind; }
        public CompoundTag storedTablet(){ return storedTablet; }

        @Override public CompoundTag serializeNBT(HolderLookup.Provider provider){
            var tag = new CompoundTag();
            tag.putString("Kind", kind.id());
            tablet.write(tag);
            if(storedTablet != null) tag.put("StoredTablet", storedTablet.copy());
            return tag;
        }

        // Tanks toggle their fluid through their windows; other converted storage only toggles the tablet
        @Override public void deserializeNBT(HolderLookup.Provider provider, CompoundTag tag){
            var stored = CreateStorageContainers.Kind.fromId(tag.getString("Kind"));
            kind = stored == null ? CreateStorageContainers.Kind.ITEMS : stored;
            storedTablet = tag.contains("StoredTablet") ? tag.getCompound("StoredTablet").copy() : null;
            tablet.read(tag);
            if(kind != CreateStorageContainers.Kind.FLUIDS && tablet.presentation() != MountedTabletState.Presentation.NONE){
                tablet.setPresentation(MountedTabletState.Presentation.TABLET);
            }
        }
    }

    // Record synced block entities on the client so their panels can be drawn without a renderer of their own
    private static final class Sync implements AttachmentSyncHandler<Converted>{
        @Override public void write(RegistryFriendlyByteBuf buf, Converted val, boolean initialSync){
            buf.writeNbt(val.serializeNBT(buf.registryAccess()));
        }

        @Override public Converted read(IAttachmentHolder holder, RegistryFriendlyByteBuf buf, Converted prev){
            var res = prev == null ? new Converted() : prev;
            var tag = buf.readNbt();
            if(tag != null) res.deserializeNBT(buf.registryAccess(), tag);
            if(holder instanceof BlockEntity be) synchronized(CLIENT_TRACKED){ CLIENT_TRACKED.add(be); }
            return res;
        }
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        PRELOAD / SETUP
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Converted members report their original storage as local resources, never their network facade
    public static void register(){
        LocalResourceStorages.register(be -> !bypassing() && state(be) != null ? (LocalResourceStorage)() -> local(be) : null);
        MultiFluidTanks.require(tank -> kind(tank) == CreateStorageContainers.Kind.FLUIDS);
    }

    // Register ahead of the owning mods so converted storage answers with its network facade first
    public static void registerCapabilities(RegisterCapabilitiesEvent evt){
        List<Block> blocks = new ArrayList<>();
        for(Block block : BuiltInRegistries.BLOCK) if(block instanceof EntityBlock) blocks.add(block);
        Block[] targets = blocks.toArray(Block[]::new);
        if(targets.length == 0) return;
        evt.registerBlock(Capabilities.ItemHandler.BLOCK, (level, pos, state, be, side) -> {
            var network = network(be, CreateStorageContainers.Kind.ITEMS);
            return network == null ? null : (IItemHandler)network;
        }, targets);
        evt.registerBlock(Capabilities.FluidHandler.BLOCK, (level, pos, state, be, side) -> {
            var network = network(be, CreateStorageContainers.Kind.FLUIDS);
            return network == null ? null : (IFluidHandler)network;
        }, targets);
        evt.registerBlock(Capabilities.EnergyStorage.BLOCK, (level, pos, state, be, side) -> {
            var network = network(be, CreateStorageContainers.Kind.ENERGY);
            return network == null ? null : (IEnergyStorage)network;
        }, targets);
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        FUNCTIONS
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Get the conversion owned by the multiblock controller, falling back to the member's copy
    public static Converted state(BlockEntity target){
        if(target == null) return null;
        var root = CreateStorageContainers.controller(target);
        var res = root.getExistingDataOrNull(CONVERTED);
        if(res != null || root == target) return res;
        var own = target.getExistingDataOrNull(CONVERTED);
        // A reformed multiblock may promote a block placed after conversion; give it the member's state
        if(own != null && root.getLevel() != null && !root.getLevel().isClientSide){
            root.setData(CONVERTED, own.copy());
            root.syncData(CONVERTED);
            root.getLevel().invalidateCapabilities(root.getBlockPos());
        }
        return own;
    }

    public static boolean converted(BlockEntity target){ return state(target) != null; }

    public static CreateStorageContainers.Kind kind(BlockEntity target){
        var state = state(target);
        return state == null ? null : state.kind();
    }

    // Native Smart Containers and storage which already routes through a network are never converted
    public static CreateStorageContainers.Kind convertible(BlockEntity target){
        if(target == null) return null;
        var root = CreateStorageContainers.controller(target);
        if(SmartContainerTablets.nativeSmart(root) || root instanceof MountedTabletState.Host
                || root instanceof LocalResourceStorage) return null;
        BYPASS.get()[0]++;
        try{ return CreateStorageContainers.kind(root, CONVERTIBLE, NOT_CONVERTIBLE); }
        finally{ BYPASS.get()[0]--; }
    }

    // Offer the conversion app on storage that can be converted or reverted
    public static boolean offered(BlockEntity support){ return converted(support) || convertible(support) != null; }

    // A converted tank can only return to Create's single-fluid storage while it holds at most one fluid
    public static boolean revertBlocked(BlockEntity target){
        return target != null && CreateStorageContainers.controller(target) instanceof FluidTankBlockEntity tank
                && converted(tank) && MultiFluidTanks.fluidCount(tank) > 1;
    }

    // Converted Create tanks show or hide their fluid through Create's own windows
    public static boolean contentsToggle(BlockEntity target){
        return CreateStorageContainers.controller(target) instanceof FluidTankBlockEntity && !SmartContainerTablets.nativeSmart(target)
                && kind(target) == CreateStorageContainers.Kind.FLUIDS;
    }

    // Apply or remove the conversion on every loaded member of the target's multiblock
    public static boolean setSmart(BlockEntity target, boolean smart){ return setSmart(target, smart, null); }

    // Converting consumes the placed tablet; converting back puts that tablet where it was
    public static boolean setSmart(BlockEntity target, boolean smart, BlockEntity consumedTablet){
        if(target == null || target.getLevel() == null || target.getLevel().isClientSide) return false;
        var root = CreateStorageContainers.controller(target);
        var prev = state(root);
        if(smart == (prev != null)) return false;
        var kind = smart ? convertible(root) : null;
        if(smart && kind == null || !smart && revertBlocked(root)) return false;
        CompoundTag stored = smart ? takeTablet(consumedTablet) : prev.storedTablet();
        // Tanks start with the tablet beside whatever fluid view their windows already give
        var presentation = smart && root instanceof FluidTankBlockEntity tank && kind == CreateStorageContainers.Kind.FLUIDS
                && Boolean.TRUE.equals(tank.getExtraData()) ? MountedTabletState.Presentation.BOTH : MountedTabletState.Presentation.TABLET;
        if(root instanceof FluidTankBlockEntity tank){
            if(smart && kind == CreateStorageContainers.Kind.FLUIDS) MultiFluidTanks.enable(tank);
            else if(!smart) MultiFluidTanks.disable(tank);
        }
        for(var member : CreateStorageContainers.members(root)){
            if(smart) member.setData(CONVERTED, new Converted(kind, presentation, "contents", stored));
            else member.removeData(CONVERTED);
            member.syncData(CONVERTED);
            member.getLevel().invalidateCapabilities(member.getBlockPos());
        }
        ContainerStorageNetworks.invalidate();
        if(!smart) StoredBlock.restore(root.getLevel(), stored);
        return true;
    }

    // Take the placed tablet off the container, keeping its item form for when its spot is no longer free
    private static CompoundTag takeTablet(BlockEntity tablet){
        if(!(tablet instanceof DiagnosticTabletBlockEntity placed) || tablet.getLevel() == null) return null;
        var item = new net.minecraft.world.item.ItemStack(placed.getBlockState().getBlock());
        DiagnosticTabletData.write(item, placed.state());
        DiagnosticTabletMediaApp.writePlayback(item, placed.playback());
        return StoredBlock.take(placed.getLevel(), placed.getBlockPos(), item);
    }

    // Save and resend one member after its mounted tablet state changed
    public static void changed(BlockEntity member){
        if(member == null || member.getLevel() == null || member.getLevel().isClientSide) return;
        member.setChanged();
        member.syncData(CONVERTED);
    }

    // Ensure a member which joined after conversion carries the controller's state
    static Converted adopt(BlockEntity member){
        var own = member.getExistingDataOrNull(CONVERTED);
        if(own != null) return own;
        var root = state(member);
        if(root == null || member.getLevel() == null || member.getLevel().isClientSide) return root;
        var res = member.setData(CONVERTED, root.copy());
        member.syncData(CONVERTED);
        return res == null ? member.getExistingDataOrNull(CONVERTED) : res;
    }

    // Keep the original block name and prefix it for Jade
    public static Component displayName(BlockEntity target){
        Component name = target instanceof Nameable nameable && nameable.hasCustomName() ? nameable.getDisplayName()
                : target.getBlockState().getBlock().getName();
        return Component.translatable("createthrusters.smart_container.converted_name", name);
    }

    public static ResourceRouting.Pool localResources(BlockEntity target){ return local(target); }

    // Get synced client members that still carry a conversion
    public static List<BlockEntity> clientTracked(){
        List<BlockEntity> res = new ArrayList<>();
        synchronized(CLIENT_TRACKED){
            CLIENT_TRACKED.removeIf(be -> be.isRemoved() || !be.hasData(CONVERTED));
            res.addAll(CLIENT_TRACKED);
        }
        return res;
    }

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                        HELPERS
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    private static boolean bypassing(){ return BYPASS.get()[0] > 0; }

    // Resolve the block's own capabilities while this mod's network providers stand aside
    private static ResourceRouting.Pool local(BlockEntity target){
        BYPASS.get()[0]++;
        try{ return ResourceRouting.access(target, null); }
        finally{ BYPASS.get()[0]--; }
    }

    private static ContainerNetworkAccess network(BlockEntity be, CreateStorageContainers.Kind kind){
        if(be == null || bypassing() || be.getLevel() == null || be.getLevel().isClientSide) return null;
        var state = state(be);
        if(state == null || state.kind() != kind) return null;
        var own = be.getExistingDataOrNull(CONVERTED);
        if(own == null) return new ContainerNetworkAccess(be);
        if(own.network == null) own.network = new ContainerNetworkAccess(be);
        return own.network;
    }
}
