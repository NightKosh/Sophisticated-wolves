package sophisticated_wolves.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import sophisticated_wolves.api.ModInfo;
import sophisticated_wolves.block_entity.BlockEntityDogBowl;
import sophisticated_wolves.core.SWBlocks;
import sophisticated_wolves.core.SWConfiguration;
import sophisticated_wolves.core.SWEntities;
import sophisticated_wolves.entity.SophisticatedWolf;
import sophisticated_wolves.entity.ai.*;

import java.util.List;

/**
 * Sophisticated Wolves
 *
 * @author NightKosh
 * @license Lesser GNU Public License v3 (http://www.gnu.org/licenses/lgpl.html)
 */
public class WolfAiTests {

    // Reuse the flat 43 x 5 arena. Keep the owner well inside its safe landing area.
    private static final Identifier ARENA = Identifier.fromNamespaceAndPath(ModInfo.ID, "gametest/whistle");
    private static final BlockPos HOME = new BlockPos(4, 1, 2);

    static void register() {
        test("bowl", (h, w, p) -> bowl(h, w, SWBlocks.getDogBowl()));
        test("bowl_removed", WolfAiTests::removedBowls);
        test("bowl_north", WolfAiTests::northBowl);
        test("bowl_dimension", WolfAiTests::bowlDimension);
        test("kennel", (h, w, p) -> bowl(h, w, SWBlocks.getKennel()));
        test("food_filters", WolfAiTests::foods);
        test("food_interrupted", WolfAiTests::interruptFeeding);
        test("follow", WolfAiTests::follow);
        test("guard", WolfAiTests::guard);
        test("targets", WolfAiTests::targets);
        test("defend_owner", WolfAiTests::defend);
        test("assist_owner", WolfAiTests::assist);
        test("assist_timeout", WolfAiTests::assistTimeout);
        test("stand_down", WolfAiTests::standDown);
        test("flee_threshold", WolfAiTests::flee);
        SWGameTests.add("wolf_ai", "ai_feeding_priority", ARENA, 100, WolfAiTests::feedingPriority);
        SWGameTests.add("wolf_ai", "ai_walk_to_food", ARENA, 120, WolfAiTests::walkToFood);
    }

    private interface Scenario {
        void run(GameTestHelper helper, SophisticatedWolf wolf, Player owner);
    }

    private static void test(String name, Scenario scenario) {
        SWGameTests.add("wolf_ai", "ai_" + name, ARENA, helper -> {
            var wolf = spawn(helper);
            scenario.run(helper, wolf, (Player) wolf.getOwner());
            wolf.discard();
            helper.succeed();
        });
    }

    private static SophisticatedWolf spawn(GameTestHelper helper) {
        var owner = helper.makeMockPlayer(GameType.SURVIVAL);
        owner.setPos(Vec3.atBottomCenterOf(helper.absolutePos(HOME)));
        var wolf = helper.spawn(SWEntities.getSophisticatedWolfType(), HOME);
        wolf.setTame(true, true);
        wolf.setOwner(owner);
        wolf.setOnGround(true);
        wolf.updateCommands(true, false);
        wolf.updateTargets(false, false, false, false, false, false);
        return wolf;
    }

    private static <T extends Goal> T goal(GoalSelector selector, Class<T> type) {
        return selector.getAvailableGoals().stream().map(WrappedGoal::getGoal)
                .filter(type::isInstance).map(type::cast).findFirst().orElseThrow(
                        () -> new IllegalStateException("Unregistered goal " + type.getSimpleName()));
    }

    private static void bowl(GameTestHelper h, SophisticatedWolf wolf, Block block) {
        var pos = HOME.east();
        h.setBlock(pos, block);
        var bowl = h.getBlockEntity(pos, BlockEntityDogBowl.class);
        var feed = goal(wolf.goalSelector, FeedFromBowlGoal.class);
        bowl.setFoodAmount(3);
        h.assertTrue(!feed.canUse(), "Healthy wolf looked for food");
        wolf.setHealth(wolf.getMaxHealth() - 2);
        wolf.setOrderedToSit(true);
        h.assertTrue(!feed.canUse(), "Sitting wolf looked for food");
        wolf.setOrderedToSit(false);
        h.assertTrue(feed.canUse(), "Wolf did not find " + block);
        feed.start();
        feed.tick();
        h.assertTrue(feed.canContinueToUse() && bowl.getFoodAmount() == 2
                && wolf.getHealth() == wolf.getMaxHealth() - 1, "Incorrect first serving");
        feed.tick();
        h.assertTrue(!feed.canContinueToUse() && bowl.getFoodAmount() == 1
                && wolf.getHealth() == wolf.getMaxHealth(), "Did not stop when healed");
        wolf.setHealth(wolf.getMaxHealth() - 2);
        h.assertTrue(feed.canUse(), "Last serving ignored");
        feed.start();
        feed.tick();
        h.assertTrue(!feed.canContinueToUse() && bowl.getFoodAmount() == 0
                && wolf.getHealth() == wolf.getMaxHealth() - 1, "Empty bowl still feeding");
    }

    private static BlockEntityDogBowl filledBowl(GameTestHelper h, BlockPos pos) {
        h.setBlock(pos, SWBlocks.getDogBowl());
        var bowl = h.getBlockEntity(pos, BlockEntityDogBowl.class);
        bowl.setFoodAmount(2);
        return bowl;
    }

    private static void removedBowls(GameTestHelper h, SophisticatedWolf wolf, Player owner) {
        var feed = goal(wolf.goalSelector, FeedFromBowlGoal.class);
        wolf.setHealth(wolf.getMaxHealth() - 2);
        // Discover both bowls before removing either, regardless of map iteration order.
        var first = filledBowl(h, HOME.east());
        h.assertTrue(feed.canUse(), "First bowl missing");
        first.setFoodAmount(0);
        filledBowl(h, HOME.west());
        h.assertTrue(feed.canUse(), "Second bowl missing");
        h.setBlock(HOME.east(), Blocks.AIR);
        h.setBlock(HOME.west(), Blocks.AIR);
        h.assertTrue(!feed.canContinueToUse(), "Wolf kept eating from a broken bowl");
        h.assertTrue(!feed.canUse(), "Wolf found a removed bowl");
        var replacement = filledBowl(h, HOME.east());
        h.assertTrue(feed.canUse(), "Replacement bowl missing");
        feed.tick();
        h.assertTrue(replacement.getFoodAmount() == 1, "Wolf ignored replacement bowl");
        replacement.setFoodAmount(0);
    }

    private static void northBowl(GameTestHelper h, SophisticatedWolf wolf, Player owner) {
        var bowl = filledBowl(h, HOME);
        wolf.setPos(owner.position().add(0, 0, 16));
        wolf.setHealth(wolf.getMaxHealth() - 2);
        h.assertTrue(goal(wolf.goalSelector, FeedFromBowlGoal.class).canUse(), "Missed bowl in northern chunk");
        bowl.setFoodAmount(0);
    }

    private static void bowlDimension(GameTestHelper h, SophisticatedWolf wolf, Player owner) {
        var bowl = filledBowl(h, HOME);
        wolf.setHealth(wolf.getMaxHealth() - 2);
        h.assertTrue(goal(wolf.goalSelector, FeedFromBowlGoal.class).canUse(), "Local bowl missing");
        var nether = h.getLevel().getServer().getLevel(Level.NETHER);
        h.assertTrue(nether != null, "Missing Nether");
        var other = new SophisticatedWolf(SWEntities.getSophisticatedWolfType(), nether);
        other.setPos(wolf.position());
        other.updateCommands(false, true);
        var probe = new FeedFromBowlGoal(other) {
            boolean findsBowl() {
                return findFeedObject();
            }
        };
        h.assertTrue(!probe.findsBowl(), "Nether wolf found an Overworld bowl");
        bowl.setFoodAmount(0);
    }

    private static void feedingPriority(GameTestHelper h) {
        var wolf = spawn(h);
        wolf.setHealth(wolf.getMaxHealth() - 2);
        wolf.updateFood(true, true, true, true, true, true);
        h.setBlock(HOME.east(), SWBlocks.getDogBowl());
        var bowl = h.getBlockEntity(HOME.east(), BlockEntityDogBowl.class);
        bowl.setFoodAmount(2);
        var meat = h.spawnItem(Items.COOKED_BEEF, HOME);
        h.succeedWhen(() -> {
            h.assertTrue(wolf.getHealth() == wolf.getMaxHealth(), "Wolf did not heal");
            h.assertTrue(bowl.getFoodAmount() == 0 && meat.isAlive(), "Dropped food took priority over bowl");
            meat.discard();
            wolf.discard();
        });
    }

    private static void walkToFood(GameTestHelper h) {
        var wolf = spawn(h);
        wolf.setHealth(wolf.getMaxHealth() - 1);
        wolf.updateFood(false, true, false, false, false, false);
        var food = h.spawnItem(Items.BEEF, HOME.east(6));
        var destination = food.position();
        h.succeedWhen(() -> {
            h.assertTrue(food.isRemoved() && wolf.getHealth() == wolf.getMaxHealth(), "Did not reach and eat beef");
            h.assertTrue(wolf.distanceToSqr(destination) < 4, "Healed without approaching food");
            wolf.discard();
        });
    }

    private static void foods(GameTestHelper h, SophisticatedWolf wolf, Player owner) {
        var groups = List.of(List.of(Items.BONE, Items.ROTTEN_FLESH),
                List.of(Items.BEEF, Items.PORKCHOP, Items.CHICKEN, Items.RABBIT, Items.MUTTON),
                List.of(Items.COD, Items.SALMON), List.of(Items.PUFFERFISH, Items.TROPICAL_FISH),
                List.of(Items.COOKED_BEEF, Items.COOKED_CHICKEN, Items.COOKED_PORKCHOP, Items.COOKED_MUTTON, Items.COOKED_RABBIT),
                List.of(Items.COOKED_COD, Items.COOKED_SALMON));
        var feed = goal(wolf.goalSelector, FeedGoal.class);
        for (int i = 0; i < groups.size(); i++) {
            for (Item item : groups.get(i)) {
                wolf.setHealth(wolf.getMaxHealth() - 1);
                var drop = h.spawnItem(item, HOME);
                drop.setItem(new ItemStack(item, 2));
                wolf.updateFood(i != 0, i != 1, i != 2, i != 3, i != 4, i != 5);
                h.assertTrue(!feed.canUse(), "Ignored exclusion of " + item);
                wolf.updateFood(i == 0, i == 1, i == 2, i == 3, i == 4, i == 5);
                h.assertTrue(feed.canUse(), "Could not find " + item);
                feed.start();
                feed.tick();
                h.assertTrue(wolf.getHealth() == wolf.getMaxHealth() && drop.getItem().getCount() == 1,
                        "Wrong consumption or healing for " + item);
                drop.discard();
            }
        }
        wolf.setHealth(wolf.getMaxHealth() - 1);
        wolf.updateFood(true, true, true, true, true, true);
        var apple = h.spawnItem(Items.APPLE, HOME);
        h.assertTrue(!feed.canUse(), "Wolf selected an apple");
        apple.discard();
    }

    private static void interruptFeeding(GameTestHelper h, SophisticatedWolf wolf, Player owner) {
        var feed = goal(wolf.goalSelector, FeedGoal.class);
        wolf.updateFood(true, true, true, true, true, true);
        wolf.setHealth(wolf.getMaxHealth() - 1);
        var drop = h.spawnItem(Items.BEEF, HOME.east(4));
        h.assertTrue(feed.canUse(), "No reachable food");
        feed.start();
        feed.tick();
        h.assertTrue(drop.isAlive() && wolf.getHealth() < wolf.getMaxHealth(), "Ate from a distance");
        wolf.setOrderedToSit(true);
        h.assertTrue(!feed.canContinueToUse(), "Sit order ignored");
        feed.stop();
        wolf.setOrderedToSit(false);
        h.assertTrue(feed.canUse(), "Did not resume seeking food");
        feed.start();
        wolf.updateFood(false, false, false, false, false, false);
        h.assertTrue(!feed.canContinueToUse(), "Still pursuing food after disabling it");
        feed.stop();
        wolf.updateFood(false, true, false, false, false, false);
        h.assertTrue(feed.canUse(), "Did not resume after enabling food");
        feed.start();
        drop.discard();
        h.assertTrue(!feed.canContinueToUse(), "Still pursuing removed food");
        feed.stop();
    }

    private static void follow(GameTestHelper h, SophisticatedWolf wolf, Player owner) {
        var follow = goal(wolf.goalSelector, SWFollowOwnerGoal.class);
        h.assertTrue(!follow.canUse(), "Following at close range");
        wolf.setPos(owner.position().add(36, 0, 0));
        wolf.updateCommands(false, false);
        h.assertTrue(!follow.canUse(), "Disabled follow ignored");
        wolf.updateCommands(true, false);
        wolf.setOrderedToSit(true);
        h.assertTrue(!follow.canUse(), "Sitting wolf followed");
        wolf.setOrderedToSit(false);
        h.assertTrue(follow.canUse(), "Did not follow distant owner");
        follow.start();
        follow.tick();
        h.assertTrue(wolf.distanceToSqr(owner) <= 8, "Did not teleport near owner: " + wolf.position() + " vs " + owner.position());
        follow.stop();
    }

    private static void guard(GameTestHelper h, SophisticatedWolf wolf, Player owner) {
        var guard = goal(wolf.goalSelector, StayNearGuardZone.class);
        h.assertTrue(!guard.canUse(), "Guard mode started without command");
        wolf.updateCommands(false, true);
        owner.setPos(owner.position().add(36, 0, 0));
        wolf.setPos(owner.position());
        wolf.setOrderedToSit(true);
        h.assertTrue(!guard.canUse(), "Guard ignored sit order");
        wolf.setOrderedToSit(false);
        h.assertTrue(guard.canUse(), "Guard did not return");
        guard.start();
        guard.tick();
        h.assertTrue(wolf.distanceToSqr(Vec3.atBottomCenterOf(h.absolutePos(HOME))) <= 8, "Guard missed its post");
        guard.stop();
    }

    private static void targets(GameTestHelper h, SophisticatedWolf wolf, Player owner) {
        var search = goal(wolf.targetSelector, SWNearestAttackableTargetGoal.class);
        List<EntityType<? extends Mob>> types = List.of(EntityTypes.SKELETON, EntityTypes.ZOMBIE,
                EntityTypes.SPIDER, EntityTypes.SLIME, EntityTypes.BLAZE, EntityTypes.PILLAGER);
        for (int i = 0; i < types.size(); i++) {
            var enemy = h.spawn(types.get(i), HOME.east(3));
            // Same search roll on both sides of the filter check (nextInt(5) == 0).
            wolf.getRandom().setSeed(0);
            wolf.updateTargets(i != 0, i != 1, i != 2, i != 3, i != 4, i != 5);
            h.assertTrue(!search.canUse(), "Selected disabled target " + types.get(i));
            wolf.updateTargets(i == 0, i == 1, i == 2, i == 3, i == 4, i == 5);
            wolf.getRandom().setSeed(0);
            h.assertTrue(search.canUse(), "Missed enabled target " + types.get(i));
            search.start();
            h.assertTrue(wolf.getTarget() == enemy, "Wrong target " + types.get(i));
            search.stop();
            enemy.discard();
        }
    }

    private static void defend(GameTestHelper h, SophisticatedWolf wolf, Player owner) {
        var defend = goal(wolf.targetSelector, SWOwnerHurtByTargetGoal.class);
        var enemy = h.spawn(EntityTypes.ZOMBIE, HOME.east(2));
        owner.tickCount = 10;
        owner.hurtServer(h.getLevel(), enemy.damageSources().mobAttack(enemy), 2);
        owner.setPos(owner.position().add(15, 0, 0));
        h.assertTrue(!defend.canUse(), "Defended a distant owner");
        owner.setPos(Vec3.atBottomCenterOf(h.absolutePos(HOME)));
        h.assertTrue(defend.canUse(), "Ignored attack on nearby owner");
        defend.start();
        h.assertTrue(wolf.getTarget() == enemy, "Did not target attacker");
        defend.stop();
        enemy.discard();
    }

    private static void assist(GameTestHelper h, SophisticatedWolf wolf, Player owner) {
        var assist = goal(wolf.targetSelector, SWOwnerHurtTargetGoal.class);
        var enemy = h.spawn(EntityTypes.ZOMBIE, HOME.east(3));
        owner.tickCount = 100;
        enemy.tickCount = 10;
        owner.setLastHurtMob(enemy);
        enemy.setLastHurtByMob(owner);
        h.assertTrue(assist.canUse(), "Ignored fresh hit on newly spawned enemy");
        assist.start();
        h.assertTrue(wolf.getTarget() == enemy, "Wrong assistance target");
        assist.stop();
        h.assertTrue(!assist.canUse(), "Reused the same attack");
        enemy.discard();
    }

    private static void assistTimeout(GameTestHelper h, SophisticatedWolf wolf, Player owner) {
        var assist = goal(wolf.targetSelector, SWOwnerHurtTargetGoal.class);
        var enemy = h.spawn(EntityTypes.ZOMBIE, HOME.east(3));
        owner.tickCount = 100;
        enemy.tickCount = 200;
        owner.setLastHurtMob(enemy);
        enemy.setLastHurtByMob(owner);
        owner.tickCount += 41;
        enemy.tickCount += 41;
        h.assertTrue(!assist.canUse(), "Reacted to stale hit");
        enemy.discard();
    }

    private static void standDown(GameTestHelper h, SophisticatedWolf wolf, Player owner) {
        var cancel = goal(wolf.goalSelector, AttackCancelGoal.class);
        var enemy = h.spawn(EntityTypes.ZOMBIE, HOME.east(3));
        wolf.setTarget(enemy);
        h.assertTrue(!cancel.canUse(), "Cancelled without command");
        owner.setShiftKeyDown(true);
        h.assertTrue(cancel.canUse(), "Missed sneak command");
        cancel.start();
        for (int i = 0; i < 30; i++) cancel.tick();
        h.assertTrue(wolf.getTarget() == enemy, "Stopped attacking too early");
        cancel.tick();
        h.assertTrue(wolf.getTarget() == null, "Still attacking after command");
        cancel.stop();
        enemy.discard();
    }

    private static void flee(GameTestHelper h, SophisticatedWolf wolf, Player owner) {
        var flee = goal(wolf.goalSelector, FleeGoal.class);
        wolf.setHealth(wolf.getMaxHealth());
        h.assertTrue(!flee.shouldFlee(), "Healthy wolf is fleeing");
        wolf.setHealth(SWConfiguration.WOLVES_HEALTH_FLEE.get());
        h.assertTrue(flee.shouldFlee(), "Critical health ignored");
        wolf.setTame(false, true);
        h.assertTrue(!flee.shouldFlee(), "Wild wolf uses pet flee rule");
    }

}
