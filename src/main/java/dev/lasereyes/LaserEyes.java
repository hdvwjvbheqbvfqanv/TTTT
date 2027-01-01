package dev.lasereyes;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

@Mod(LaserEyes.MOD_ID)
public final class LaserEyes {
    public static final String MOD_ID = "lasereyes";

    public LaserEyes(IEventBus modBus) {
        LaserNetwork.register(modBus);
    }
}
