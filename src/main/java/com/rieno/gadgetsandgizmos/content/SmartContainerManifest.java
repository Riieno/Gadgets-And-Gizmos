package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.compat.simulated.SimulatedHelper;
import com.rieno.gadgetsandgizmos.lib.access.WorldAccessPolicy;
import com.rieno.gadgetsandgizmos.lib.inventory.ContainerAutomation;
import com.rieno.gadgetsandgizmos.lib.inventory.ContainerAutomationStore;
import com.rieno.gadgetsandgizmos.lib.inventory.ContainerContentsSnapshot;
import com.rieno.gadgetsandgizmos.lib.inventory.ContainerNetworkSnapshot;
import com.rieno.gadgetsandgizmos.lib.inventory.ContainerStorageNetworks;
import com.rieno.gadgetsandgizmos.lib.physics.SableLevelApi;
import com.rieno.gadgetsandgizmos.lib.tablet.TabletAppDefinition;
import com.rieno.gadgetsandgizmos.lib.tablet.TabletTabDefinition;
import com.rieno.gadgetsandgizmos.neoforge.network.DiagnosticTabletActionPayload;
import com.rieno.gadgetsandgizmos.neoforge.network.DiagnosticTabletAppSnapshotPayload;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.Set;
import java.util.UUID;

// A dedicated container app which is never registered in the handheld app catalogue or store
public final class SmartContainerManifest{
    public static final ResourceLocation ID = DiagnosticTabletData.appId("smart_container_manifest");
    public static final TabletAppDefinition APP = new TabletAppDefinition(ID,
            Component.translatable("createthrusters.smart_container_manifest.title"), Component.empty(), 0xFFDCB75F,
            List.of(tab("contents"), tab("resources"), tab("network"), tab("storage"), tab("transfers"), tab("revert")),
            DiagnosticTabletData.appId("textures/gui/apps/smart_container_manifest.png"), Set.of(), true);
    private SmartContainerManifest(){}

    private static TabletTabDefinition tab(String id){
        return new TabletTabDefinition(id, Component.translatable("createthrusters.smart_container_manifest." + id),
                List.of("refresh"));
    }

    // Use the experimental controller's worker storage topology
    public static List<BlockEntity> linkedStorage(BlockEntity source){
        if(!(source instanceof AdvancedContraptionControllerBlockEntity acc)) return List.of();
        return acc.linkedStorage().stream().filter(target -> !manifestEnabled(target)).toList();
    }

    public static boolean storageNetworkEnabled(BlockEntity source){
        return !com.rieno.gadgetsandgizmos.config.CTConfigs.smartStorageRequiresEnderLink()
                || source instanceof com.rieno.gadgetsandgizmos.lib.control.DimensionalControlAccess.Source controller
                && controller.dimensionalControlActive();
    }

    public static String storageIdentity(BlockEntity storage){
        return storage.getLevel().dimension().location() + "|" + SableLevelApi.containingId(storage) + "|"
                + com.rieno.gadgetsandgizmos.lib.inventory.ContainerStorageIdentity.position(storage.getLevel(), storage.getBlockPos()).asLong();
    }

    public static List<com.rieno.gadgetsandgizmos.lib.inventory.StorageNetworkGroups.Partition<BlockEntity>> storagePartitions(
            BlockEntity source, List<BlockEntity> members){
        if(source instanceof AdvancedContraptionControllerBlockEntity acc){
            var groups = acc.storageNetworkGroups();
            for(var group : groups.groups()) groups.members(group.id(), group.members().stream().map(id -> SmartStorageNetworks.normalize(acc, id)).toList());
            return groups.partition(members, SmartContainerManifest::storageIdentity);
        }
        return List.of(new com.rieno.gadgetsandgizmos.lib.inventory.StorageNetworkGroups.Partition<>(members, false));
    }

    // Manifested containers stay worker targets without joining the smart container network
    private static boolean manifestEnabled(BlockEntity target){
        if(SmartContainerTablets.supports(target)) return false;
        return ShippingManifestBlockEntity.attachedResourceUses(target.getLevel(), target.getBlockPos()) >= 0
                || ManifestTabletStorage.attached(target.getLevel(), target.getBlockPos());
    }

    // Share storage with physically attached bodies using the ship topology's existing actor filters
    static List<UUID> storageSubLevels(BlockEntity source){
        return ShipControlModuleRuntime.discoverConnectedSubLevelsDeep(SableLevelApi.containing(source)).stream()
                .map(body -> body.getUniqueId()).toList();
    }

    public static void handle(ServerPlayer player, DiagnosticTabletActionPayload payload){
        if(!payload.placed() || !ID.equals(payload.appId())) return;
        var selected = SimulatedHelper.findLoadedBlockEntityExact(player.level(), payload.tabletSubLevelId(), payload.tabletPos());
        if(!SmartContainerTablets.supports(selected)) return;
        var target = SmartContainerTablets.controller(selected);
        var global = SimulatedHelper.toGlobalWorldPosition(target, target.getBlockPos().getCenter());
        if(global == null || player.distanceToSqr(global) > 256 || !WorldAccessPolicy.canAccessLocal(
                player, player.serverLevel(), SimulatedHelper.getContainingSubLevelId(target), target.getBlockPos())) return;
        if(!SmartContainerTablets.tabletId(target).equals(payload.sourceTabletId())) return;
        if(APP.tabs().stream().noneMatch(tab -> tab.id().equals(payload.tabId()))) return;
        if("menu_refresh".equals(payload.actionId())){
            if(player.containerMenu instanceof SmartContainerMenu menu && menu.tabletId.equals(payload.sourceTabletId())
                    && menu.targetPos.equals(payload.tabletPos()) && java.util.Objects.equals(menu.subLevelId, payload.tabletSubLevelId())) menu.refreshSnapshot(payload.value());
            return;
        }
        if(("refresh".equals(payload.actionId()) || "background_refresh".equals(payload.actionId()))
                && player.containerMenu instanceof SmartContainerMenu menu && menu.tabletId.equals(payload.sourceTabletId())) return;
        if("search".equals(payload.actionId())){
            if(player.containerMenu instanceof SmartContainerMenu menu && menu.tabletId.equals(payload.sourceTabletId())
                    && menu.targetPos.equals(payload.tabletPos()) && java.util.Objects.equals(menu.subLevelId, payload.tabletSubLevelId())) menu.search(payload.value());
            return;
        }
        if("select".equals(payload.actionId()) && player.containerMenu instanceof SmartContainerMenu menu
                && menu.tabletId.equals(payload.sourceTabletId())){
            menu.clickMenuButton(player, SmartContainerMenu.TABS.indexOf(payload.tabId()));
            return;
        }
        CompoundTag data;
        if("revert".equals(payload.actionId())){
            revert(player, target, payload);
            return;
        }
        try{
            data = snapshot(player, target, payload.tabId(), payload.actionId(), payload.value());
        }catch(IllegalArgumentException ex){
            data = new CompoundTag();
            data.putString("Error", ex.getMessage() == null ? "Container unavailable" : ex.getMessage());
        }
        PacketDistributor.sendToPlayer(player, new DiagnosticTabletAppSnapshotPayload(ID, true,
                payload.sourceTabletId(), payload.tabletSubLevelId(), payload.tabletPos(), data));
    }

    // Convert a converted container back to its normal form, refusing tanks which hold more than one fluid
    private static void revert(ServerPlayer player, BlockEntity target, DiagnosticTabletActionPayload payload){
        if(SmartContainerTablets.nativeSmart(target) || !SmartContainerConversions.converted(target)) return;
        if(!SmartContainerConversions.revertBlocked(target) && SmartContainerConversions.setSmart(target, false)){
            if(player.containerMenu instanceof SmartContainerMenu) player.closeContainer();
            player.displayClientMessage(Component.translatable("createthrusters.smart_conversion.reverted"), true);
            return;
        }
        CompoundTag data = snapshot(player, target, "revert", "refresh", "");
        com.rieno.gadgetsandgizmos.lib.text.LocalizedText.put(data, "Error", Component.translatable(
                SmartContainerConversions.revertBlocked(target) ? "createthrusters.smart_conversion.multiple_fluids"
                        : "createthrusters.smart_conversion.unchanged"));
        PacketDistributor.sendToPlayer(player, new DiagnosticTabletAppSnapshotPayload(ID, true,
                payload.sourceTabletId(), payload.tabletSubLevelId(), payload.tabletPos(), data));
    }

    public static CompoundTag snapshot(ServerPlayer player, BlockEntity target, String tab, String action, String value){
        if(!Set.of("refresh", "background_refresh", "select", "fluid_selection", "powergrid_output", "powergrid_voltage", "powergrid_polarity").contains(action)){
            throw new IllegalArgumentException("This tablet is locked to its container manifest");
        }
        var subLevel = SimulatedHelper.getContainingSubLevelId(target);
        var store = ContainerAutomationStore.get(player.serverLevel());
        ContainerAutomation config = store.find(subLevel, target.getBlockPos());
        if("powergrid_output".equals(action) || "powergrid_voltage".equals(action) || "powergrid_polarity".equals(action)){
            var battery = com.rieno.gadgetsandgizmos.lib.power.ElectricalStorage.find(target);
            if(battery == null || SmartContainerMenu.kind(target) != 2 || !"resources".equals(tab)
                    || !com.rieno.gadgetsandgizmos.lib.power.powergrid.PowerGridUnits.available()){
                throw new IllegalArgumentException("Choose the battery Resources tab");
            }
            String[] args = value.split("\\|", 3);
            net.minecraft.core.BlockPos member;
            net.minecraft.core.Direction face;
            boolean voltage = "powergrid_voltage".equals(action);
            boolean polarity = "powergrid_polarity".equals(action);
            double setting;
            try{
                if(args.length != 3) throw new IllegalArgumentException();
                member = net.minecraft.core.BlockPos.of(Long.parseLong(args[0]));
                face = net.minecraft.core.Direction.byName(args[1]);
                setting = Double.parseDouble(args[2].strip());
                double maximum = voltage ? com.rieno.gadgetsandgizmos.lib.power.ConnectorOutputLimits.MAX_VOLTS
                        : com.rieno.gadgetsandgizmos.lib.power.ConnectorOutputLimits.MAX_WATTS;
                if(face == null || !Double.isFinite(setting) || (polarity ? setting != -1 && setting != 1 : setting < 0 || setting > maximum)){
                    throw new IllegalArgumentException();
                }
            }catch(IllegalArgumentException ex){ throw new IllegalArgumentException(polarity ? "Choose positive or negative voltage polarity" : voltage
                    ? "Enter a valid output voltage (0 disables output)" : "Enter a valid output limit in watts (0 disables output)"); }
            if(config == null) config = store.configure(player.getUUID(), subLevel, target.getBlockPos());
            if(!config.claim(player.getUUID()) && !player.hasPermissions(2)){
                throw new IllegalArgumentException("Only the container owner or an operator can change connector output");
            }
            boolean changed = polarity ? com.rieno.gadgetsandgizmos.lib.power.powergrid.PowerGridDeviceConnectors.setPolarity(battery, member, face, (int)setting)
                    : voltage ? com.rieno.gadgetsandgizmos.lib.power.powergrid.PowerGridDeviceConnectors.setVoltage(battery, member, face, setting)
                    : com.rieno.gadgetsandgizmos.lib.power.powergrid.PowerGridDeviceConnectors.setOutput(battery, member, face, setting);
            if(!changed) throw new IllegalArgumentException("That Device Connector is no longer attached to this battery");
            store.setDirty();
        }
        if("fluid_selection".equals(action)){
            var tank = com.rieno.gadgetsandgizmos.lib.inventory.FluidSelectionStorage.find(target);
            if(tank == null || SmartContainerMenu.kind(target) != 1 || !"resources".equals(tab)){
                throw new IllegalArgumentException("Choose the tank Resources tab");
            }
            if(config == null) config = store.configure(player.getUUID(), subLevel, target.getBlockPos());
            if(!config.claim(player.getUUID()) && !player.hasPermissions(2)){
                throw new IllegalArgumentException("Only the container owner or an operator can change fluid routing");
            }
            String[] args = value.split("\\|", 2);
            if(args.length != 2 || !("fuel".equals(args[0]) || "pump".equals(args[0]))){
                throw new IllegalArgumentException("Choose a fuel or pump fluid");
            }
            tank.selectFluid("fuel".equals(args[0]), args[1]);
            store.setDirty();
        }
        if(config == null) config = new ContainerAutomation();
        CompoundTag data = config.toTag(target.getLevel().registryAccess());
        boolean nativeStorage = "storage".equals(tab) && player.containerMenu instanceof SmartContainerMenu menu
                && menu.tabletId.equals(SmartContainerTablets.tabletId(target));
        data.merge(ContainerContentsSnapshot.capture(target, "contents".equals(tab) || "storage".equals(tab) && !nativeStorage));
        int kind = SmartContainerMenu.kind(target);
        data.putString("ContainerKind", kind == 2 ? "battery" : kind == 1 ? "tank" : "vault");
        boolean converted = !SmartContainerTablets.nativeSmart(target);
        data.putBoolean("Converted", converted);
        if(converted){
            data.putBoolean("MultipleFluids", SmartContainerConversions.revertBlocked(target));
            com.rieno.gadgetsandgizmos.lib.text.LocalizedText.put(data, "Name", target.getBlockState().getBlock().getName());
        }
        if(converted && kind == 1){
            long amount = 0, capacity = 0;
            for(var handler : SmartContainerConversions.localResources(target).fluids()){
                for(int tank = 0; tank < handler.getTanks(); tank++){
                    amount += handler.getFluidInTank(tank).getAmount();
                }
                capacity += com.rieno.gadgetsandgizmos.lib.inventory.SharedFluidCapacity.capacity(handler);
            }
            data.putLong("FluidAmount", amount);
            data.putLong("FluidCapacity", capacity);
        }
        var energyItems = com.rieno.gadgetsandgizmos.lib.power.EnergyItemStorage.find(target);
        if(kind == 2 && energyItems != null){
            data.put("ChargingItems", energyItems.chargingItems().serializeNBT(target.getLevel().registryAccess()));
        }
        if(kind == 2 && com.rieno.gadgetsandgizmos.lib.power.powergrid.PowerGridUnits.available()){
            var electrical = com.rieno.gadgetsandgizmos.lib.power.ElectricalStorage.find(target);
            if(electrical != null) com.rieno.gadgetsandgizmos.lib.power.powergrid.PowerGridDeviceConnectors.snapshot(electrical, data);
        }
        var selections = com.rieno.gadgetsandgizmos.lib.inventory.FluidSelectionStorage.find(target);
        if(kind == 1 && selections != null){
            if("resources".equals(tab)) data.put("FluidChoices", ContainerNetworkSnapshot.fluidChoices(ContainerStorageNetworks.connected(target, player)));
            data.putString("FuelFluid", selections.fuelFluid());
            data.putString("PumpFluid", selections.pumpFluid());
            if(target instanceof SmartTankBlockEntity tank){
                data.putLong("FluidAmount", tank.getTankInventory().getFluidAmount());
                data.putLong("FluidCapacity", tank.getTankInventory().getCapacity());
            }
        }
        data.putBoolean("CanConfigure", config.owner() == null || player.getUUID().equals(config.owner()) || player.hasPermissions(2));
        if("network".equals(tab)){
            int itemOffset = 0, resourceOffset = 0;
            if(("refresh".equals(action) || "background_refresh".equals(action)) && !value.isBlank()){
                try{
                    String[] pages = value.split("\\|", 2);
                    itemOffset = Math.max(0, Integer.parseInt(pages[0]));
                    if(pages.length == 2) resourceOffset = Math.max(0, Integer.parseInt(pages[1]));
                }
                catch(NumberFormatException ignored){}
            }
            data.put("Inventory", ContainerNetworkSnapshot.captureSplit(ContainerStorageNetworks.connected(target, player), itemOffset, resourceOffset, 32));
        }
        return data;
    }
}
