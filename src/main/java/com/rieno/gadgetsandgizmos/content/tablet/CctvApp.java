package com.rieno.gadgetsandgizmos.content.tablet;

/*--------------------------------------------------------##---------------------------------------------------------

=======================================================================================================================
                                                        IMPORTS
=======================================================================================================================

------------------------------------------------------------##-----------------------------------------------------*/

import com.rieno.gadgetsandgizmos.lib.text.LocalizedText;
import net.minecraft.network.chat.Component;
import com.rieno.gadgetsandgizmos.lib.text.UserMessageException;
import com.rieno.gadgetsandgizmos.compat.simulated.SimulatedHelper;
import com.rieno.gadgetsandgizmos.content.CameraBlockEntity;
import com.rieno.gadgetsandgizmos.content.DiagnosticTabletAppStorage;
import com.rieno.gadgetsandgizmos.content.DiagnosticTabletBlockEntity;
import com.rieno.gadgetsandgizmos.content.DiagnosticTabletData;
import com.rieno.gadgetsandgizmos.content.DiagnosticTabletItem;
import com.rieno.gadgetsandgizmos.lib.tablet.TabletAppAccess;
import com.rieno.gadgetsandgizmos.lib.tablet.TabletAppPurchaseScope;
import com.rieno.gadgetsandgizmos.lib.tablet.TabletAction;
import com.rieno.gadgetsandgizmos.lib.tablet.TabletActionContext;
import com.rieno.gadgetsandgizmos.lib.tablet.TabletStorageApi;
import com.rieno.gadgetsandgizmos.lib.view.ViewControlInput;
import com.rieno.gadgetsandgizmos.lib.view.ViewControlSessions;
import com.rieno.gadgetsandgizmos.lib.view.ViewReference;
import com.rieno.gadgetsandgizmos.lib.view.ViewSceneStreams;
import com.rieno.gadgetsandgizmos.lib.view.ViewSourceBindings;
import com.rieno.gadgetsandgizmos.registry.CTFeatureToggles;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

// Bind loaded cameras to a tablet and authorize their individual controls
final class CctvApp{
    private CctvApp(){}

    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                            FUNCTIONS
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Handle each action through the existing authenticated tablet channel
    static String execute(TabletActionContext ctx, TabletAction action) throws Exception{
        CompoundTag data = DiagnosticTabletAppStorage.data(ctx.player().server, ctx.sourceTabletId(), action.appId());
        ViewSourceBindings bindings = ViewSourceBindings.fromTag(data.getList("CameraSources", Tag.TAG_COMPOUND));
        String val = action.arguments().getOrDefault("value", "");
        String selected = data.getString("SelectedCamera");
        switch(action.actionId()){
            case "pair" -> {
                var selections = DiagnosticTabletAppStorage.selections(ctx.player().server, ctx.sourceTabletId(), action.appId());
                if(selections.isEmpty()) throw new UserMessageException(Component.translatable("createthrusters.text.use_reader_mode_on_a_camera_first"));
                var binding = selections.getLast();
                var be = SimulatedHelper.findLoadedBlockEntityExact(ctx.player().level(), binding.subLevelId(), binding.pos());
                if(!(be instanceof CameraBlockEntity camera)) throw new UserMessageException(Component.translatable("createthrusters.text.cctv_can_only_bind_cameras"));
                TabletAppTargets.requireAccess(ctx, camera);
                if(ctx.player().distanceToSqr(camera.viewPose(0).position()) > 256){
                    throw new UserMessageException(Component.translatable("createthrusters.text.bind_the_camera_from_within_16_blocks"));
                }
                ViewReference ref = ViewReference.of(camera);
                bindings = bindings.add(ref, binding.label());
                selected = bindings.entries().getLast().key();
                DiagnosticTabletAppStorage.clearSelections(ctx.player().server, ctx.sourceTabletId(), action.appId());
            }
            case "select_camera" -> { requireBinding(bindings, val); selected = val; }
            case "forget" -> { requireBinding(bindings, val); bindings = bindings.remove(val); }
            case "rename" -> {
                String[] parts = val.split("\\|", 2);
                if(parts.length != 2) throw new UserMessageException(Component.translatable("createthrusters.text.choose_a_camera_and_its_name"));
                requireBinding(bindings, parts[0]);
                bindings = bindings.rename(parts[0], parts[1]);
            }
            case "control" -> {
                String[] parts = val.split("\\|", 2);
                if(parts.length != 2 || parts[1].length() > 512) throw new UserMessageException(Component.translatable("createthrusters.text.invalid_camera_controls"));
                var entry = requireBinding(bindings, parts[0]);
                var src = entry.source().resolve(ctx.player().level());
                if(!(src instanceof CameraBlockEntity camera)) throw new UserMessageException(Component.translatable("createthrusters.text.the_camera_is_unloaded_or_in_another_dimension"));
                TabletAppTargets.requireAccess(ctx, camera);
                ViewControlInput input = ViewControlInput.fromTag(TagParser.parseTag(parts[1]));
                if(!ViewControlSessions.apply(ctx.player(), entry.source(), input)){
                    throw new UserMessageException(Component.translatable("createthrusters.text.the_camera_is_being_controlled_by_another_player"));
                }
                return "";
            }
            case "interact_hit" -> {
                var entry = requireBinding(bindings, val);
                var src = entry.source().resolve(ctx.player().level());
                if(!(src instanceof CameraBlockEntity camera)) throw new UserMessageException(Component.translatable("createthrusters.text.the_camera_is_unloaded_or_in_another_dimension"));
                TabletAppTargets.requireAccess(ctx, camera);
                com.rieno.gadgetsandgizmos.lib.view.ViewBlockInteractions.interact(ctx.player(), entry.source());
                return "";
            }
            case "refresh" -> {}
            case "take_control" -> {
                var entry = requireBinding(bindings, val);
                var src = entry.source().resolve(ctx.player().level());
                if(!(src instanceof CameraBlockEntity camera)) throw new UserMessageException(Component.translatable("createthrusters.text.the_camera_is_unloaded_or_in_another_dimension"));
                TabletAppTargets.requireAccess(ctx, camera);
                if(!com.rieno.gadgetsandgizmos.lib.view.RemoteViewSessions.open(ctx.player(), entry.source()))
                    throw new UserMessageException(Component.translatable("createthrusters.text.the_camera_is_being_controlled_by_another_player"));
                return "";
            }
            default -> throw new UserMessageException(Component.translatable("createthrusters.text.unknown_cctv_action"));
        }
        boolean found = false;
        for(var entry : bindings.entries()) if(entry.key().equals(selected)) found = true;
        if(!found) selected = bindings.entries().isEmpty() ? "" : bindings.entries().getFirst().key();
        ViewSourceBindings next = bindings;
        String nextSelected = selected;
        if(!"refresh".equals(action.actionId())){
            TabletStorageApi.storage().updateApp(ctx.sourceTabletId(), action.appId(), tag -> {
                tag.put("CameraSources", next.toTag());
                tag.putString("SelectedCamera", nextSelected);
                return tag;
            });
        }
        CompoundTag snapshot = snapshot(ctx, bindings, selected);
        var sources = new java.util.LinkedHashSet<ViewReference>();
        for(Tag raw : snapshot.getList("Cameras", Tag.TAG_COMPOUND)){
            CompoundTag camera = (CompoundTag)raw;
            if(camera.getBoolean("Available")){
                var ref = ViewReference.fromTag(camera);
                if(ref != null) sources.add(ref);
            }
        }
        ViewSceneStreams.authorize(ctx.player(), ctx.sourceTabletId(), sources, new CameraFeedAccess(ctx.sourceTabletId(),
                ctx.player().level().dimension(), ctx.placed(), ctx.sourceSubLevelId(), ctx.sourceBlockPos()));
        PaidTabletApps.snapshot(ctx, action.appId(), snapshot);
        return "";
    }
    /*--------------------------------------------------------##---------------------------------------------------------

    =======================================================================================================================
                                                            HELPERS
    =======================================================================================================================

    ------------------------------------------------------------##-----------------------------------------------------*/

    // Keep camera bindings visible if an individual control command is denied
    static CompoundTag snapshot(TabletActionContext ctx){
        CompoundTag data = DiagnosticTabletAppStorage.data(ctx.player().server, ctx.sourceTabletId(), PaidTabletApps.CCTV.id());
        return snapshot(ctx, ViewSourceBindings.fromTag(data.getList("CameraSources", Tag.TAG_COMPOUND)),
                data.getString("SelectedCamera"));
    }
    private static CompoundTag snapshot(TabletActionContext ctx, ViewSourceBindings bindings, String selected){
        CompoundTag snapshot = new CompoundTag();
        ListTag cameras = new ListTag();
        for(var entry : bindings.entries()){
            CompoundTag tag = entry.source().toTag();
            tag.putString("Key", entry.key());
            tag.putString("Name", entry.name());
            var src = entry.source().resolve(ctx.player().level());
            if(src instanceof CameraBlockEntity camera && com.rieno.gadgetsandgizmos.lib.access.WorldAccessPolicy.canAccessLocal(
                    ctx.player(), ctx.player().serverLevel(), entry.source().subLevelId(), entry.source().blockPos())){
                tag.putBoolean("Available", true);
                tag.put("Controls", camera.viewControlState().toTag());
            }
            cameras.add(tag);
        }
        snapshot.put("Cameras", cameras);
        snapshot.putString("SelectedCamera", selected);
        LocalizedText.put(snapshot, "Help", Component.translatable("createthrusters.text.use_reader_mode_to_bind_cameras_select_a_feed_to_control_it"));
        return snapshot;
    }
    // Resolve controls only against sources already bound to this tablet
    private static ViewSourceBindings.Entry requireBinding(ViewSourceBindings bindings, String key){
        return bindings.entries().stream().filter(entry -> entry.key().equals(key)).findFirst()
                .orElseThrow(() -> new UserMessageException(Component.translatable("createthrusters.text.this_camera_is_not_bound_to_the_tablet")));
    }

    // Recheck the live tablet and binding when a visible feed renews between app snapshots.
    private record CameraFeedAccess(UUID tabletId, ResourceKey<Level> dimension, boolean placed,
                                    @Nullable UUID subLevel, @Nullable BlockPos pos) implements ViewSceneStreams.Access{
        @Override public boolean canStreamView(ServerPlayer player, ViewReference reference){
            var app = PaidTabletApps.CCTV;
            if(!dimension.equals(player.level().dimension()) || !CTFeatureToggles.isItemEnabled("diagnostic_tablet")
                    || !hasTablet(player) || !TabletAppAccess.canUse(app, TabletAppPurchaseScope.PLAYER, player.getUUID(), tabletId)
                    || !TabletStorageApi.storage().installedApps(tabletId).contains(app.id())) return false;
            var data = DiagnosticTabletAppStorage.data(player.server, tabletId, app.id());
            for(Tag raw : data.getList("CameraSources", Tag.TAG_COMPOUND)){
                if(reference.equals(ViewReference.fromTag((CompoundTag)raw))) return true;
            }
            return false;
        }

        private boolean hasTablet(ServerPlayer player){
            if(!placed) return matches(player.getMainHandItem()) || matches(player.getOffhandItem());
            if(pos == null || !(SimulatedHelper.findLoadedBlockEntityExact(player.level(), subLevel, pos)
                    instanceof DiagnosticTabletBlockEntity tablet) || !matches(tablet.state())) return false;
            var center = SimulatedHelper.toGlobalWorldPosition(tablet, pos.getCenter());
            return center != null && player.distanceToSqr(center) <= 256.0D;
        }

        private boolean matches(ItemStack stack){
            return stack.getItem() instanceof DiagnosticTabletItem && matches(DiagnosticTabletData.read(stack));
        }

        private boolean matches(DiagnosticTabletData.State state){
            return tabletId.equals(state.tabletId()) && PaidTabletApps.CCTV.id().equals(state.app());
        }
    }
}
