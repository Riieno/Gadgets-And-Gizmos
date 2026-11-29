package com.rieno.gadgetsandgizmos.content.tablet;

import com.rieno.gadgetsandgizmos.content.DiagnosticTabletData;
import com.rieno.gadgetsandgizmos.content.SmartContainerConversions;
import com.rieno.gadgetsandgizmos.content.SmartContainerTablets;
import com.rieno.gadgetsandgizmos.lib.tablet.TabletAction;
import com.rieno.gadgetsandgizmos.lib.tablet.TabletActionContext;
import com.rieno.gadgetsandgizmos.lib.tablet.TabletAppDefinition;
import com.rieno.gadgetsandgizmos.lib.tablet.TabletContextualApps;
import com.rieno.gadgetsandgizmos.lib.tablet.TabletTabDefinition;
import com.rieno.gadgetsandgizmos.lib.text.LocalizedText;
import com.rieno.gadgetsandgizmos.lib.text.UserMessageException;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.List;
import java.util.Set;

// Switch the storage a placed tablet is mounted on between its normal and Smart Container forms
public final class SmartConversionApp{
    public static final TabletAppDefinition APP = new TabletAppDefinition(DiagnosticTabletData.appId("smart_conversion"),
            Component.translatable("createthrusters.smart_conversion.title"),
            Component.translatable("createthrusters.smart_conversion.description"), 0xFFDCB75F,
            List.of(new TabletTabDefinition("convert", Component.translatable("createthrusters.smart_conversion.tab"),
                    List.of("refresh", "convert", "revert"), Set.of())),
            DiagnosticTabletData.appId("textures/gui/apps/smart_container_manifest.png"), Set.of(), true);
    private SmartConversionApp(){}

    static void register(){
        TabletContextualApps.register(APP.id(), SmartContainerConversions::offered);
    }

    static String execute(TabletActionContext ctx, TabletAction action){
        BlockEntity target = TabletAppTargets.support(ctx);
        String message = "";
        if("convert".equals(action.actionId()) || "revert".equals(action.actionId())){
            if(target == null || !SmartContainerConversions.offered(target)){
                throw new UserMessageException(Component.translatable("createthrusters.smart_conversion.unsupported"));
            }
            TabletAppTargets.requireAccess(ctx, target);
            boolean smart = "convert".equals(action.actionId());
            // Warn while keeping the app's status visible instead of replacing it with the generic error view
            if(!smart && SmartContainerConversions.revertBlocked(target)){
                var warning = Component.translatable("createthrusters.smart_conversion.multiple_fluids");
                var data = snapshot(target);
                LocalizedText.put(data, "Error", warning);
                PaidTabletApps.snapshot(ctx, APP.id(), data);
                return warning.getString();
            }
            if(!SmartContainerConversions.setSmart(target, smart, smart ? TabletAppTargets.placedTablet(ctx) : null)){
                throw new UserMessageException(Component.translatable("createthrusters.smart_conversion.unchanged"));
            }
            message = Component.translatable(smart ? "createthrusters.smart_conversion.converted"
                    : "createthrusters.smart_conversion.reverted").getString();
        }else if(!"refresh".equals(action.actionId())){
            throw new UserMessageException(Component.translatable("createthrusters.smart_conversion.unknown_action"));
        }
        PaidTabletApps.snapshot(ctx, APP.id(), snapshot(target));
        return message;
    }

    private static CompoundTag snapshot(BlockEntity target){
        var data = new CompoundTag();
        boolean available = target != null && SmartContainerConversions.offered(target);
        data.putBoolean("Available", available);
        if(!available){
            LocalizedText.put(data, "Help", Component.translatable("createthrusters.smart_conversion.place_on_storage"));
            return data;
        }
        var root = SmartContainerTablets.controller(target);
        boolean smart = SmartContainerConversions.converted(root);
        var kind = smart ? SmartContainerConversions.kind(root) : SmartContainerConversions.convertible(root);
        data.putBoolean("Smart", smart);
        data.putBoolean("MultipleFluids", smart && SmartContainerConversions.revertBlocked(root));
        data.putString("Kind", kind == null ? "" : kind.id());
        LocalizedText.put(data, "Name", root.getBlockState().getBlock().getName());
        return data;
    }
}
