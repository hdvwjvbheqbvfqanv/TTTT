package dev.lasereyes;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.joml.Vector3f;

@EventBusSubscriber(modid = LaserEyes.MOD_ID)
public final class LaserServer {
    private static final Map<UUID, Integer> MODES = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> TICKS = new ConcurrentHashMap<>();
    private static final double RANGE = 70.0;
    private static final DustParticleOptions RED = new DustParticleOptions(new Vector3f(1.0F, 0.015F, 0.015F), 1.35F);
    private static final DustParticleOptions SOOT = new DustParticleOptions(new Vector3f(0.025F, 0.02F, 0.018F), 1.2F);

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

        ServerLevel level = player.serverLevel();
        Vec3 look = player.getLookAngle().normalize();
        Vec3 side = look.cross(new Vec3(0, 1, 0)).normalize();
        if (side.lengthSqr() < 0.001) side = new Vec3(1, 0, 0);
        Vec3 center = player.getEyePosition().add(look.scale(0.12));
        // The two emitters are separated across the face and slightly below eye height.
        Vec3 leftOrigin = center.add(side.scale(-0.115)).add(0, -0.075, 0);
        Vec3 rightOrigin = center.add(side.scale(0.115)).add(0, -0.075, 0);

        if (mode == 1) {
            // Armed state: two visible red points at the eye emitters.
            level.sendParticles(RED, leftOrigin.x, leftOrigin.y, leftOrigin.z, 2, 0.012, 0.012, 0.012, 0.0);
            level.sendParticles(RED, rightOrigin.x, rightOrigin.y, rightOrigin.z, 2, 0.012, 0.012, 0.012, 0.0);
            return;
        }

        Vec3 leftEnd = trace(player, leftOrigin, look);
        Vec3 rightEnd = trace(player, rightOrigin, look);
        drawBeam(level, leftOrigin, leftEnd);
        drawBeam(level, rightOrigin, rightEnd);

        int tick = TICKS.merge(player.getUUID(), 1, Integer::sum);
        if (tick % 10 == 0) {
            damageNearestTarget(player, leftOrigin, rightOrigin, look);
        }
        if (tick % 2 == 0) {
            emitSoot(level, leftOrigin, leftEnd);
            emitSoot(level, rightOrigin, rightEnd);
            level.sendParticles(ParticleTypes.FLAME, leftEnd.x, leftEnd.y, leftEnd.z, 2, 0.04, 0.04, 0.04, 0.005);
            level.sendParticles(ParticleTypes.FLAME, rightEnd.x, rightEnd.y, rightEnd.z, 2, 0.04, 0.04, 0.04, 0.005);
        }
    }

    private static Vec3 trace(ServerPlayer player, Vec3 start, Vec3 direction) {
        Vec3 end = start.add(direction.scale(RANGE));
        var hit = player.serverLevel().clip(new ClipContext(start, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        return hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? end : hit.getLocation();
    }

    private static void drawBeam(ServerLevel level, Vec3 start, Vec3 end) {
        Vec3 delta = end.subtract(start);
        int steps = Math.max(1, (int)(delta.length() * 0.8));
        for (int i = 0; i <= steps; i++) {
            Vec3 p = start.add(delta.scale((double)i / steps));
            level.sendParticles(RED, p.x, p.y, p.z, 1, 0.004, 0.004, 0.004, 0.0);
        }
    }

    private static void emitSoot(ServerLevel level, Vec3 start, Vec3 end) {
        Vec3 delta = end.subtract(start);
        int steps = Math.max(1, (int)(delta.length() * 0.65));
        for (int i = 1; i < steps; i += 3) {
            Vec3 p = start.add(delta.scale((double)i / steps));
            level.sendParticles(SOOT, p.x, p.y, p.z, 1, 0.012, 0.012, 0.012, 0.0);
            if (i % 9 == 1) level.sendParticles(ParticleTypes.SMOKE, p.x, p.y, p.z, 1, 0.025, 0.025, 0.025, 0.002);
        }
    }

    private static void damageNearestTarget(ServerPlayer player, Vec3 left, Vec3 right, Vec3 direction) {
        Vec3 leftEnd = left.add(direction.scale(RANGE));
        Vec3 rightEnd = right.add(direction.scale(RANGE));
        AABB search = new AABB(left, leftEnd).minmax(new AABB(right, rightEnd)).inflate(0.8);
        LivingEntity nearest = null;
        double best = RANGE * RANGE;
        for (Entity entity : player.serverLevel().getEntities(player, search,
                e -> e instanceof LivingEntity && e.isAlive())) {
            AABB box = entity.getBoundingBox().inflate(0.25);
            var leftHit = box.clip(left, leftEnd);
            var rightHit = box.clip(right, rightEnd);
            if (leftHit.isPresent()) {
                double d = left.distanceToSqr(leftHit.get());
                if (d < best) { best = d; nearest = (LivingEntity) entity; }
            }
            if (rightHit.isPresent()) {
                double d = right.distanceToSqr(rightHit.get());
                if (d < best) { best = d; nearest = (LivingEntity) entity; }
            }
        }
        if (nearest != null) nearest.hurt(player.damageSources().playerAttack(player), 5.0F);
    }
}
