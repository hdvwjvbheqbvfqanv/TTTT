package dev.lasereyes;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ClipContext;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.joml.Vector3f;

@EventBusSubscriber(modid = LaserEyes.MOD_ID)
public final class LaserServer {
    private static final Map<UUID, Integer> MODES = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> TICKS = new ConcurrentHashMap<>();
    private static final double RANGE = 70.0;
    private static final DustParticleOptions RED = new DustParticleOptions(new Vector3f(1.0F, 0.015F, 0.015F), 1.25F);
    private static final DustParticleOptions SOOT = new DustParticleOptions(new Vector3f(0.035F, 0.025F, 0.02F), 1.15F);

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
        if (mode != 2 || player.isSpectator()) return;
        int tick = TICKS.merge(player.getUUID(), 1, Integer::sum);
        ServerLevel level = player.serverLevel();
        Vec3 look = player.getLookAngle().normalize();
        Vec3 side = player.getViewVector(1.0F).cross(new Vec3(0, 1, 0)).normalize();
        Vec3 center = player.getEyePosition();
        Vec3 leftOrigin = center.add(side.scale(-0.115)).add(0, -0.075, 0);
        Vec3 rightOrigin = center.add(side.scale(0.115)).add(0, -0.075, 0);
        Vec3 leftEnd = trace(player, leftOrigin, look);
        Vec3 rightEnd = trace(player, rightOrigin, look);
        drawBeam(level, leftOrigin, leftEnd);
        drawBeam(level, rightOrigin, rightEnd);
        if (tick % 10 == 0) {
            damageTarget(player, leftOrigin, look);
            damageTarget(player, rightOrigin, look);
        }
        if (tick % 2 == 0) {
            emitSoot(level, leftOrigin, leftEnd);
            emitSoot(level, rightOrigin, rightEnd);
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
        int steps = Math.max(1, (int)(delta.length() * 2.0));
        for (int i = 0; i <= steps; i++) {
            Vec3 p = start.add(delta.scale((double)i / steps));
            level.sendParticles(RED, p.x, p.y, p.z, 1, 0.008, 0.008, 0.008, 0.0);
        }
    }

    private static void emitSoot(ServerLevel level, Vec3 start, Vec3 end) {
        Vec3 delta = end.subtract(start);
        int steps = Math.max(1, (int)(delta.length() * 1.25));
        for (int i = 1; i < steps; i += 2) {
            Vec3 p = start.add(delta.scale((double)i / steps));
            level.sendParticles(SOOT, p.x, p.y, p.z, 1, 0.02, 0.02, 0.02, 0.0);
            if (i % 8 == 1) level.sendParticles(ParticleTypes.SMOKE, p.x, p.y, p.z, 1, 0.03, 0.03, 0.03, 0.005);
        }
    }

    private static void damageTarget(ServerPlayer player, Vec3 start, Vec3 direction) {
        Vec3 end = start.add(direction.scale(RANGE));
        AABB search = new AABB(start, end).inflate(0.7);
        Entity nearest = null;
        double best = RANGE * RANGE;
        for (Entity entity : player.serverLevel().getEntities(player, search,
                e -> e instanceof LivingEntity && e.isAlive())) {
            var hit = entity.getBoundingBox().inflate(0.25).clip(start, end);
            if (hit.isPresent()) {
                double distance = start.distanceToSqr(hit.get());
                if (distance < best) { best = distance; nearest = entity; }
            }
        }
        if (nearest instanceof LivingEntity living) {
            living.hurt(player.damageSources().playerAttack(player), 5.0F);
        }
    }
}
