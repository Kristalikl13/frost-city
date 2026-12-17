package com.frostcity.people;

import com.frostcity.city.City;
import com.frostcity.city.Faction;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Горожанин Предела: ходит по улицам, греется, разговаривает (ПКМ), на протестах и митингах стоит с флагом фракции.
 * Бессмертный и не сохраняется в мире — улицами управляет People.
 */
public class Citizen extends PathfinderMob {
    static final EntityDataAccessor<Integer> SKIN = SynchedEntityData.defineId(Citizen.class, EntityDataSerializers.INT);
    static final EntityDataAccessor<Integer> ROLE = SynchedEntityData.defineId(Citizen.class, EntityDataSerializers.INT);
    static final EntityDataAccessor<Integer> FACTION = SynchedEntityData.defineId(Citizen.class, EntityDataSerializers.INT);
    public static final int WALKER = 0, PROTEST = 1, RALLY = 2;

    public Vec3 gather;

    public Citizen(EntityType<? extends PathfinderMob> t, Level l) {
        super(t, l);
        setInvulnerable(true);
    }

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, 0.24).add(Attributes.FOLLOW_RANGE, 32);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(SKIN, 0);
        entityData.define(ROLE, WALKER);
        entityData.define(FACTION, -1);
    }

    public int skin() { return entityData.get(SKIN); }
    public int role() { return entityData.get(ROLE); }
    public int faction() { return entityData.get(FACTION); }
    public void setup(int skin, int role, int faction) { entityData.set(SKIN, skin); entityData.set(ROLE, role); entityData.set(FACTION, faction); }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new Gather());
        goalSelector.addGoal(2, new WaterAvoidingRandomStrollGoal(this, 0.55) {
            @Override public boolean canUse() { return role() == WALKER && super.canUse(); }
        });
        goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 6F));
        goalSelector.addGoal(4, new RandomLookAroundGoal(this));
    }

    /** Идти к месту сбора (площадь у генератора) и стоять там с флагом. */
    class Gather extends Goal {
        Gather() { setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP, Flag.LOOK)); }

        @Override public boolean canUse() { return role() != WALKER && gather != null; }

        @Override
        public void tick() {
            if (gather == null) return;
            double d = position().distanceToSqr(gather);
            if (d > 4) { if (tickCount % 20 == 0) getNavigation().moveTo(gather.x, gather.y, gather.z, 0.7); return; }
            getNavigation().stop();
            getLookControl().setLookAt(gather.x + (getId() % 2 == 0 ? 6 : -6), gather.y + 1.6, gather.z);
            if (tickCount % (role() == RALLY ? 25 : 40) == getId() % 20) swing(InteractionHand.MAIN_HAND);
            if (role() == RALLY && random.nextFloat() < 0.01F && onGround()) jumpFromGround();
        }
    }

    @Override public boolean shouldBeSaved() { return false; }

    @Override public boolean removeWhenFarAway(double d) { return false; }

    @Override public boolean isInvulnerableTo(DamageSource s) { return !s.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY); }

    @Override public boolean isPushable() { return role() == WALKER; }

    @Override
    protected InteractionResult mobInteract(Player p, InteractionHand h) {
        if (h != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (p instanceof ServerPlayer sp) {
            getLookControl().setLookAt(p);
            sp.displayClientMessage(Component.literal("Горожанин: «" + People.say(City.get(sp.server), this) + "»").withStyle(net.minecraft.ChatFormatting.WHITE), true);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    public Faction factionOrNull() { int f = faction(); return f >= 0 && f < Faction.values().length ? Faction.values()[f] : null; }

    public BlockPos home;
}
