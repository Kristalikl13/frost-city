package com.frostcity.tech;

import com.frostcity.Reg;
import com.frostcity.city.City;
import com.frostcity.city.Hex;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Паровые машины города: автоматон (работает в районе за 60 рабочих рук) и шагающий ледокол (дробит лёд на клетке,
 * ледолом идёт в полтора раза быстрее). Бессмертны, не сохраняются — город держит их число и ставит рядом с игроками.
 */
public class Machine extends IronGolem {
    static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(Machine.class, EntityDataSerializers.INT);
    public static final int AUTOMATON = 0, ICEBREAKER = 1;
    public long tile = Long.MIN_VALUE;

    public Machine(EntityType<? extends IronGolem> t, Level l) { super(t, l); setInvulnerable(true); }

    @Override protected void defineSynchedData() { super.defineSynchedData(); entityData.define(KIND, AUTOMATON); }

    public int kind() { return entityData.get(KIND); }

    public void setKind(int k) { entityData.set(KIND, k); }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.45) { @Override public boolean canUse() { return kind() == AUTOMATON && super.canUse(); } });
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
    }

    @Override public boolean isInvulnerableTo(DamageSource s) { return !s.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY); }

    @Override public boolean shouldBeSaved() { return false; }

    @Override public boolean removeWhenFarAway(double d) { return false; }

    @Override public boolean isPushable() { return false; }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            if (random.nextFloat() < (kind() == ICEBREAKER ? 0.6F : 0.25F)) {
                Vec3 back = Vec3.directionFromRotation(0, yBodyRot).scale(-0.5);
                double h = kind() == ICEBREAKER ? 5.2 : 2.6;
                level().addParticle(ParticleTypes.CLOUD, getX() + back.x, getY() + h, getZ() + back.z, 0, 0.06, 0);
            }
            return;
        }
        if (kind() == ICEBREAKER && tickCount % 30 == 0) {
            ServerLevel l = (ServerLevel) level();
            swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            handleEntityEvent((byte) 4);
            l.broadcastEntityEvent(this, (byte) 4);
            l.playSound(null, blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.8F, 0.5F);
            l.playSound(null, blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 1F, 0.6F);
            l.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, net.minecraft.world.level.block.Blocks.PACKED_ICE.defaultBlockState()),
                    getX(), getY() + 0.2, getZ(), 40, 1.5, 0.2, 1.5, 0.2);
        }
    }

    // ------------------------------------------------------------------ город держит машины рядом с игроками
    public static void tick(ServerLevel l, City c) {
        var all = l.getEntitiesOfClass(Machine.class, new AABB(c.center).inflate(400, 128, 400));
        // автоматоны
        long auto = all.stream().filter(m -> m.kind() == AUTOMATON).count();
        for (Machine m : all) if (m.kind() == AUTOMATON && l.getNearestPlayer(m, 96) == null) m.discard();
        if (auto < c.automatons && l.getNearestPlayer(c.center.getX(), c.center.getY(), c.center.getZ(), 160, false) != null) {
            java.util.List<City.Tile> work = new java.util.ArrayList<>();
            for (City.Tile t : c.tiles.values()) { var d = c.districtOf(t); if (t.state == City.TState.BUILT && d != null && t.hub == null && d.type != com.frostcity.city.DType.HOUSING) work.add(t); }
            if (!work.isEmpty()) {
                City.Tile t = work.get(l.random.nextInt(work.size()));
                BlockPos at = com.frostcity.people.People.street(l, c, new Vec3(c.center.getX() + Hex.cx(t.q, t.r), c.center.getY(), c.center.getZ() + Hex.cz(t.q, t.r)), 0, 14);
                if (at != null) spawn(l, at, AUTOMATON, t.key());
            }
        }
        // ледоколы: на клетках, где идёт ледолом, если в городе есть депо ледоколов
        boolean depot = com.frostcity.city.Building.count(c, com.frostcity.city.Building.ICEBREAKER) > 0;
        for (Machine m : all) {
            if (m.kind() != ICEBREAKER) continue;
            City.Tile t = c.tiles.get(m.tile);
            if (!depot || t == null || t.state != City.TState.BREAKING || l.getNearestPlayer(m, 128) == null) m.discard();
        }
        if (!depot) return;
        for (City.Tile t : c.tiles.values()) {
            if (t.state != City.TState.BREAKING) continue;
            long k = t.key();
            if (all.stream().anyMatch(m -> m.kind() == ICEBREAKER && m.tile == k)) continue;
            int x = c.center.getX() + Hex.cx(t.q, t.r), z = c.center.getZ() + Hex.cz(t.q, t.r);
            if (!l.hasChunk(x >> 4, z >> 4) || l.getNearestPlayer(x, c.center.getY(), z, 128, false) == null) continue;
            spawn(l, new BlockPos(x, l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z), ICEBREAKER, k);
        }
    }

    static void spawn(ServerLevel l, BlockPos at, int kind, long tile) {
        Machine m = Reg.MACHINE.get().create(l);
        if (m == null) return;
        m.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, l.random.nextFloat() * 360, 0);
        m.setKind(kind);
        m.tile = tile;
        m.setPlayerCreated(true);
        m.setCustomName(net.minecraft.network.chat.Component.literal(kind == AUTOMATON ? "Паровой автоматон" : "Шагающий ледокол"));
        l.addFreshEntity(m);
        if (kind == ICEBREAKER) m.refreshDimensions();
    }

    @Override
    public net.minecraft.world.entity.EntityDimensions getDimensions(net.minecraft.world.entity.Pose p) {
        return kind() == ICEBREAKER ? super.getDimensions(p).scale(2F) : super.getDimensions(p);
    }
}
