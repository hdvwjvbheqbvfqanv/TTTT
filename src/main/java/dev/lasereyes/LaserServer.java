package dev.lasereyes;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = LaserEyes.MOD_ID)
public final class LaserServer {
    private static final Map<UUID, Integer> MODES = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> TICKS = new ConcurrentHashMap<>();
    private static final double RANGE = 70.0;
    private static final double BEAM_RADIUS = 0.16;

    private LaserServer() {}

    public static void setMode(ServerPlayer player, int mode) {
        if (mode < 0 || mode > 2) return;
        MODES.put(player.getUUID(), mode);
        if (mode == 0) TICKS.remove(player.getUUID());
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        int mode = MODES.getOrDefault(player.getUUID(), 0);
        if (mode == 0 || player.isSpectator() || player.isDeadOrDying()) return;

        if (mode == 1) return; // Armed only: client renders the two glowing eye points.

        ServerLevel level = player.serverLevel();
        Vec3 look = player.getLookAngle().normalize();
        Vec3 side = look.cross(new Vec3(0, 1, 0)).normalize();
        if (side.lengthSqr() < 0.001) side = new Vec3(1, 0, 0);

        Vec3 eye = player.getEyePosition();
        Vec3 left = eye.add(side.scale(-0.115)).add(look.scale(0.12)).add(0, -0.075, 0);
        Vec3 right = eye.add(side.scale(0.115)).add(look.scale(0.12)).add(0, -0.075, 0);

        // One crosshair ray defines a common convergence point for both emitters.
        Vec3 aimEnd = eye.add(look.scale(RANGE));
        var aimHit = level.clip(new ClipContext(eye, aimEnd,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 target = aimHit.getType() == HitResult.Type.MISS ? aimEnd : aimHit.getLocation();

        Vec3 leftEnd = clipToBlocks(level, player, left, target);
        Vec3 rightEnd = clipToBlocks(level, player, right, target);

        int tick = TICKS.merge(player.getUUID(), 1, Integer::sum);
        if (tick % 10 == 0) {
            LivingEntity hit = nearestEntityOnBeam(player, left, leftEnd);
            LivingEntity second = nearestEntityOnBeam(player, right, rightEnd);
            if (hit == null || (second != null && right.distanceToSqr(second.position()) < left.distanceToSqr(hit.position()))) {
                hit = second;
            }
            if (hit != null) hit.hurt(player.damageSources().playerAttack(player), 5.0F);
        }
    }

    private static Vec3 clipToBlocks(ServerLevel level, ServerPlayer player, Vec3 start, Vec3 end) {
        var hit = level.clip(new ClipContext(start, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.MISS ? end : hit.getLocation();
    }

    private static LivingEntity nearestEntityOnBeam(ServerPlayer player, Vec3 start, Vec3 end) {
        if (start.distanceToSqr(end) < 1.0E-6) return null;
        AABB search = new AABB(start, end).inflate(BEAM_RADIUS + 1.0);
        LivingEntity nearest = null;
        double best = start.distanceToSqr(end);
        for (Entity entity : player.serverLevel().getEntities(player, search,
                e -> e instanceof LivingEntity living && living.isAlive() && e != player)) {
            var hit = entity.getBoundingBox().inflate(BEAM_RADIUS).clip(start, end);
            if (hit.isPresent()) {
                double distance = start.distanceToSqr(hit.get());
                if (distance < best) {
                    best = distance;
                    nearest = (LivingEntity) entity;
                }
            }
        }
        return nearest;
    }
}
