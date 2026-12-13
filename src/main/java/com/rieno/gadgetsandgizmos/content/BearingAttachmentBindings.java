package com.rieno.gadgetsandgizmos.content;

import com.rieno.gadgetsandgizmos.lib.kinetics.BearingAttachments;
import com.rieno.gadgetsandgizmos.lib.kinetics.BearingHead;
import net.minecraft.resources.ResourceLocation;
import java.util.Arrays;
import java.util.List;

// Supply the addon's head identities and joint refresh callbacks to the library
public final class BearingAttachmentBindings{
    private BearingAttachmentBindings(){}
    public static void register(){
        BearingAttachments.registerHeads(dev.simulated_team.simulated.content.blocks.swivel_bearing.SwivelBearingBlockEntity.class, List.of(""),
                bearing -> head("", bearing.getSubLevelID(), bearing.getPlatePos(), bearing.getBlockState().getValue(dev.simulated_team.simulated.content.blocks.swivel_bearing.SwivelBearingBlock.FACING), 1), bearing -> {
                    if(!bearing.isAssembled() || !(bearing.getLevel() instanceof net.minecraft.server.level.ServerLevel level)) return;
                    var container = dev.ryanhcode.sable.api.sublevel.SubLevelContainer.getContainer(level);
                    if(container == null) return;
                    var body = bearing.getSubLevelID() == null ? null : container.getSubLevel(bearing.getSubLevelID());
                    if(body instanceof dev.ryanhcode.sable.sublevel.ServerSubLevel child) bearing.reattachConstraint(child, true);
                });
        BearingAttachments.registerHeads(ThrusterBearingBlockEntity.class, List.of(""),
                bearing -> head("", bearing.getSubLevelID(), bearing.getPlatePos(), bearing.getFacing(), 1),
                ThrusterBearingBlockEntity::refreshBearingOffset);
        BearingAttachments.registerHeads(VectorBearingBlockEntity.class, List.of(""),
                bearing -> head("", bearing.getMountedSubLevelId(), bearing.getMountedLocalPos(), bearing.getBearingFacing(), .5),
                VectorBearingBlockEntity::refreshBearingOffset);
        BearingAttachments.registerHeads(AileronBearingBlockEntity.class, List.of("primary", "secondary"),
                bearing -> Arrays.stream(BearingHead.values()).flatMap(key -> head(key.name().toLowerCase(java.util.Locale.ROOT),
                        bearing.getMountedSubLevelId(key), bearing.getMountedLocalPos(key), bearing.getHeadDirection(key), .5).stream()).toList(),
                AileronBearingBlockEntity::refreshBearingOffset);
        BearingAttachments.registerMagnet(ResourceLocation.fromNamespaceAndPath("simulated", "redstone_magnet"));
        BearingAttachments.accessPolicy((player, target) -> player.mayBuild()
                && (!(player instanceof net.minecraft.server.level.ServerPlayer server)
                || server.serverLevel().mayInteract(server, target.getBlockPos())
                && ShipPermissions.allows(server, target.getLevel(), target.getBlockPos(), com.rieno.gadgetsandgizmos.lib.scm.ShipPermission.INTERACT)
                && com.rieno.gadgetsandgizmos.lib.access.WorldAccessPolicy.canAccessLocal(server, server.serverLevel(),
                        com.rieno.gadgetsandgizmos.compat.simulated.SimulatedHelper.getContainingSubLevelId(target), target.getBlockPos())));
    }
    private static List<BearingAttachments.Head> head(String key, java.util.UUID child, net.minecraft.core.BlockPos link, net.minecraft.core.Direction facing, double distance){
        return child == null || link == null ? List.of() : List.of(new BearingAttachments.Head(key, child, link, facing, distance));
    }
}
