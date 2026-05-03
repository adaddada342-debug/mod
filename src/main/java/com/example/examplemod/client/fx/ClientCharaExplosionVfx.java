package com.example.examplemod.client.fx;

import com.example.examplemod.Determinant;
import com.example.examplemod.network.CharaExplosionS2CPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

@Mod.EventBusSubscriber(modid = Determinant.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClientCharaExplosionVfx {
    private static final int MAX_ACTIVE = 2;
    private static final List<ExplosionInstance> ACTIVE = new ArrayList<>();
    private static final DustParticleOptions RED = new DustParticleOptions(new Vector3f(0.95f, 0.08f, 0.08f), 1.6f);
    private static final DustParticleOptions SOFT = new DustParticleOptions(new Vector3f(0.50f, 0.03f, 0.03f), 1.2f);
    private static final DustParticleOptions HOT = new DustParticleOptions(new Vector3f(1.0f, 0.95f, 0.90f), 2.0f);

    public static void trigger(CharaExplosionS2CPacket p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || p == null) return;
        Vec3 c = new Vec3(p.x(), p.y(), p.z());
        double d = mc.player.position().distanceTo(c);
        if (d > Math.max(180.0D, p.visualRadius() * 1.6D)) return;
        int lod = d < 32 ? 3 : d < 80 ? 2 : 1;
        while (ACTIVE.size() >= MAX_ACTIVE) ACTIVE.remove(0);
        ACTIVE.add(new ExplosionInstance(p, lod));
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e){
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) { ACTIVE.clear(); return; }
        Iterator<ExplosionInstance> it = ACTIVE.iterator();
        while (it.hasNext()) { ExplosionInstance x = it.next(); x.tick(mc); if (x.age > x.durationTicks) it.remove(); }
    }

    @SubscribeEvent public static void camera(ViewportEvent.ComputeCameraAngles e) {
        float s = 0f;
        for (ExplosionInstance x : ACTIVE) if (x.age >= x.detonationTick && x.age <= x.detonationTick + 24) s = Math.max(s, (1f - (x.age - x.detonationTick)/24f) * 0.8f * x.intensity);
        if (s <= 0.001f) return;
        RandomSource r = RandomSource.create(System.nanoTime());
        e.setYaw(e.getYaw() + (r.nextFloat() - 0.5f) * s);
        e.setPitch(e.getPitch() + (r.nextFloat() - 0.5f) * s);
    }

    @SubscribeEvent public static void overlay(RenderGuiOverlayEvent.Post e) {
        float dark = 0f, flash = 0f;
        for (ExplosionInstance x : ACTIVE) {
            if (x.age < x.detonationTick) dark = Math.max(dark, x.kind == CharaExplosionS2CPacket.Kind.DEATH_REFUSAL ? 120/255f : 80/255f);
            int delta = Math.abs(x.age - x.detonationTick);
            if (delta <= 2) flash = Math.max(flash, (1f - delta / 3f) * (150/255f));
        }
        int w=e.getWindow().getGuiScaledWidth(), h=e.getWindow().getGuiScaledHeight();
        if (dark > 0.01f) e.getGuiGraphics().fill(0,0,w,h, (Mth.clamp((int)(dark*255),0,120) << 24));
        if (flash > 0.01f) e.getGuiGraphics().fill(0,0,w,h, (Mth.clamp((int)(flash*255),0,150)<<24)|0xFFFFFF);
    }

    private static final class ExplosionInstance {
        final CharaExplosionS2CPacket.Kind kind; final Vec3 c; final float visualRadius; final float intensity;
        final int prechargeTicks; final int detonationTick; final int durationTicks; final long seed; final int lod; int age;
        ExplosionInstance(CharaExplosionS2CPacket p, int lod){ this.kind=p.kind(); this.c=new Vec3(p.x(),p.y(),p.z()); this.visualRadius=p.visualRadius(); this.intensity=p.intensity(); this.prechargeTicks=p.prechargeTicks(); this.detonationTick=p.detonationTick(); this.durationTicks=p.durationTicks(); this.seed=p.seed(); this.lod=lod; }
        void tick(Minecraft mc){ if (mc.level==null) return; RandomSource r=RandomSource.create(seed + age * 97L); if (age < prechargeTicks) core(mc, r, 3 + lod); else if (age < detonationTick - 8) implosion(mc, r); else if (age < detonationTick) core(mc, r, 8 + lod * 2); else if (age == detonationTick) detonate(mc, r); else if (age < detonationTick + 40) expansion(mc, r); else aftermath(mc, r); age++; }
        void core(Minecraft mc, RandomSource r, int n){ for(int i=0;i<n;i++) mc.level.addParticle(HOT, c.x+(r.nextDouble()-0.5)*1.4, c.y+(r.nextDouble()-0.5)*1.2, c.z+(r.nextDouble()-0.5)*1.4,0,0.01,0); }
        void implosion(Minecraft mc, RandomSource r){ if ((age&1)==1) return; int pts=lod==3?72:lod==2?52:32; double rr= Mth.lerp((age-prechargeTicks)/(float)Math.max(1,detonationTick-prechargeTicks-8), visualRadius*0.95, visualRadius*0.12); for(int i=0;i<pts;i++){ double a=(Math.PI*2*i)/pts; double x=c.x+Math.cos(a)*rr,z=c.z+Math.sin(a)*rr,y=c.y+(r.nextDouble()-0.2)*2.0; Vec3 to=c.subtract(x,y,z).normalize().scale(0.25); mc.level.addParticle(SOFT,x,y,z,to.x,to.y,to.z);} }
        void detonate(Minecraft mc, RandomSource r){ ring(mc, visualRadius*0.2, lod==3?92:64, RED, 0.35); }
        void expansion(Minecraft mc, RandomSource r){ if((age&1)==1) return; float u=(age-detonationTick)/40f; ring(mc, visualRadius*(0.25f+u*1.2f), lod==3?96:56, RED, 0.12); ring(mc, visualRadius*(0.15f+u*0.9f), lod==3?48:30, SOFT, 0.01); }
        void aftermath(Minecraft mc, RandomSource r){ if((age%3)!=0) return; for(int i=0;i<Math.max(3, lod*2);i++) mc.level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE,c.x+(r.nextDouble()-0.5)*8,c.y+r.nextDouble()*3,c.z+(r.nextDouble()-0.5)*8,0,0.01,0); }
        void ring(Minecraft mc,double rad,int pts,DustParticleOptions p,double s){ for(int i=0;i<pts;i++){ double a=(Math.PI*2*i)/pts; mc.level.addParticle(p,c.x+Math.cos(a)*rad,c.y+0.2,c.z+Math.sin(a)*rad,Math.cos(a)*s,0.01,Math.sin(a)*s);} }
    }
}
