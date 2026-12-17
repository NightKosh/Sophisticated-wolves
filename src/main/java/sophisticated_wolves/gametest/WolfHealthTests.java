package sophisticated_wolves.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import sophisticated_wolves.api.ModInfo;
import sophisticated_wolves.core.SWConfiguration;
import sophisticated_wolves.core.SWEntities;
import sophisticated_wolves.entity.SophisticatedWolf;
import sophisticated_wolves.util.LevelUtils;

import static net.minecraft.world.InteractionHand.MAIN_HAND;

/**
 * Sophisticated Wolves
 *
 * @author NightKosh
 * @license Lesser GNU Public License v3 (http://www.gnu.org/licenses/lgpl.html)
 */
public class WolfHealthTests {

    private static final String GROUP = "wolf_health";
    private static final Identifier ARENA = Identifier.fromNamespaceAndPath(ModInfo.ID, "gametest/whistle");
    private static final BlockPos HOME = new BlockPos(4, 1, 2);

    static void register() {
        test("cactus", (h, w, p) -> immunity(h, w, SWConfiguration.IMMUNE_TO_CACTI, w.damageSources().cactus()));
        test("berries", (h, w, p) -> immunity(h, w, SWConfiguration.IMMUNE_TO_SWEET_BERRY_BUSH, w.damageSources().sweetBerryBush()));
        test("fire", (h, w, p) -> damage(h, w, w.damageSources().inFire(), 1));
        test("lava", (h, w, p) -> damage(h, w, w.damageSources().lava(), 4));
        test("drowning", (h, w, p) -> damage(h, w, w.damageSources().drown(), 2));
        test("fall", WolfHealthTests::fall);
        test("owner_hit", WolfHealthTests::ownerHit);
        test("foreign_hit", WolfHealthTests::foreignHit);
        test("pvp_off", WolfHealthTests::pvpOff);
        test("pvp_off_environment", (h, w, p) -> withPvp(h, false, () -> damage(h, w, w.damageSources().lava(), 4)));
        test("armor", WolfHealthTests::armor);
        test("armor_bypass", WolfHealthTests::armorBypass);
        SWGameTests.add(GROUP, "health_armor_break", ARENA, 40, WolfHealthTests::armorBreak);
        test("feeding", WolfHealthTests::feeding);
        test("critical", WolfHealthTests::critical);
        SWGameTests.add(GROUP, "health_shake_fire", ARENA, 100, WolfHealthTests::extinguish);
        SWGameTests.add(GROUP, "health_shake_effects", ARENA, 100, WolfHealthTests::shakeEffects);
        SWGameTests.add(GROUP, "health_escape_water", ARENA, 40, h -> rescue(h, true));
        SWGameTests.add(GROUP, "health_escape_lava", ARENA, 40, h -> rescue(h, false));
    }

    private interface Scenario {
        void run(GameTestHelper helper, SophisticatedWolf wolf, Player owner);
    }

    private static void test(String name, Scenario scenario) {
        SWGameTests.add(GROUP, "health_" + name, helper -> {
            var wolf = spawn(helper, BlockPos.ZERO);
            scenario.run(helper, wolf, (Player) wolf.getOwner());
            helper.succeed();
        });
    }

    private static SophisticatedWolf spawn(GameTestHelper helper, BlockPos pos) {
        var owner = helper.makeMockPlayer(GameType.SURVIVAL);
        owner.setPos(Vec3.atBottomCenterOf(helper.absolutePos(pos)));
        var wolf = helper.spawn(SWEntities.getSophisticatedWolfType(), pos);
        wolf.setOwner(owner);
        wolf.setTame(true, true);
        wolf.setOnGround(true);
        helper.assertTrue(wolf.getHealth() == SWConfiguration.WOLVES_HEALTH_TAMED.get(), "Wrong initial health");
        return wolf;
    }

    private static void damage(GameTestHelper h, SophisticatedWolf wolf, DamageSource source, int amount) {
        float before = wolf.getHealth();
        wolf.hurtServer(h.getLevel(), source, amount);
        h.assertTrue(wolf.getHealth() == before - amount,
                source + " expected health " + (before - amount) + ", got " + wolf.getHealth());
    }

    private static void blocked(GameTestHelper h, SophisticatedWolf wolf, DamageSource source) {
        float before = wolf.getHealth();
        boolean hit = wolf.hurtServer(h.getLevel(), source, 2);
        h.assertTrue(!hit && wolf.getHealth() == before, "Unexpected damage from " + source);
    }

    private static void immunity(GameTestHelper h, SophisticatedWolf wolf,
                                 ModConfigSpec.ConfigValue<Boolean> setting, DamageSource source) {
        boolean original = setting.get();
        try {
            setting.set(true);
            blocked(h, wolf, source);
            setting.set(false);
            damage(h, wolf, source, 1);
        } finally {
            setting.set(original);
        }
    }

    private static void fall(GameTestHelper h, SophisticatedWolf wolf, Player owner) {
        float before = wolf.getHealth();
        wolf.causeFallDamage(3, 1, wolf.damageSources().fall());
        h.assertTrue(wolf.getHealth() == before, "Damage from a three-block fall");
        wolf.causeFallDamage(7, 1, wolf.damageSources().fall());
        h.assertTrue(wolf.getHealth() == before - 4, "Wrong damage from a seven-block fall");
    }

    private static void withPvp(GameTestHelper h, boolean enabled, Runnable test) {
        var rules = h.getLevel().getGameRules();
        boolean original = rules.get(GameRules.PVP);
        try {
            rules.set(GameRules.PVP, enabled, null);
            test.run();
        } finally {
            rules.set(GameRules.PVP, original, null);
        }
    }

    private static void ownerHit(GameTestHelper h, SophisticatedWolf wolf, Player owner) {
        withPvp(h, true, () -> {
            wolf.setOrderedToSit(true);
            blocked(h, wolf, wolf.damageSources().playerAttack(owner));
            h.assertTrue(wolf.isOrderedToSit(), "Accidental hit cancelled sit order");
            owner.setShiftKeyDown(true);
            damage(h, wolf, wolf.damageSources().playerAttack(owner), 2);
        });
    }

    private static void foreignHit(GameTestHelper h, SophisticatedWolf wolf, Player owner) {
        var other = h.makeMockPlayer(GameType.SURVIVAL);
        withPvp(h, true, () -> damage(h, wolf, wolf.damageSources().playerAttack(other), 2));
    }

    private static void pvpOff(GameTestHelper h, SophisticatedWolf wolf, Player owner) {
        var other = h.makeMockPlayer(GameType.SURVIVAL);
        withPvp(h, false, () -> {
            blocked(h, wolf, wolf.damageSources().playerAttack(other));
            owner.setShiftKeyDown(true);
            blocked(h, wolf, wolf.damageSources().playerAttack(owner));
        });
    }

    private static void armor(GameTestHelper h, SophisticatedWolf wolf, Player owner) {
        var armor = new ItemStack(Items.WOLF_ARMOR);
        wolf.setItemSlot(EquipmentSlot.BODY, armor);
        var other = h.makeMockPlayer(GameType.SURVIVAL);
        withPvp(h, true, () -> {
            blocked(h, wolf, wolf.damageSources().playerAttack(owner));
            h.assertTrue(armor.getDamageValue() == 0, "Protected hit damaged armor");
            wolf.hurtServer(h.getLevel(), wolf.damageSources().playerAttack(other), 3);
            h.assertTrue(wolf.getHealth() == wolf.getMaxHealth() && armor.getDamageValue() == 3,
                    "Armor did not absorb three damage");
        });
    }

    private static void armorBypass(GameTestHelper h, SophisticatedWolf wolf, Player owner) {
        wolf.setItemSlot(EquipmentSlot.BODY, new ItemStack(Items.WOLF_ARMOR));
        damage(h, wolf, wolf.damageSources().drown(), 2);
        h.assertTrue(wolf.getItemBySlot(EquipmentSlot.BODY).getDamageValue() == 0, "Drowning damaged armor");
    }

    private static void armorBreak(GameTestHelper h) {
        var wolf = spawn(h, HOME);
        var armor = new ItemStack(Items.WOLF_ARMOR);
        armor.setDamageValue(armor.getMaxDamage() - 1);
        wolf.setItemSlot(EquipmentSlot.BODY, armor);
        wolf.hurtServer(h.getLevel(), wolf.damageSources().inFire(), 1);
        h.assertTrue(wolf.getItemBySlot(EquipmentSlot.BODY).isEmpty(), "Broken armor still equipped");
        h.assertTrue(wolf.getHealth() == wolf.getMaxHealth(), "Last point of armor failed");
        h.runAfterDelay(21, () -> {
            damage(h, wolf, wolf.damageSources().inFire(), 1);
            h.succeed();
        });
    }

    private static void feeding(GameTestHelper h, SophisticatedWolf wolf, Player owner) {
        wolf.setHealth(wolf.getMaxHealth() - 10);
        owner.setItemInHand(MAIN_HAND, new ItemStack(Items.APPLE, 2));
        owner.interactOn(wolf, MAIN_HAND, Vec3.ZERO);
        h.assertTrue(wolf.getHealth() == wolf.getMaxHealth() - 10 && owner.getMainHandItem().getCount() == 2,
                "Invalid food consumed");
        owner.setItemInHand(MAIN_HAND, new ItemStack(Items.COOKED_BEEF, 3));
        owner.interactOn(wolf, MAIN_HAND, Vec3.ZERO);
        h.assertTrue(wolf.getHealth() == wolf.getMaxHealth() - 2 && owner.getMainHandItem().getCount() == 2,
                "Wrong steak healing or cost");
        owner.interactOn(wolf, MAIN_HAND, Vec3.ZERO);
        h.assertTrue(wolf.getHealth() == wolf.getMaxHealth() && owner.getMainHandItem().getCount() == 1,
                "Healing did not stop at maximum health");
    }

    private static void critical(GameTestHelper h, SophisticatedWolf wolf, Player owner) {
        var threshold = SWConfiguration.WOLVES_HEALTH_FLEE;
        int original = threshold.get();
        try {
            threshold.set(3);
            wolf.setHealth(3);
            // Exercise both outcomes of the 1-in-10 damage roll without relying on chance.
            wolf.getRandom().setSeed(1);
            blocked(h, wolf, wolf.damageSources().generic());
            wolf.getRandom().setSeed(0);
            damage(h, wolf, wolf.damageSources().generic(), 1);
        } finally {
            threshold.set(original);
        }
    }

    private static void rescue(GameTestHelper h, boolean water) {
        var wolf = spawn(h, HOME);
        wolf.updateCommands(false, false);
        // The first landing candidate has air above it but burns a wolf standing on it.
        h.setBlock(HOME.offset(-2, -1, -2), Blocks.MAGMA_BLOCK);
        var hazard = HOME.east(16);
        for (var pos : BlockPos.betweenClosed(hazard.offset(-2, 0, -2), hazard.offset(2, 1, 2))) {
            h.setBlock(pos, water ? Blocks.WATER : Blocks.LAVA);
        }
        wolf.setPos(Vec3.atBottomCenterOf(h.absolutePos(hazard)));
        if (water) wolf.setAirSupply(-19);
        h.succeedWhen(() -> {
            var pos = wolf.blockPosition();
            h.assertTrue(wolf.isAlive() && wolf.getHealth() < wolf.getMaxHealth(), "Hazard did not damage wolf");
            h.assertTrue(wolf.distanceToSqr(wolf.getOwner()) <= 8, "Wolf did not escape to owner: " + pos);
            h.assertTrue(!h.getLevel().getBlockState(pos.below()).is(Blocks.MAGMA_BLOCK), "Landed on magma");
            h.assertTrue(LevelUtils.isPositionSafe(h.getLevel(), pos.getX(), pos.getY(), pos.getZ()), "Unsafe landing");
        });
    }

    private static void extinguish(GameTestHelper h) {
        var wolf = spawn(h, HOME);
        wolf.igniteForTicks(200);
        h.assertTrue(wolf.isOnFire(), "Wolf did not ignite");
        h.succeedWhen(() -> h.assertTrue(wolf.isAlive() && !wolf.isOnFire(), "Wolf did not extinguish itself"));
    }

    private static void shakeEffects(GameTestHelper h) {
        var wolf = spawn(h, HOME);
        wolf.addEffect(new MobEffectInstance(MobEffects.POISON, 300));
        wolf.addEffect(new MobEffectInstance(MobEffects.WITHER, 300));
        wolf.addEffect(new MobEffectInstance(MobEffects.SPEED, 300));
        h.assertTrue(wolf.hasEffect(MobEffects.POISON) && wolf.hasEffect(MobEffects.WITHER), "Effects missing");
        h.succeedWhen(() -> h.assertTrue(wolf.isAlive() && !wolf.hasEffect(MobEffects.POISON)
                && !wolf.hasEffect(MobEffects.WITHER) && wolf.hasEffect(MobEffects.SPEED), "Shake removed wrong effects"));
    }
}
