package com.example.examplemod.entity;

import com.example.examplemod.common.combat.UndertaleRuntimeCleanup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

public class GrabAnchorEntity extends Entity {
    private UUID ownerId;
    private int lifeTicks = 0;

    public GrabAnchorEntity(EntityType<? extends GrabAnchorEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    @Override
    protected void defineSynchedData() { }

    public void setOwner(Player owner) {
        this.ownerId = owner.getUUID();
    }

    public Player getOwner() {
        if (ownerId == null) return null;

        if (level() instanceof ServerLevel sl) {
            return sl.getPlayerByUUID(ownerId);
        }

        for (Player p : level().players()) {
            if (ownerId.equals(p.getUUID())) return p;
        }
        return null;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("Owner")) ownerId = tag.getUUID("Owner");
        lifeTicks = tag.getInt("LifeTicks");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (ownerId != null) tag.putUUID("Owner", ownerId);
        tag.putInt("LifeTicks", lifeTicks);
    }

    @Override
    public void tick() {
        super.tick();
        lifeTicks++;

        Player owner = getOwner();
        if (owner == null || !owner.isAlive() || lifeTicks > 60) {
            if (!level().isClientSide) discard();
            return;
        }

        Vec3 handPos = computeLeftHandPos(owner);
        this.setPos(handPos.x, handPos.y, handPos.z);

        if (!level().isClientSide && this.isVehicle() && this.getFirstPassenger() != null) {
            Entity passenger = this.getFirstPassenger();

            Vec3 a = this.position();
            Vec3 b = passenger.position().add(0, passenger.getBbHeight() * 0.6, 0);

            ServerLevel sl = (ServerLevel) level();
            sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, a.x, a.y, a.z,
                    2, 0.05, 0.05, 0.05, 0.01);
            sl.sendParticles(ParticleTypes.SMOKE, b.x, b.y, b.z,
                    1, 0.08, 0.08, 0.08, 0.002);

            Vec3 d = b.subtract(a);
            int steps = 4;
            for (int i = 1; i <= steps; i++) {
                double t = i / (double) (steps + 1);
                Vec3 p = a.add(d.scale(t));
                sl.sendParticles(ParticleTypes.CRIT, p.x, p.y, p.z,
                        1, 0.02, 0.02, 0.02, 0.05);
            }
        }

        this.setYRot(owner.getYRot());
        this.setXRot(owner.getXRot());
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) {
            cleanupPassenger();
        }
        super.remove(reason);
    }

    private void cleanupPassenger() {
        Entity passenger = getFirstPassenger();
        if (passenger == null) return;

        UndertaleRuntimeCleanup.releaseGrabbed(passenger);
    }

    private static Vec3 computeLeftHandPos(Player owner) {
        Vec3 eye = owner.getEyePosition();
        Vec3 look = owner.getLookAngle().normalize();

        Vec3 up = new Vec3(0, 1, 0);
        Vec3 right = look.cross(up).normalize();
        Vec3 left = right.scale(-1.0);

        double forward = 0.60;
        double leftOffset = 0.40;
        double down = 0.45;

        return eye.add(look.scale(forward)).add(left.scale(leftOffset)).add(0, -down, 0);
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float amount) {
        return false;
    }
}
