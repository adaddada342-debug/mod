package com.example.examplemod.client.fx;

import com.example.examplemod.Determinant;
import com.example.examplemod.network.CharaVoidLineFxS2CPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClientCharaVoidLineFx {

    private static final List<VoidLineInstance> ACTIVE = new ArrayList<>();
    private static final DustParticleOptions RED_CORE = new DustParticleOptions(new Vector3f(0.95f, 0.04f, 0.04f), 1.7f);
    private static final DustParticleOptions RED_SOFT = new DustParticleOptions(new Vector3f(0.55f, 0.02f, 0.02f), 1.2f);
    private static final DustParticleOptions RED_FLASH = new DustParticleOptions(new Vector3f(1.0f, 0.2f, 0.16f), 2.4f);

    private ClientCharaVoidLineFx() {}

    public static void trigger(CharaVoidLineFxS2CPacket packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || packet == null) return;
        Vec3 mid = new Vec3(packet.ax(), packet.ay(), packet.az()).add(packet.bx(), packet.by(), packet.bz()).scale(0.5D);
        double dist = mc.player.position().distanceTo(mid);
        int lod = dist < 48.0D ? 3 : dist < 96.0D ? 2 : 1;
        if (dist > 144.0D) return;
        while (ACTIVE.size() > 3) ACTIVE.remove(0);
        ACTIVE.add(new VoidLineInstance(packet, lod));
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            ACTIVE.clear();
            return;
        }
        Iterator<VoidLineInstance> it = ACTIVE.iterator();
        while (it.hasNext()) {
            VoidLineInstance instance = it.next();
            instance.tick(mc);
            if (instance.age > instance.chargeTicks + instance.burstTicks + 12) it.remove();
        }
    }

    private static final class VoidLineInstance {
        final Vec3 a;
        final Vec3 b;
        final float width;
        final int chargeTicks;
        final int burstTicks;
        final float power;
        final long seed;
        final int lod;
        int age;

        VoidLineInstance(CharaVoidLineFxS2CPacket packet, int lod) {
            this.a = new Vec3(packet.ax(), packet.ay(), packet.az());
            this.b = new Vec3(packet.bx(), packet.by(), packet.bz());
            this.width = Math.max(0.05f, packet.width());
            this.chargeTicks = Math.max(0, packet.chargeTicks());
            this.burstTicks = Math.max(1, packet.burstTicks());
            this.power = Math.max(0.1f, packet.power());
            this.seed = packet.seed();
            this.lod = lod;
        }

        void tick(Minecraft mc) {
            RandomSource random = RandomSource.create(seed + age * 17L);
            Vec3 d = b.subtract(a);
            double len = d.length();
            if (len < 0.01D) return;
            Vec3 dir = d.scale(1.0D / len);
            if (age < chargeTicks) {
                float u = chargeTicks <= 0 ? 1.0f : age / (float) chargeTicks;
                int points = (int) (10 + lod * 8 + u * 14);
                for (int i = 0; i < points; i++) {
                    double t = random.nextDouble();
                    Vec3 p = a.add(dir.scale(len * t));
                    mc.level.addParticle(random.nextBoolean() ? RED_CORE : RED_SOFT,
                            p.x, p.y, p.z,
                            (random.nextDouble() - 0.5D) * 0.02D,
                            0.01D,
                            (random.nextDouble() - 0.5D) * 0.02D);
                }
            } else {
                int burstAge = age - chargeTicks;
                float u = Math.min(1.0f, burstAge / (float) burstTicks);
                int centers = Math.max(10, (int) Math.min(44, len * (0.8D + lod * 0.35D)));
                double shell = (0.6D + power * 3.8D) * (1.0D - Math.pow(1.0D - u, 3.0D));
                for (int c = 0; c < centers; c++) {
                    double t = c / (double) Math.max(1, centers - 1);
                    Vec3 center = a.add(dir.scale(len * t));
                    for (int i = 0; i < lod * 4; i++) {
                        Vec3 normal = randomUnit(random);
                        Vec3 p = center.add(normal.scale(shell + random.nextDouble() * width));
                        mc.level.addParticle(random.nextFloat() < 0.25f ? RED_FLASH : RED_CORE,
                                p.x, p.y, p.z,
                                normal.x * 0.03D, normal.y * 0.03D, normal.z * 0.03D);
                    }
                    if ((c & 3) == 0) {
                        mc.level.addParticle(ParticleTypes.SMOKE, center.x, center.y, center.z, 0.0D, 0.04D, 0.0D);
                    }
                }
            }
            age++;
        }

        private Vec3 randomUnit(RandomSource random) {
            Vec3 v = new Vec3(random.nextDouble() * 2.0D - 1.0D,
                    random.nextDouble() * 2.0D - 1.0D,
                    random.nextDouble() * 2.0D - 1.0D);
            if (v.lengthSqr() < 0.0001D) return new Vec3(0, 1, 0);
            return v.normalize();
        }
    }
}
