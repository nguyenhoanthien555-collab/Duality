package com.ember.duality.item;

import com.ember.duality.Duality;
import com.ember.duality.state.DualityState;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.*;

@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public class AethernoxBowItem extends BowItem {

    private static final int CHARGED_TICKS = 30; // 1.5s charge time for endgame responsiveness
    private static final int EXTRA_ARROWS = 2;
    private static final float SPREAD = 0.0f; // straight line
    private static final int COOLDOWN_TICKS = 10; // 0.5 second between shots
    private static final int CHAIN_DURATION = 300;
    private static final int MARK_DURATION = 300;
    private static final int HARMONY_DURATION = 200;
    private static final int MAX_CHAIN_TARGETS = 5;
    private static final int MARK_VFX_INTERVAL = 10; // Visual refresh rate for marks

    public AethernoxBowItem() {
        super(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant().durability(2048));
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (!(entity instanceof Player player)) return;
        if (level.isClientSide) return;

        // Cooldown check — prevent spam even with Infinity
        long now = level.getGameTime();
        long lastShot = stack.getOrCreateTag().getLong("lastShotTick");
        if (now - lastShot < COOLDOWN_TICKS) return;
        stack.getOrCreateTag().putLong("lastShotTick", now);

        int charge = Math.min(getUseDuration(stack) - timeLeft, CHARGED_TICKS);
        boolean charged = (float)charge / CHARGED_TICKS >= 0.9f;

        var data = player.getCapability(com.ember.duality.capability.DualityCapability.PLAYER_DUALITY_DATA).orElse(null);
        DualityState state = data != null ? data.getActiveState() : null;
        if (state == null) state = DualityState.HOLY;

        var alignData = com.ember.duality.alignment.AlignmentManager.get(player.getUUID());
        int lightScore = alignData.getLightScore();
        int darkScore = alignData.getDarkScore();
        boolean isBalanced = Math.abs(lightScore - darkScore) <= 10;

        ItemStack arrowStack = player.getProjectile(stack);
        if (arrowStack.isEmpty()) arrowStack = new ItemStack(Items.ARROW);

        if (charged) {
            fireCharged(level, player, state, isBalanced, arrowStack);
        } else {
            fireNormal(level, player, state, isBalanced, arrowStack);
        }

        // Cooldown visual feedback
        player.level().playSound(null, player.blockPosition(),
                SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1.0f, 1.2f);
        stack.hurtAndBreak(1, player, p -> p.broadcastBreakEvent(player.getUsedItemHand()));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        // Check cooldown before allowing draw
        long now = level.getGameTime();
        long lastShot = stack.getOrCreateTag().getLong("lastShotTick");
        if (now - lastShot < COOLDOWN_TICKS) {
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    // ═══════════════════════════════════════════
    // NORMAL ATTACK — 3 arrows with state trail
    // ═══════════════════════════════════════════
    private void fireNormal(Level level, Player player, DualityState state, boolean balanced,
                            ItemStack arrowStack) {
        String tag = balanced ? "balanced" : (state == DualityState.HOLY ? "holy" : "unholy");
        for (int i = 0; i <= EXTRA_ARROWS; i++) {
            Arrow arrow = createArrow(level, player, arrowStack, i);
            arrow.setBaseDamage(6.0);
            arrow.setCritArrow(true);
            arrow.getPersistentData().putString("duality_bow_state", tag);
            arrow.getPersistentData().putBoolean("duality_bow_normal", true);
            level.addFreshEntity(arrow);
        }
        spawnDrawRing(level, player, tag);
    }

    // ═══════════════════════════════════════════
    // CHARGED ATTACKS
    // ═══════════════════════════════════════════
    private void fireCharged(Level level, Player player, DualityState state, boolean balanced,
                             ItemStack arrowStack) {
        if (balanced) {
            fireAbsoluteEquilibrium(level, player, arrowStack);
        } else if (state == DualityState.HOLY) {
            fireDivineJudgement(level, player, arrowStack);
        } else {
            fireAbyssalExecution(level, player, arrowStack);
        }
    }

    private void fireDivineJudgement(Level level, Player player, ItemStack arrowStack) {
        for (int i = 0; i <= EXTRA_ARROWS; i++) {
            Arrow arrow = createArrow(level, player, arrowStack, i);
            arrow.setBaseDamage(8.0);
            arrow.setCritArrow(true);
            arrow.getPersistentData().putString("duality_bow_state", "holy");
            arrow.getPersistentData().putBoolean("duality_bow_normal", true);
            level.addFreshEntity(arrow);
        }
        List<LivingEntity> targets = getNearbyEnemies(level, player, 20, MAX_CHAIN_TARGETS);
        int[] dist = distribute(5, targets.size());
        for (int i = 0; i < targets.size(); i++) {
            for (int j = 0; j < dist[i]; j++) {
                LivingEntity target = targets.get(i);

Arrow p = new Arrow(level, player);

p.setPos(
        target.getX(),
        target.getY() + 10,
        target.getZ()
);

double dx = target.getX() - p.getX();
double dy = target.getY(0.5) - p.getY();
double dz = target.getZ() - p.getZ();

p.shoot(dx, dy, dz, 3.5F, 0.0F);

p.setNoGravity(true);
p.setBaseDamage(3.0);

p.getPersistentData().putString("duality_bow_state", "holy_particle");

level.addFreshEntity(p);
            }
        }
        level.playSound(null, player.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 1.5f, 2.0f);
        level.playSound(null, player.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.8f, 2.0f);
        spawnDrawRing(level, player, "holy");
    }

    private void fireAbyssalExecution(Level level, Player player, ItemStack arrowStack) {
        Arrow main = createArrow(level, player, arrowStack, 0);
        main.setBaseDamage(12.0);
        main.getPersistentData().putString("duality_bow_state", "unholy_main");
        level.addFreshEntity(main);

        List<LivingEntity> targets = getNearbyEnemies(level, player, 20, MAX_CHAIN_TARGETS);
        int[] dist = distribute(5, targets.size());
        for (int i = 0; i < targets.size(); i++) {
            for (int j = 0; j < dist[i]; j++) {
                LivingEntity target = targets.get(i);

Arrow shard = new Arrow(level, player);

shard.setPos(
        player.getX() + level.random.nextDouble()*3-1.5,
        player.getY()+2,
        player.getZ()+level.random.nextDouble()*3-1.5
);

double dx = target.getX() - shard.getX();
double dy = target.getY(0.5) - shard.getY();
double dz = target.getZ() - shard.getZ();

shard.shoot(dx, dy, dz, 3.2F, 0F);

shard.setNoGravity(true);
                shard.setBaseDamage(4.0);
                shard.getPersistentData().putString("duality_bow_state", "unholy_shard");
                level.addFreshEntity(shard);
            }
        }
        level.playSound(null, player.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.8f, 0.3f);
        level.playSound(null, player.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 0.5f, 0.3f);
        spawnDrawRing(level, player, "unholy");
    }

    private void fireAbsoluteEquilibrium(Level level, Player player, ItemStack arrowStack) {
        Arrow main = createArrow(level, player, arrowStack, 0);
        main.setBaseDamage(10.0);
        main.getPersistentData().putString("duality_bow_state", "balanced_main");
        level.addFreshEntity(main);

        List<LivingEntity> targets = getNearbyEnemies(level, player, 20, 10);
        targets.sort((a, b) -> Float.compare(b.getHealth(), a.getHealth()));
        for (int i = 0; i < Math.min(6, targets.size()); i++) {
            LivingEntity target = targets.get(i);
            Arrow s = new Arrow(level, player);

s.setPos(
        player.getX(),
        player.getEyeY(),
        player.getZ()
);

double dx = target.getX() - s.getX();
double dy = target.getY(0.5) - s.getY();
double dz = target.getZ() - s.getZ();

s.shoot(dx, dy, dz, 3.3F, 0F);

s.setNoGravity(true);
            s.setBaseDamage(4.0);
            s.getPersistentData().putString("duality_bow_state", "balanced_light_shard");
            level.addFreshEntity(s);
        }
        targets.sort((a, b) -> Float.compare(a.getHealth(), b.getHealth()));
        for (int i = 0; i < Math.min(6, targets.size()); i++) {
            Arrow s = new Arrow(level, player);
            s.setPos(targets.get(i).getX(), targets.get(i).getY() + 1, targets.get(i).getZ());
            s.setBaseDamage(4.0);
            s.getPersistentData().putString("duality_bow_state", "balanced_dark_shard");
            level.addFreshEntity(s);
        }
        level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.2f, 1.5f);
        spawnDrawRing(level, player, "balanced");
    }

    // ═══════════════════════════════════════════
    // HIT HANDLER & LIFETIME
    // ═══════════════════════════════════════════
    @SubscribeEvent
    public static void onArrowHit(LivingHurtEvent event) {
        if (!(event.getSource().getDirectEntity() instanceof Arrow arrow)) return;
        if (!(event.getSource().getEntity() instanceof Player player)) return;
        if (!arrow.getPersistentData().contains("duality_bow_state")) return;

        String s = arrow.getPersistentData().getString("duality_bow_state");
        boolean normal = arrow.getPersistentData().getBoolean("duality_bow_normal");
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide) return;

        // Bypass invulnerability frame so multishot arrows all deal damage
        target.invulnerableTime = 0;

        switch (s) {
            case "holy" -> handleHolyHit(player, target, normal, event);
            case "holy_particle" -> handleHolyParticle(player, target, event);
            case "unholy" -> handleUnholyHit(player, target, event);
            case "unholy_main" -> handleUnholyMain(player, target, event);
            case "unholy_shard" -> handleUnholyShard(player, target, event);
            case "balanced" -> handleBalancedHit(player, target, event);
            case "balanced_main" -> handleBalancedMain(player, target, event);
            case "balanced_light_shard", "balanced_dark_shard" -> handleShardHit(player, target, event);
        }
    }

    // ── HOLY ──
    private static void handleHolyHit(Player player, LivingEntity target, boolean normal, LivingHurtEvent event) {
        addMark(player, target, "duality_light_chain", CHAIN_DURATION, 3);
        int stacks = getMark(target, "duality_light_chain");
        if (normal) event.setAmount(event.getAmount() * (1.0f + stacks * 0.05f));
        target.addEffect(new MobEffectInstance(MobEffects.GLOWING, CHAIN_DURATION, 0, false, false));
        markVfx(target, "gold");
        spawnParticles(target, ParticleTypes.END_ROD, 12);
        target.level().playSound(null, target.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.PLAYERS, 0.4f, 2.0f);

        List<LivingEntity> nearby = getMarkedNearby(target, "duality_light_chain", 8);
        if (!nearby.isEmpty()) {
            float share = event.getAmount() * 0.25f;
            for (LivingEntity e : nearby) {
                if (e != target) {
                    e.invulnerableTime = 0;
                    e.hurt(player.level().damageSources().magic(), share);
                    drawChain((ServerLevel) target.level(), target, e);
                }
            }
        }
    }

    private static void handleHolyParticle(Player player, LivingEntity target, LivingHurtEvent event) {
        int stacks = getMark(target, "duality_light_chain");
        event.setAmount(event.getAmount() * (1.0f + stacks * 0.5f));
        clearMark(target, "duality_light_chain");
        target.removeEffect(MobEffects.GLOWING);
        spawnParticles(target, ParticleTypes.FIREWORK, 20);
        target.level().playSound(null, target.blockPosition(), SoundEvents.BELL_BLOCK,
                SoundSource.PLAYERS, 1.0f, 2.5f);
    }

    // ── UNHOLY ──
    private static void handleUnholyHit(Player player, LivingEntity target, LivingHurtEvent event) {
        addMark(player, target, "duality_void_mark", MARK_DURATION, 3);
        int stacks = getMark(target, "duality_void_mark");
        event.setAmount(event.getAmount() * (1.0f + stacks * 0.05f));
        target.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0, false, false));
        markVfx(target, "purple");
        spawnParticles(target, ParticleTypes.SOUL, 10);
        target.level().playSound(null, target.blockPosition(), SoundEvents.SOUL_ESCAPE,
                SoundSource.PLAYERS, 0.4f, 1.0f);
    }

    private static void handleUnholyMain(Player player, LivingEntity target, LivingHurtEvent event) {
        setMark(target, "duality_void_mark", 3, MARK_DURATION);
        event.setAmount(event.getAmount() * 1.4f);
        target.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80, 0, false, false));
        spawnParticles(target, ParticleTypes.SOUL, 25);
        target.level().playSound(null, target.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM,
                SoundSource.PLAYERS, 0.6f, 0.3f);
    }

    private static void handleUnholyShard(Player player, LivingEntity target, LivingHurtEvent event) {
        int stacks = getMark(target, "duality_void_mark");
        float mult = switch (stacks) { case 0->0.5f; case 1->0.75f; case 2->1.0f; default->1.5f; };
        event.setAmount(event.getAmount() * mult);
        if (stacks > 0) { clearMark(target, "duality_void_mark"); target.removeEffect(MobEffects.DARKNESS); }
        spawnParticles(target, ParticleTypes.DRAGON_BREATH, 8);
    }

    // ── BALANCED ──
    private static void handleBalancedHit(Player player, LivingEntity target, LivingHurtEvent event) {
        addMark(player, target, "duality_harmony_mark", HARMONY_DURATION, 3);
        float stored = getMarkFloat(target, "duality_harmony_damage");
        setMarkFloat(target, "duality_harmony_damage", stored + event.getAmount());
        markVfx(target, "white");
        spawnParticles(target, ParticleTypes.ENCHANT, 8);
    }

    private static void handleBalancedMain(Player player, LivingEntity target, LivingHurtEvent event) {
        event.setAmount(event.getAmount() * 0.7f);
        float half = event.getAmount() * 0.15f;
        target.invulnerableTime = 0;
        target.hurt(target.level().damageSources().magic(), half);
        target.invulnerableTime = 0;
        target.hurt(target.level().damageSources().magic(), half);
        float stored = getMarkFloat(target, "duality_harmony_damage");
        int stacks = getMark(target, "duality_harmony_mark");
        if (stored > 0) {
            float collapse = stored * (0.5f + stacks * 0.25f);
            target.invulnerableTime = 0;
            target.hurt(target.level().damageSources().magic(), collapse);
            clearMark(target, "duality_harmony_mark");
            setMarkFloat(target, "duality_harmony_damage", 0);
            target.removeEffect(MobEffects.GLOWING);
            spawnParticles(target, ParticleTypes.EXPLOSION, 4);
            target.level().playSound(null, target.blockPosition(), SoundEvents.GENERIC_EXPLODE,
                    SoundSource.PLAYERS, 1.0f, 0.5f);
        }
    }

    private static void handleShardHit(Player player, LivingEntity target, LivingHurtEvent event) {
        setMark(target, "duality_eclipse_seal", 1, 100);
        spawnParticles(target, ParticleTypes.ENCHANT, 4);
    }

    // ═══════════════════════════════════════════
    // CLIENT/SERVER TICK: Arrow Trails & Ghost Cleanup
    // ═══════════════════════════════════════════
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var player = event.player;
        var main = player.getMainHandItem();
        var off = player.getOffhandItem();
        boolean holding = main.getItem() instanceof AethernoxBowItem || off.getItem() instanceof AethernoxBowItem;

        if (player.level().isClientSide) {
            if (holding && player.tickCount % 8 == 0) {
                double ox = (player.getRandom().nextDouble()-0.5)*0.8;
                double oy = player.getRandom().nextDouble()*1.0;
                double oz = (player.getRandom().nextDouble()-0.5)*0.8;
                player.level().addParticle(ParticleTypes.ENTITY_EFFECT,
                        player.getX()+ox, player.getY()+1.2+oy, player.getZ()+oz, 1.0, 0.08, 0.7);
                if (player.getRandom().nextFloat() < 0.15f) {
                    player.level().addParticle(ParticleTypes.END_ROD,
                            player.getX()+ox*0.5, player.getY()+1.2+oy*0.5, player.getZ()+oz*0.5, 0, 0.01, 0);
                }
            }
        }

        // Server-side mark VFX & ghost arrow lifetime check
        if (!player.level().isClientSide && player.tickCount % 10 == 0) {
            ServerLevel sl = (ServerLevel) player.level();
            for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class,
                    player.getBoundingBox().inflate(40), e -> e.isAlive() && !(e instanceof Player))) {
                if (getMark(e, "duality_light_chain") > 0) {
                    sl.sendParticles(ParticleTypes.END_ROD, e.getX(), e.getY()+e.getBbHeight()+0.5, e.getZ(),
                            2, 0.15, 0.15, 0.15, 0);
                }
                if (getMark(e, "duality_void_mark") > 0) {
                    sl.sendParticles(ParticleTypes.SOUL, e.getX(), e.getY()+e.getBbHeight()+0.3, e.getZ(),
                            2, 0.2, 0.2, 0.2, 0);
                }
                if (getMark(e, "duality_harmony_mark") > 0) {
                    sl.sendParticles(ParticleTypes.ENCHANT, e.getX(), e.getY()+e.getBbHeight()+0.4, e.getZ(),
                            2, 0.15, 0.15, 0.15, 0);
                }
            }

            // Cleanup ghost arrows older than 6s
            for (Arrow arrow : sl.getEntitiesOfClass(Arrow.class, player.getBoundingBox().inflate(64),
                    a -> a.getPersistentData().getBoolean("aethernox_arrow"))) {
                int life = arrow.getPersistentData().getInt("aethernox_life");
                if (life <= 10 || arrow.onGround()) {
                    arrow.discard();
                } else {
                    arrow.getPersistentData().putInt("aethernox_life", life - 10);
                    sl.sendParticles(ParticleTypes.GLOW, arrow.getX(), arrow.getY(), arrow.getZ(), 1, 0, 0, 0, 0);
                }
            }
        }
    }

    // ═══════════════════════════════════════════
    // MARK SYSTEM
    // ═══════════════════════════════════════════
    private static int getMark(LivingEntity e, String key) { return e.getPersistentData().getInt(key); }
    private static void setMark(LivingEntity e, String key, int v, int dur) {
        e.getPersistentData().putInt(key, v);
        e.getPersistentData().putLong(key+"_expire", e.level().getGameTime()+dur);
    }
    private static void addMark(Player p, LivingEntity e, String key, int dur, int max) {
        long expire = e.getPersistentData().getLong(key+"_expire");
        int cur = e.level().getGameTime() >= expire ? 0 : e.getPersistentData().getInt(key);
        e.getPersistentData().putInt(key, Math.min(cur+1, max));
        e.getPersistentData().putLong(key+"_expire", e.level().getGameTime()+dur);
    }
    private static void clearMark(LivingEntity e, String key) { e.getPersistentData().remove(key); e.getPersistentData().remove(key+"_expire"); }
    private static float getMarkFloat(LivingEntity e, String key) { return e.getPersistentData().getFloat(key); }
    private static void setMarkFloat(LivingEntity e, String key, float v) { e.getPersistentData().putFloat(key, v); }

    private static void markVfx(LivingEntity target, String color) {
        if (target.level() instanceof ServerLevel sl) {
            var p = color.equals("gold") ? ParticleTypes.END_ROD :
                    color.equals("purple") ? ParticleTypes.SOUL : ParticleTypes.ENCHANT;
            sl.sendParticles(p, target.getX(), target.getY()+target.getBbHeight()+0.8, target.getZ(), 6, 0.2, 0.2, 0.2, 0.05);
        }
    }

    // ═══════════════════════════════════════════
    // HELPERS
    // ═══════════════════════════════════════════
    private Arrow createArrow(Level level, Player player, ItemStack arrowStack, int index) {
        Arrow arrow = new Arrow(level, player);
        float yawOffset = (index - 1) * 3.5f; // Spread arrows out (-3.5, 0, +3.5 deg)
        arrow.shootFromRotation(player, player.getXRot(), player.getYRot() + yawOffset, 0.0f, 3.2f, 0.0f);
        arrow.setNoGravity(true);
        arrow.getPersistentData().putBoolean("aethernox_arrow", true);
        arrow.getPersistentData().putInt("aethernox_life", 120); // 6 second max lifetime
        arrow.setCritArrow(true);
        arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        return arrow;
    }

    private static List<LivingEntity> getNearbyEnemies(Level level, Player player, double range, int max) {
        return level.getEntitiesOfClass(LivingEntity.class,
                new AABB(player.blockPosition()).inflate(range),
                e -> e!=player && e.isAlive() && !(e instanceof Player)).stream().limit(max).toList();
    }

    private static int[] distribute(int count, int slots) {
        if (slots<=0) return new int[0];
        int[] d = new int[slots];
        for (int i=0; i<count; i++) d[i%slots]++;
        return d;
    }

    private static List<LivingEntity> getMarkedNearby(LivingEntity center, String key, double range) {
        return center.level().getEntitiesOfClass(LivingEntity.class, center.getBoundingBox().inflate(range),
                e -> e!=center && e.isAlive() && getMark(e,key)>0);
    }

    private static void spawnParticles(LivingEntity t, net.minecraft.core.particles.ParticleOptions p, int n) {
        if (t.level() instanceof ServerLevel sl)
            sl.sendParticles(p, t.getX(), t.getY()+t.getBbHeight()/2, t.getZ(), n, 0.2, 0.2, 0.2, 0.05);
    }

    private static void spawnDrawRing(Level level, Player player, String state) {
        if (level instanceof ServerLevel sl) {
            var p = state.equals("holy") ? ParticleTypes.END_ROD :
                    state.equals("unholy") ? ParticleTypes.SOUL : ParticleTypes.ENCHANT;
            for (int i=0; i<10; i++) {
                double a = Math.PI*2*i/20;
                sl.sendParticles(p, player.getX()+Math.cos(a)*2, player.getY()+0.5,
                        player.getZ()+Math.sin(a)*2, 1, 0, 0.05, 0, 0);
            }
        }
    }

    private static void drawChain(ServerLevel level, LivingEntity from, LivingEntity to) {
        Vec3 a = from.getEyePosition(); Vec3 b = to.getEyePosition();
        Vec3 d = b.subtract(a).normalize();
        for (double dist=0; dist<a.distanceTo(b); dist+=0.3)
            level.sendParticles(ParticleTypes.END_ROD, a.x+d.x*dist, a.y+d.y*dist, a.z+d.z*dist, 1, 0,0,0,0);
    }

    @Override public int getUseDuration(ItemStack stack) { return 72000; }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> t, TooltipFlag flag) {
        t.add(Component.literal("✦ The Aethernox ✦").withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE, net.minecraft.ChatFormatting.BOLD));
        t.add(Component.literal(""));
        t.add(Component.literal("\"Born when the first star died. It sings\"").withStyle(net.minecraft.ChatFormatting.DARK_GRAY, net.minecraft.ChatFormatting.ITALIC));
        t.add(Component.literal("\"both lullabies and battle hymns.\"").withStyle(net.minecraft.ChatFormatting.DARK_GRAY, net.minecraft.ChatFormatting.ITALIC));
        t.add(Component.literal(""));
        t.add(Component.literal("Holy: Piercing Arrows + Light Chain").withStyle(net.minecraft.ChatFormatting.GOLD));
        t.add(Component.literal("  Charged → Divine Judgement").withStyle(net.minecraft.ChatFormatting.GOLD));
        t.add(Component.literal("Unholy: Void Arrows + Void Mark").withStyle(net.minecraft.ChatFormatting.DARK_PURPLE));
        t.add(Component.literal("  Charged → Abyssal Execution").withStyle(net.minecraft.ChatFormatting.DARK_PURPLE));
        t.add(Component.literal("Balanced: Eclipse Arrows + Harmony Mark").withStyle(net.minecraft.ChatFormatting.AQUA));
        t.add(Component.literal("  Charged → Absolute Equilibrium").withStyle(net.minecraft.ChatFormatting.AQUA));
        t.add(Component.literal("✦ Eternal Quiver").withStyle(net.minecraft.ChatFormatting.AQUA));
        t.add(Component.literal("  The Aethernox never consumes arrows").withStyle(net.minecraft.ChatFormatting.GRAY));
        t.add(Component.literal(""));
        t.add(Component.literal("Hold 1.5s for Charged Skill").withStyle(net.minecraft.ChatFormatting.YELLOW));
        t.add(Component.literal("0.5s Cooldown Between Shots").withStyle(net.minecraft.ChatFormatting.RED));
        
    }
}
