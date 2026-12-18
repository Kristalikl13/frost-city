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
    static final EntityDataAccessor<Integer> AGE = SynchedEntityData.defineId(Citizen.class, EntityDataSerializers.INT);
    /** WALKER — прохожий; WORKER — идёт на смену/со смены; QUEUE — очередь за пайком; SICK — больной; MOURNER — похоронная процессия;
     *  HUDDLE — греется у огня; THIEF — карманник; NAMED — житель с поручением. */
    public static final int WALKER = 0, PROTEST = 1, RALLY = 2, WORKER = 3, QUEUE = 4, SICK = 5, MOURNER = 6, HUDDLE = 7, THIEF = 8, NAMED = 9, LOST = 10, TRADER = 11, GUARD = 12;
    /** Облик стражника — особая шинель (citizen_12). */
    public static final int GUARD_SKIN = 12;
    public static final int ADULT = 0, CHILD = 1, ELDER = 2;
    /** Для карманника: у кого и сколько украл; для поручений — номер жителя. */
    public java.util.UUID victim;
    public int stolen, named = -1;
    public long until;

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
        entityData.define(AGE, ADULT);
    }

    public int age() { return entityData.get(AGE); }

    public void setAge(int a) {
        entityData.set(AGE, a);
        var sp = getAttribute(Attributes.MOVEMENT_SPEED);
        if (sp != null) sp.setBaseValue(a == CHILD ? 0.3 : a == ELDER ? 0.16 : 0.24);
    }

    public int skin() { return entityData.get(SKIN); }
    public int role() { return entityData.get(ROLE); }
    public int faction() { return entityData.get(FACTION); }
    public void setup(int skin, int role, int faction) { entityData.set(SKIN, skin); entityData.set(ROLE, role); entityData.set(FACTION, faction); }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new Gather());
        goalSelector.addGoal(1, new Thief());
        goalSelector.addGoal(1, new Follow());
        goalSelector.addGoal(2, new WaterAvoidingRandomStrollGoal(this, 0.55) {
            @Override public boolean canUse() { return (role() == WALKER || role() == SICK || (role() == GUARD && gather == null)) && super.canUse(); }
        });
        goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 6F));
        goalSelector.addGoal(4, new RandomLookAroundGoal(this));
    }

    /** Идти к месту сбора (площадь у генератора) и стоять там с флагом. */
    class Gather extends Goal {
        Gather() { setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP, Flag.LOOK)); }

        @Override public boolean canUse() { return role() != WALKER && role() != THIEF && role() != SICK && role() != LOST && gather != null; }

        @Override
        public void tick() {
            if (gather == null) return;
            double d = position().distanceToSqr(gather);
            double speed = role() == MOURNER ? 0.45 : role() == WORKER ? 0.8 : 0.7;
            if (d > (role() == QUEUE ? 0.6 : 4)) { if (tickCount % 20 == 0 || getNavigation().isDone()) getNavigation().moveTo(gather.x, gather.y, gather.z, speed); return; }
            getNavigation().stop();
            switch (role()) {
                case WORKER -> { discard(); return; }                       // ушёл в цех / домой
                case MOURNER -> { if (next != null) { gather = next; next = null; } else discard(); return; }
                case QUEUE, HUDDLE, NAMED, TRADER -> { if (look != null) getLookControl().setLookAt(look.x, look.y + 1.4, look.z); return; }
                default -> {}
            }
            getLookControl().setLookAt(gather.x + (getId() % 2 == 0 ? 6 : -6), gather.y + 1.6, gather.z);
            if (tickCount % (role() == RALLY ? 25 : 40) == getId() % 20) swing(InteractionHand.MAIN_HAND);
            if (role() == RALLY && random.nextFloat() < 0.01F && onGround()) jumpFromGround();
        }
    }

    /** Куда смотреть (очередь — на раздачу, у огня — на огонь) и следующая точка процессии. */
    public Vec3 look, next;

    /** Карманник: подкрадывается к игроку со спины, тащит теплоталоны и убегает. */
    class Thief extends Goal {
        Thief() { setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }

        @Override public boolean canUse() { return role() == THIEF; }

        @Override
        public void tick() {
            if (level().isClientSide) return;
            if (until > 0 && System.currentTimeMillis() > until) { discard(); return; }
            Player v = victim == null ? null : level().getPlayerByUUID(victim);
            if (v == null) { discard(); return; }
            if (stolen == 0) {
                if (tickCount % 10 == 0) getNavigation().moveTo(v, 0.9);
                if (distanceToSqr(v) < 2.2 && v instanceof ServerPlayer sp) People.steal(Citizen.this, sp);
            } else {
                // бежит прочь
                if (tickCount % 15 == 0) {
                    Vec3 away = position().subtract(v.position()).normalize().scale(12).add(position());
                    getNavigation().moveTo(away.x, away.y, away.z, 1.35);
                }
            }
        }
    }

    /** Заблудившийся: идёт за тем, кто его нашёл. */
    class Follow extends Goal {
        Follow() { setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }

        @Override public boolean canUse() { return role() == LOST && victim != null; }

        @Override
        public void tick() {
            Player v = level().getPlayerByUUID(victim);
            if (v == null) return;
            getLookControl().setLookAt(v);
            double d = distanceToSqr(v);
            if (d > 40 * 40) { teleportTo(v.getX() + 1, v.getY(), v.getZ() + 1); return; }
            if (d > 9) { if (tickCount % 10 == 0) getNavigation().moveTo(v, 1.0); }
            else getNavigation().stop();
        }
    }

    @Override
    public boolean hurt(DamageSource s, float amount) {
        if (role() == THIEF && s.getEntity() instanceof ServerPlayer p && !level().isClientSide) { People.caught(this, p); return false; }
        return super.hurt(s, amount);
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
            if (role() == THIEF) { People.caught(this, sp); return InteractionResult.SUCCESS; }
            if (role() == NAMED) { Named.talk(City.get(sp.server), this, sp); return InteractionResult.SUCCESS; }
            if (role() == TRADER) { com.frostcity.city.Wilds.trade(City.get(sp.server), sp, -1); return InteractionResult.SUCCESS; }
            if (role() == LOST) {
                victim = sp.getUUID();
                sp.displayClientMessage(Component.literal("Разведчик: «Живой человек! Веди, я за тобой — только не быстро...»").withStyle(net.minecraft.ChatFormatting.AQUA), true);
                return InteractionResult.SUCCESS;
            }
            if (role() == SICK) { People.helpSick(City.get(sp.server), this, sp); return InteractionResult.SUCCESS; }
            String who = age() == CHILD ? "Ребёнок" : age() == ELDER ? "Старик" : "Горожанин";
            sp.displayClientMessage(Component.literal(who + ": «" + People.say(City.get(sp.server), this) + "»").withStyle(net.minecraft.ChatFormatting.WHITE), true);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide && role() == SICK && random.nextFloat() < 0.012F) {
            Vec3 f = getLookAngle();
            for (int i = 0; i < 5; i++)
                level().addParticle(net.minecraft.core.particles.ParticleTypes.POOF, getX() + f.x * 0.4, getEyeY() - 0.15, getZ() + f.z * 0.4, f.x * 0.05, -0.01, f.z * 0.05);
            level().playLocalSound(getX(), getY(), getZ(), com.frostcity.Reg.COUGH.get(), net.minecraft.sounds.SoundSource.NEUTRAL, 0.6F, 0.85F + random.nextFloat() * 0.3F, false);
        }
    }

    public Faction factionOrNull() { int f = faction(); return f >= 0 && f < Faction.values().length ? Faction.values()[f] : null; }

    public BlockPos home;
}
