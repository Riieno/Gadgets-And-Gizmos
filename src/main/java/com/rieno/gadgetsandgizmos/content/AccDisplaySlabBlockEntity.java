package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockContents;
import com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockEntities;
import com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockEntityProvider;
import com.rieno.gadgetsandgizmos.lib.blockentity.RemovableBlockLayers;
import com.rieno.gadgetsandgizmos.lib.control.ControlModuleCarrier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

// Keep the lower mounted component intact while the display remains a native display surface
public class AccDisplaySlabBlockEntity extends AccDisplayBlockEntity implements EmbeddedBlockEntityProvider, RemovableBlockLayers, ControlModuleCarrier{
    private final EmbeddedBlockContents backing = new EmbeddedBlockContents(this, this::backingChanged);

    public AccDisplaySlabBlockEntity(BlockPos pos, BlockState state){ super(pos, state); }
    @Override public BlockEntity getEmbeddedBlockEntityPreview(){ return backing.preview(); }
    @Override public com.rieno.gadgetsandgizmos.lib.blockentity.EmbeddedBlockShapes.Snapshot getEmbeddedBlockShapeSnapshot(){
        return backing.shapeSnapshot(embeddedBlockOffset());
    }
    @Override public BlockState getEmbeddedBlockState(){ return backing.state(); }
    @Override public void setEmbeddedBlockState(BlockState state, BlockState material, CompoundTag data){ backing.set(state, material, data); }
    @Override public void updateEmbeddedBlockEntity(BlockEntity child){ backing.update(child); }

    @Override public net.minecraft.world.phys.Vec3 embeddedBlockOffset(){
        return getBlockState().getValue(AccDisplaySlabBlock.TOP_COMPONENT) ? new net.minecraft.world.phys.Vec3(0, .5D, 0) : net.minecraft.world.phys.Vec3.ZERO;
    }

    public static com.rieno.gadgetsandgizmos.lib.control.MountedComponentPlacement upperPlacement(
            net.minecraft.world.item.context.UseOnContext ctx, BlockState component){
        if(ctx.getClickedFace() != net.minecraft.core.Direction.UP
                || !(ctx.getLevel().getBlockEntity(ctx.getClickedPos()) instanceof AccDisplaySlabBlockEntity slab)
                || slab.backing.state() != null || slab.getBlockState().getValue(AccDisplaySlabBlock.TOP_COMPONENT)
                || ((AccDisplaySlabBlock)slab.getBlockState().getBlock()).computerMountHeight(slab.getBlockState()) != 8) return null;
        return new com.rieno.gadgetsandgizmos.lib.control.MountedComponentPlacement(ctx,
                slab.getBlockState().setValue(AccDisplaySlabBlock.TOP_COMPONENT, true), component);
    }

    public static void installUpper(com.rieno.gadgetsandgizmos.lib.control.MountedComponentPlacement ctx){
        if(!(ctx.getLevel().getBlockEntity(ctx.getClickedPos()) instanceof AccDisplaySlabBlockEntity slab)) return;
        var child = ((net.minecraft.world.level.block.EntityBlock)ctx.component().getBlock()).newBlockEntity(ctx.getClickedPos(), ctx.component());
        if(child == null) return;
        child.setLevel(ctx.getLevel());
        if(child instanceof ShipControlModuleBlockEntity scm && ctx.getPlayer() != null) scm.setPlacerId(ctx.getPlayer().getUUID());
        slab.setEmbeddedBlockState(ctx.component(), null, child.saveWithFullMetadata(ctx.getLevel().registryAccess()));
    }

    private void backingChanged(){
        setChanged();
        if(level != null && !level.isClientSide) sendData();
    }

    @Override public boolean hasRemovableLayer(){ return backing.state() != null; }
    @Override public RemovedLayer removeTopLayer(){
        if(getBlockState().getValue(AccDisplaySlabBlock.TOP_COMPONENT)){
            var state = backing.state();
            var child = backing.preview();
            var contents = child instanceof ComputeModuleBlockEntity module ? module.takeRemovalDrops()
                    : EmbeddedCopycatBlockSnapshot.consumedItems(child);
            if(child != null) child.setRemoved();
            backing.set(null, null, null);
            setBlockState(getBlockState().setValue(AccDisplaySlabBlock.TOP_COMPONENT, false));
            level.setBlock(worldPosition, getBlockState(), 3);
            if(state != null && state.getBlock() instanceof ShipControlModuleBlock) ShipPermissions.unclaim(level, worldPosition);
            return new RemovedLayer(new ItemStack(state.getBlock()), contents);
        }
        return backing.restore() ? new RemovedLayer(new ItemStack(getBlockState().getBlock()), List.of()) : null;
    }

    public List<ItemStack> backingDrops(){
        if(backing.state() == null || backing.restoring()) return List.of();
        var drops = new ArrayList<ItemStack>();
        drops.add(new ItemStack(backing.state().getBlock()));
        drops.addAll(EmbeddedCopycatBlockSnapshot.consumedItems(backing.preview()));
        return drops;
    }

    @Override public boolean hasControlModule(){
        var child = backing.preview();
        var carrier = EmbeddedBlockEntities.find(child, ControlModuleCarrier.class);
        return carrier != null && carrier.hasControlModule() || child instanceof ShipControlModuleBlockEntity;
    }
    @Override public boolean isControlModuleSupported(){
        if(level == null || !hasControlModule()) return false;
        var child = backing.preview();
        var carrier = EmbeddedBlockEntities.find(child, ControlModuleCarrier.class);
        if(carrier != null) return carrier.isControlModuleSupported();
        var state = backing.state();
        return state != null
                && state.getBlock() instanceof com.rieno.gadgetsandgizmos.lib.control.ControlModuleMount mount
                && mount.isSupported(state, level, worldPosition);
    }

    @Override public java.util.UUID controlModulePlacerId(){
        var child = backing.preview();
        var carrier = EmbeddedBlockEntities.find(child, ControlModuleCarrier.class);
        if(carrier != null) return carrier.controlModulePlacerId();
        var identity = EmbeddedBlockEntities.find(child, com.rieno.gadgetsandgizmos.lib.control.ControlModuleIdentity.class);
        return identity == null ? null : identity.placerId();
    }

    @Override public CompoundTag clientSnapshot(HolderLookup.Provider provider){
        var tag = super.clientSnapshot(provider);
        backing.write(tag, provider, true);
        return tag;
    }

    @Override protected CompoundTag writeIncrementalUpdate(HolderLookup.Provider provider){
        var tag = super.writeIncrementalUpdate(provider);
        backing.write(tag, provider, true);
        return tag;
    }

    @Override protected void write(CompoundTag tag, HolderLookup.Provider provider, boolean clientPacket){
        super.write(tag, provider, clientPacket);
        backing.write(tag, provider, clientPacket);
    }
    @Override protected void read(CompoundTag tag, HolderLookup.Provider provider, boolean clientPacket){
        super.read(tag, provider, clientPacket);
        backing.read(tag, provider);
    }
}
