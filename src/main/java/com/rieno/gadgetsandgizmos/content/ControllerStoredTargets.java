package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.lib.discovery.TargetBindingCopies;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.UUID;

// Keep copied targets in the controller without sharing the inserted linker's identity or bindings
final class ControllerStoredTargets{
    private CompoundTag root = new CompoundTag();
    private int revision;
    private List<ContraptionNetworkLinkerData.LinkedTarget> cachedTargets = List.of();
    private List<ContraptionNetworkLinkerData.LinkedArea> cachedAreas = List.of();

    CompoundTag snapshot(){
        CompoundTag tag = root.copy();
        tag.putInt("Revision", revision);
        return tag;
    }

    void read(CompoundTag tag){
        root = tag.copy();
        revision = Math.max(0, root.getInt("Revision"));
        root.remove("Revision");
        refreshCache();
    }

    List<ContraptionNetworkLinkerData.LinkedTarget> targets(){
        return cachedTargets;
    }

    List<ContraptionNetworkLinkerData.LinkedArea> areas(){
        return cachedAreas;
    }

    boolean pull(ItemStack linker){ return pull(ContraptionNetworkLinkerData.storageRootSnapshot(linker, false)); }

    boolean pull(CompoundTag source){
        CompoundTag next = ContraptionNetworkLinkerData.writeClientEditRoot(ItemStack.EMPTY,
                merge(targets(), ContraptionNetworkLinkerData.readTargets(source)),
                TargetBindingCopies.merge(areas(), ContraptionNetworkLinkerData.readAreas(source),
                        ContraptionNetworkLinkerData.LinkedArea::id, (saved, incoming) -> saved),
                root.contains("EditMode") ? ContraptionNetworkLinkerData.LinkMode.byId(root.getString("EditMode"))
                        : ContraptionNetworkLinkerData.LinkMode.byId(source.getString("EditMode")),
                ContraptionNetworkLinkerData.TargetMode.FACE);
        copyBindings(next, root); copyBindings(next, source);
        return replace(next);
    }

    private static void copyBindings(CompoundTag target, CompoundTag source){
        CompoundTag channels = target.getCompound("ChannelBinds").copy(); channels.merge(source.getCompound("ChannelBinds")); target.put("ChannelBinds", channels);
        var entries = TargetBindingCopies.merge(ContraptionNetworkLinkerData.readCustomEntryBindings(target),
                ContraptionNetworkLinkerData.readCustomEntryBindings(source), tag -> tag.getString("Id"), (saved, incoming) -> incoming);
        var tags = new net.minecraft.nbt.ListTag(); entries.forEach(tag -> tags.add(tag.copy())); target.put("CustomEntryBinds", tags);
    }

    void push(ItemStack linker){
        CompoundTag next = ContraptionNetworkLinkerData.writeClientEditRoot(ItemStack.EMPTY,
                merge(ContraptionNetworkLinkerData.readTargets(linker), targets()),
                TargetBindingCopies.merge(ContraptionNetworkLinkerData.readAreas(linker), areas(),
                        ContraptionNetworkLinkerData.LinkedArea::id, (saved, incoming) -> saved),
                ContraptionNetworkLinkerData.getEditMode(linker), ContraptionNetworkLinkerData.getTargetMode(linker));
        ContraptionNetworkLinkerData.writeRoot(linker,
                ContraptionNetworkLinkerData.mergeRootWithExistingBindings(linker, next));
    }

    boolean edit(CompoundTag edited, int expectedRevision){
        if(expectedRevision != revision) return false;
        CompoundTag next = ContraptionNetworkLinkerData.sanitizeAndMergeClientEdit(edited, root);
        if(next == null) return false;
        next.put("Targets", ContraptionNetworkLinkerData.writeRoot(merge(List.of(), ContraptionNetworkLinkerData.readTargets(next)),
                ContraptionNetworkLinkerData.LinkMode.OUTPUT).get("Targets"));
        replace(next);
        return true;
    }

    boolean replaceTargets(List<ContraptionNetworkLinkerData.LinkedTarget> targets){
        if(cachedTargets.equals(targets)) return false;
        CompoundTag next = root.copy();
        next.put("Targets", ContraptionNetworkLinkerData.writeRoot(targets,
                ContraptionNetworkLinkerData.LinkMode.OUTPUT).get("Targets"));
        return replace(next);
    }

    private boolean replace(CompoundTag next){
        if(root.equals(next)) return false;
        root = next.copy();
        revision++;
        refreshCache();
        return true;
    }

    private void refreshCache(){
        cachedTargets = List.copyOf(ContraptionNetworkLinkerData.readTargets(root));
        cachedAreas = List.copyOf(ContraptionNetworkLinkerData.readAreas(root));
    }

    // Retain destination aliases and add only missing faces when the same target is copied again
    static List<ContraptionNetworkLinkerData.LinkedTarget> merge(
            List<ContraptionNetworkLinkerData.LinkedTarget> destination,
            List<ContraptionNetworkLinkerData.LinkedTarget> source){
        return TargetBindingCopies.merge(destination, source, ControllerStoredTargets::identity,
                (saved, incoming) -> new ContraptionNetworkLinkerData.LinkedTarget(saved.blockPos(), saved.subLevelId(),
                        saved.blockId(), saved.label().isBlank() ? incoming.label() : saved.label(), saved.mode(), saved.scope(),
                        TargetBindingCopies.merge(saved.faces(), incoming.faces(),
                                face -> face.face().getSerializedName() + ":" + face.signalKey(), (a, b) -> a)).withDimension(saved.dimension()));
    }

    private static Identity identity(ContraptionNetworkLinkerData.LinkedTarget target){
        return new Identity(target.blockPos(), target.subLevelId(), target.blockId(), target.mode(), target.scope(), target.dimension());
    }

    private record Identity(BlockPos pos, UUID subLevelId, String blockId,
                            ContraptionNetworkLinkerData.LinkMode mode, ContraptionNetworkLinkerData.TargetScope scope, String dimension){}
}
