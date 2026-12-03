package com.example.aicompanion.entity;

import com.example.aicompanion.ai.CompanionConfig;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.goal.*;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.world.World;

import java.util.*;

public class CompanionEntity extends PathAwareEntity {
    private UUID ownerId;
    public final List<String[]> history = new ArrayList<>();

    public CompanionEntity(EntityType<? extends PathAwareEntity> type, World world) {
        super(type, world);
        this.setPersistent();
        this.setCustomName(Text.literal(CompanionConfig.get().companionName));
        this.setCustomNameVisible(true);
        this.setPathfindingPenalty(net.minecraft.entity.ai.pathing.PathNodeType.WATER, 0.0F);
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return PathAwareEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 20.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.3)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 5.0)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 32.0);
    }

    @Override
    protected void initGoals() {
        this.goalSelector.add(0, new SwimGoal(this));
        this.goalSelector.add(1, new MeleeAttackGoal(this, 1.2, true));
        this.goalSelector.add(2, new FollowOwnerGoal(this));
        this.goalSelector.add(3, new WanderAroundFarGoal(this, 0.8));
        this.goalSelector.add(4, new LookAtEntityGoal(this, PlayerEntity.class, 8.0F));
        this.goalSelector.add(5, new LookAroundGoal(this));
        this.targetSelector.add(1, new ActiveTargetGoal<>(this, HostileEntity.class, true));
        this.targetSelector.add(2, new RevengeGoal(this));
    }

    @Override
    protected void initEquipment(net.minecraft.util.math.random.Random random, net.minecraft.world.LocalDifficulty difficulty) {
        this.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
    }

    public void setOwner(PlayerEntity p) { this.ownerId = p.getUuid(); }
    public UUID getOwnerId() { return ownerId; }

    public PlayerEntity getOwner() {
        return ownerId == null ? null : getWorld().getPlayerByUuid(ownerId);
    }

    @Override
    public boolean tryAttack(net.minecraft.entity.Entity target) {
        this.swingHand(net.minecraft.util.Hand.MAIN_HAND);
        return super.tryAttack(target);
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        if (ownerId != null) nbt.putUuid("Owner", ownerId);
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        if (nbt.containsUuid("Owner")) ownerId = nbt.getUuid("Owner");
    }

    @Override
    public boolean canImmediatelyDespawn(double d) { return false; }

    /** Простая цель: идти за владельцем, телепортироваться если далеко. */
    static class FollowOwnerGoal extends Goal {
        private final CompanionEntity mob;
        FollowOwnerGoal(CompanionEntity mob) {
            this.mob = mob;
            setControls(EnumSet.of(Control.MOVE, Control.LOOK));
        }
        @Override public boolean canStart() {
            PlayerEntity o = mob.getOwner();
            return o != null && mob.squaredDistanceTo(o) > Math.pow(CompanionConfig.get().followDistance, 2);
        }
        @Override public boolean shouldContinue() {
            PlayerEntity o = mob.getOwner();
            return o != null && !mob.getNavigation().isIdle() && mob.squaredDistanceTo(o) > 9;
        }
        @Override public void tick() {
            PlayerEntity o = mob.getOwner();
            if (o == null) return;
            mob.getLookControl().lookAt(o, 10f, mob.getMaxLookPitchChange());
            if (mob.age % 10 == 0) mob.getNavigation().startMovingTo(o, 1.2);
            if (mob.squaredDistanceTo(o) > 24 * 24) mob.teleport(o.getX(), o.getY(), o.getZ(), true);
        }
    }
}
