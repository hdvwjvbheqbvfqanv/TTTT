package dev.lasereyes;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = LaserEyes.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class LaserKeys {
    private static final KeyMapping TOGGLE = new KeyMapping("key.lasereyes.toggle",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_L, "key.categories.lasereyes");
    private static final KeyMapping OFF = new KeyMapping("key.lasereyes.off",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_E, "key.categories.lasereyes");
    private static int mode = 0;

    private LaserKeys() {}\n\n    public static int getMode() { return mode; }

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(TOGGLE);
        event.register(OFF);
    }

    @EventBusSubscriber(modid = LaserEyes.MOD_ID, value = Dist.CLIENT)
    public static class InputHandler {
        @SubscribeEvent
        public static void onClientTick(ClientTickEvent.Post event) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) { mode = 0; return; }
            while (TOGGLE.consumeClick()) {
                mode = mode == 0 ? 1 : (mode == 1 ? 2 : 1);
                PacketDistributor.sendToServer(new LaserNetwork.ModePayload(mode));
            }
            while (OFF.consumeClick()) {
                mode = 0;
                PacketDistributor.sendToServer(new LaserNetwork.ModePayload(0));
            }
        }
    }
}
