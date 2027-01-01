package dev.lasereyes;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

@EventBusSubscriber(modid = LaserEyes.MOD_ID, value = Dist.CLIENT)
public final class LaserBeamRenderer {
    private static final ResourceLocation BEAM_TEXTURE =
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/entity/beacon_beam.png");

    private LaserBeamRenderer() {}

    @SubscribeEvent
    public static void renderWorld(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.level == null || LaserKeys.getMode() == 0) return;

        Vec3 look = player.getLookAngle().normalize();
        Vec3 side = look.cross(new Vec3(0, 1, 0)).normalize();
        if (side.lengthSqr() < 0.001) side = new Vec3(1, 0, 0);
        Vec3 eye = player.getEyePosition(event.getPartialTick().getGameTimeDeltaPartialTick(false));
        Vec3 left = eye.add(side.scale(-0.115)).add(look.scale(0.12)).add(0, -0.075, 0);
        Vec3 right = eye.add(side.scale(0.115)).add(look.scale(0.12)).add(0, -0.075, 0);

        if (LaserKeys.getMode() == 1) {
            renderEye(mc, event, left);
            renderEye(mc, event, right);
            return;
        }

        Vec3 target = eye.add(look.scale(70.0));
        var blockHit = mc.level.clip(new net.minecraft.world.level.ClipContext(
                eye, target, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, player));
        if (blockHit.getType() != net.minecraft.world.phys.HitResult.Type.MISS) target = blockHit.getLocation();

        Vec3 leftEnd = clip(mc, player, left, target);
        Vec3 rightEnd = clip(mc, player, right, target);
        renderBeam(mc, event, left, leftEnd);
        renderBeam(mc, event, right, rightEnd);
    }

    private static Vec3 clip(Minecraft mc, Player player, Vec3 start, Vec3 end) {
        var hit = mc.level.clip(new net.minecraft.world.level.ClipContext(
                start, end, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, player));
        return hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? end : hit.getLocation();
    }

    private static void renderEye(Minecraft mc, RenderLevelStageEvent event, Vec3 pos) {
        PoseStack pose = event.getPoseStack();
        if (pose == null) return;
        Vec3 camera = event.getCamera().getPosition();
        pose.pushPose();
        pose.translate(pos.x - camera.x, pos.y - camera.y, pos.z - camera.z);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        BeaconRenderer.renderBeaconBeam(pose, buffers, BEAM_TEXTURE, 0.0F, 1.0F,
                mc.level.getGameTime(), 0, 1, 0xFFFF2020, 0.075F, 0.12F);
        buffers.endBatch();
        pose.popPose();
    }

    private static void renderBeam(Minecraft mc, RenderLevelStageEvent event, Vec3 start, Vec3 end) {
        Vec3 delta = end.subtract(start);
        double length = delta.length();
        if (length < 0.02) return;
        Vec3 direction = delta.scale(1.0 / length);
        PoseStack pose = event.getPoseStack();
        if (pose == null) return;
        Vec3 camera = event.getCamera().getPosition();
        pose.pushPose();
        pose.translate(start.x - camera.x, start.y - camera.y, start.z - camera.z);
        Quaternionf rotation = new Quaternionf().rotationTo(
                new Vector3f(0, 1, 0),
                new Vector3f((float) direction.x, (float) direction.y, (float) direction.z));
        pose.mulPose(rotation);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        BeaconRenderer.renderBeaconBeam(pose, buffers, BEAM_TEXTURE, 0.0F, 1.0F,
                mc.level.getGameTime(), 0, Math.max(1, (int) Math.ceil(length)),
                0xFFFF1717, 0.035F, 0.065F);
        buffers.endBatch();
        pose.popPose();
    }
}
