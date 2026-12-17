package sophisticated_wolves.gametest;

import net.minecraft.advancements.triggers.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import sophisticated_wolves.api.ModInfo;
import sophisticated_wolves.core.SWBlocks;
import sophisticated_wolves.core.SWEntities;
import sophisticated_wolves.core.SWItems;
import sophisticated_wolves.entity.SophisticatedWolf;
import sophisticated_wolves.entity.ai.AttackCancelGoal;
import sophisticated_wolves.entity.ai.CreeperAlertGoal;
import sophisticated_wolves.entity.ai.FeedGoal;
import sophisticated_wolves.entity.ai.FleeGoal;
import sophisticated_wolves.packets.PetNameMessageToServer;
import sophisticated_wolves.packets.WolfCommandsConfigMessageToServer;
import sophisticated_wolves.packets.WolfFoodConfigMessageToServer;
import sophisticated_wolves.packets.WolfTargetsConfigMessageToServer;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;

import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static sophisticated_wolves.core.SWAdvancements.*;

/**
 * Sophisticated Wolves
 *
 * @author NightKosh
 * @license Lesser GNU Public License v3 (http://www.gnu.org/licenses/lgpl.html)
 */
public class AdvancementTests {

    private static final Identifier ARENA = Identifier.fromNamespaceAndPath(ModInfo.ID, "gametest/whistle");
    private static final BlockPos HOME = new BlockPos(12, 1, 2);

    static void register() {
        SWGameTests.add("advancements", "adv_tree", AdvancementTests::tree);
        test("upgrade", AdvancementTests::upgrade);
        test("rename", AdvancementTests::rename);
        test("carrier", AdvancementTests::carrier);
        test("whistle", AdvancementTests::whistle);
        test("kennel", AdvancementTests::kennel);
        test("commands", AdvancementTests::commands);
        test("food", AdvancementTests::food);
        test("targets", AdvancementTests::targets);
        test("foreign_wolf", AdvancementTests::foreign);
        test("well_fed", AdvancementTests::feed);
        test("stand_down", AdvancementTests::standDown);
        test("creeper", AdvancementTests::creeper);
        test("retreat", AdvancementTests::retreat);
        for (var id : List.of(ANTIDOTE, FIREPROOF)) {
            SWGameTests.add("advancements", "adv_" + id.getPath(), ARENA, 100, h -> shake(h, id));
        }

        unlock("dog_tag", Items.STRING, List.of("dog_tag", "dog_tag_rabbit"));
        unlock("dog_bowl_and_kennel", Items.BRICK, List.of("dog_bowl", "kennel"));
        unlock("pet_carrier", Items.IRON_BARS, List.of("pet_carrier"));
        unlock("whistle", Items.GOLD_INGOT, List.of("whistle"));
        var treats = new ArrayList<String>();
        for (String meat : List.of("beef", "chicken", "mutton", "pork", "rabbit")) {
            treats.add("dog_treat_" + meat);
            treats.add("dog_treat_" + meat + "_cooked");
        }
        unlock("dog_treat", Items.WHEAT, treats);
    }

    private static void tree(GameTestHelper h) {
        var manager = h.getLevel().getServer().getAdvancements();
        var root = Identifier.withDefaultNamespace("husbandry/tame_an_animal");
        var visible = new HashSet<Identifier>();
        var hidden = new HashSet<Identifier>();
        for (var entry : manager.getAllAdvancements()) {
            if (!entry.id().getNamespace().equals(ModInfo.ID)) continue;
            if (entry.id().getPath().startsWith("unlock/")) {
                h.assertTrue(entry.value().display().isEmpty(), "Visible recipe unlock " + entry.id());
                hidden.add(entry.id());
                continue;
            }
            visible.add(entry.id());
            h.assertTrue(entry.value().display().isPresent(), "Missing display for " + entry.id());
            var current = entry;
            var path = new HashSet<Identifier>();
            while (!current.id().equals(root)) {
                h.assertTrue(path.add(current.id()), "Cycle in advancement tree at " + current.id());
                var parent = current.value().parent();
                h.assertTrue(parent.isPresent(), "Disconnected advancement " + current.id());
                current = manager.get(parent.orElseThrow());
                h.assertTrue(current != null, "Missing parent " + parent);
            }
        }
        h.assertTrue(visible.equals(Set.of(SOPHISTICATED_TASTE, NAME_TO_REMEMBER, PORTABLE_FRIEND,
                BACK_TO_THE_WILD, ANTIDOTE, FIREPROOF, CREEPER_ALERT, STAND_DOWN, TACTICAL_RETREAT,
                COME_HERE, WELL_FED, HOME_SWEET_HOME, NEW_TRICKS, SELF_SERVICE, TERRITORIAL, THE_TERMINAL_LIST)),
                "Unexpected advancement tree: " + visible);
        h.assertTrue(hidden.size() == 5, "Unexpected recipe unlocks: " + hidden);
        h.succeed();
    }

    private static void test(String name, BiConsumer<GameTestHelper, ServerPlayer> scenario) {
        SWGameTests.add("advancements", "adv_" + name, ARENA, helper -> {
            var player = player(helper);
            try {
                expect(helper, player);
                scenario.accept(helper, player);
                helper.succeed();
            } finally {
                player.getAdvancements().clearTriggers();
            }
        });
    }

    private static ServerPlayer player(GameTestHelper h) {
        var player = (ServerPlayer) h.makeMockServerPlayer(GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(h.absolutePos(HOME)));
        // A mock server player has real advancement progress but no client for recipe book packets.
        new ServerGamePacketListenerImpl(h.getLevel().getServer(), new Connection(PacketFlow.SERVERBOUND),
                player, CommonListenerCookie.createInitial(player.getGameProfile(), false)) {
            @Override
            public void send(Packet<?> packet) {
            }
        };
        return player;
    }

    private static void expect(GameTestHelper h, ServerPlayer player, Identifier... expected) {
        var earned = new HashSet<Identifier>();
        for (var entry : h.getLevel().getServer().getAdvancements().getAllAdvancements()) {
            if (entry.id().getNamespace().equals(ModInfo.ID) && player.getAdvancements().getOrStartProgress(entry).isDone()) {
                earned.add(entry.id());
            }
        }
        h.assertTrue(earned.equals(Set.of(expected)), "Expected " + List.of(expected) + ", earned " + earned);
    }

    private static SophisticatedWolf wolf(GameTestHelper h, ServerPlayer player) {
        var wolf = h.spawn(SWEntities.getSophisticatedWolfType(), HOME.east(3));
        wolf.setTame(true, true);
        wolf.setOwner(player);
        wolf.setOnGround(true);
        return wolf;
    }

    private static <T extends Goal> T goal(SophisticatedWolf wolf, Class<T> type) {
        return wolf.goalSelector.getAvailableGoals().stream().map(WrappedGoal::getGoal)
                .filter(type::isInstance).map(type::cast).findFirst().orElseThrow();
    }

    private static void upgrade(GameTestHelper h, ServerPlayer player) {
        var pet = h.spawn(EntityTypes.WOLF, HOME.east());
        player.setItemInHand(MAIN_HAND, new ItemStack(SWItems.getDogTreat()));
        player.interactOn(pet, MAIN_HAND, Vec3.ZERO);
        expect(h, player);
        pet.setOwner(player);
        pet.setTame(true, true);
        player.interactOn(pet, MAIN_HAND, Vec3.ZERO);
        expect(h, player, SOPHISTICATED_TASTE);
    }

    private static void rename(GameTestHelper h, ServerPlayer player) {
        var pet = wolf(h, player);
        player.setItemInHand(MAIN_HAND, new ItemStack(SWItems.getDogTag()));
        player.interactOn(pet, MAIN_HAND, Vec3.ZERO);
        expect(h, player);
        new PetNameMessageToServer(pet.getId(), "Luna").applyTo(player);
        expect(h, player, NAME_TO_REMEMBER);
    }

    private static void useOnFloor(GameTestHelper h, ServerPlayer player) {
        var pos = h.absolutePos(HOME.east(2).below());
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        player.getMainHandItem().getItem().useOn(new UseOnContext(player, MAIN_HAND, hit));
    }

    private static void carrier(GameTestHelper h, ServerPlayer player) {
        player.setItemInHand(MAIN_HAND, new ItemStack(SWItems.getPetCarrier()));
        useOnFloor(h, player);
        expect(h, player);
        player.interactOn(wolf(h, player), MAIN_HAND, Vec3.ZERO);
        expect(h, player, PORTABLE_FRIEND);
        useOnFloor(h, player);
        expect(h, player, PORTABLE_FRIEND, BACK_TO_THE_WILD);
    }

    private static void whistle(GameTestHelper h, ServerPlayer player) {
        player.setItemInHand(MAIN_HAND, new ItemStack(SWItems.getWhistle()));
        var pet = wolf(h, player);
        pet.setOrderedToSit(true);
        SWItems.getWhistle().use(h.getLevel(), player, MAIN_HAND);
        expect(h, player);
        pet.setOrderedToSit(false);
        SWItems.getWhistle().use(h.getLevel(), player, MAIN_HAND);
        expect(h, player, COME_HERE);
    }

    private static void kennel(GameTestHelper h, ServerPlayer player) {
        player.setItemInHand(MAIN_HAND, new ItemStack(SWBlocks.getDogBowl()));
        useOnFloor(h, player);
        h.assertBlockPresent(SWBlocks.getDogBowl(), HOME.east(2));
        expect(h, player);
        h.setBlock(HOME.east(2), Blocks.AIR);
        player.setItemInHand(MAIN_HAND, new ItemStack(SWBlocks.getKennel()));
        useOnFloor(h, player);
        h.assertBlockPresent(SWBlocks.getKennel(), HOME.east(2));
        expect(h, player, HOME_SWEET_HOME);
    }

    private static void commands(GameTestHelper h, ServerPlayer player) {
        int id = wolf(h, player).getId();
        new WolfCommandsConfigMessageToServer(id, true, false).applyTo(player);
        expect(h, player, NEW_TRICKS);
        new WolfCommandsConfigMessageToServer(id, false, true).applyTo(player);
        expect(h, player, NEW_TRICKS, TERRITORIAL);
    }

    private static void food(GameTestHelper h, ServerPlayer player) {
        int id = wolf(h, player).getId();
        new WolfFoodConfigMessageToServer(id, true, false, false, false, false, false).applyTo(player);
        expect(h, player, NEW_TRICKS);
        new WolfFoodConfigMessageToServer(id, true, true, false, false, false, false).applyTo(player);
        expect(h, player, NEW_TRICKS, SELF_SERVICE);
    }

    private static void targets(GameTestHelper h, ServerPlayer player) {
        int id = wolf(h, player).getId();
        new WolfTargetsConfigMessageToServer(id, true, false, false, false, false, false).applyTo(player);
        expect(h, player, NEW_TRICKS);
        new WolfTargetsConfigMessageToServer(id, true, true, false, false, false, false).applyTo(player);
        expect(h, player, NEW_TRICKS, THE_TERMINAL_LIST);
    }

    private static void foreign(GameTestHelper h, ServerPlayer player) {
        var pet = wolf(h, player);
        pet.setOwner(h.makeMockPlayer(GameType.SURVIVAL));
        int id = pet.getId();
        var commands = WolfCommandsConfigMessageToServer.getFromWolf(pet);
        var food = WolfFoodConfigMessageToServer.getFromWolf(pet);
        var targets = WolfTargetsConfigMessageToServer.getFromWolf(pet);
        new WolfCommandsConfigMessageToServer(id, false, true).applyTo(player);
        new WolfFoodConfigMessageToServer(id, true, true, true, true, true, true).applyTo(player);
        new WolfTargetsConfigMessageToServer(id, true, true, true, true, true, true).applyTo(player);
        new PetNameMessageToServer(id, "Rex").applyTo(player);
        expect(h, player);
        h.assertTrue(commands.equals(WolfCommandsConfigMessageToServer.getFromWolf(pet))
                        && food.equals(WolfFoodConfigMessageToServer.getFromWolf(pet))
                        && targets.equals(WolfTargetsConfigMessageToServer.getFromWolf(pet)) && !pet.hasCustomName(),
                "Visitor changed a pet owned by another player");
    }

    private static void feed(GameTestHelper h, ServerPlayer player) {
        var pet = wolf(h, player);
        pet.updateFood(true, true, true, true, true, true);
        var food = h.spawnItem(Items.BEEF, HOME.east(3));
        var feed = goal(pet, FeedGoal.class);
        h.assertTrue(!feed.canUse(), "Healthy wolf started feeding");
        expect(h, player);
        pet.setHealth(pet.getMaxHealth() - 1);
        h.assertTrue(feed.canUse(), "No food found");
        feed.start();
        feed.tick();
        h.assertTrue(food.isRemoved(), "Food was not consumed");
        expect(h, player, WELL_FED);
    }

    private static void standDown(GameTestHelper h, ServerPlayer player) {
        var pet = wolf(h, player);
        var cancel = goal(pet, AttackCancelGoal.class);
        h.assertTrue(!cancel.canUse(), "No command issued");
        var enemy = h.spawn(EntityTypes.ZOMBIE, HOME.east(5));
        pet.setTarget(enemy);
        player.setShiftKeyDown(true);
        h.assertTrue(cancel.canUse(), "Stop command ignored");
        cancel.start();
        for (int i = 0; i < 31; i++) cancel.tick();
        h.assertTrue(pet.getTarget() == null, "Attack did not stop");
        expect(h, player, STAND_DOWN);
        enemy.discard();
    }

    private static void creeper(GameTestHelper h, ServerPlayer player) {
        var alert = goal(wolf(h, player), CreeperAlertGoal.class);
        h.assertTrue(!alert.canUse(), "Alert without creeper");
        var creeper = h.spawn(EntityTypes.CREEPER, HOME.east(6));
        h.assertTrue(alert.canUse(), "Nearby creeper not detected");
        alert.start();
        expect(h, player, CREEPER_ALERT);
        creeper.discard();
    }

    private static void retreat(GameTestHelper h, ServerPlayer player) {
        var pet = wolf(h, player);
        var flee = goal(pet, FleeGoal.class);
        var enemy = h.spawn(EntityTypes.ZOMBIE, HOME.east(5));
        h.assertTrue(!flee.canUse(), "Healthy wolf fled");
        pet.setHealth(1);
        pet.getRandom().setSeed(42);
        for (int i = 0; i < 100; i++) {
            if (flee.canUse()) {
                flee.start();
                break;
            }
        }
        expect(h, player, TACTICAL_RETREAT);
        enemy.discard();
    }

    private static void shake(GameTestHelper h, Identifier id) {
        var player = player(h);
        var pet = wolf(h, player);
        if (id.equals(ANTIDOTE)) {
            pet.addEffect(new MobEffectInstance(MobEffects.POISON, 300));
        } else {
            pet.igniteForTicks(200);
        }
        expect(h, player);
        h.succeedWhen(() -> {
            h.assertTrue(!pet.hasEffect(MobEffects.POISON) && !pet.isOnFire(), "Still poisoned or burning");
            expect(h, player, id);
            player.getAdvancements().clearTriggers();
        });
    }

    private static void unlock(String group, Item ingredient, List<String> recipes) {
        test("unlock_" + group, (h, player) -> {
            var unrelated = new ItemStack(Items.DIRT);
            player.getInventory().setItem(0, unrelated);
            CriteriaTriggers.INVENTORY_CHANGED.trigger(player, player.getInventory(), unrelated);
            expect(h, player);
            var stack = new ItemStack(ingredient);
            player.getInventory().setItem(0, stack);
            CriteriaTriggers.INVENTORY_CHANGED.trigger(player, player.getInventory(), stack);
            var unlockId = Identifier.fromNamespaceAndPath(ModInfo.ID, "unlock/" + group);
            expect(h, player, unlockId);
            var rewards = h.getLevel().getServer().getAdvancements().get(unlockId).value().rewards().recipes();
            h.assertTrue(rewards.size() == recipes.size(), "Unexpected recipe count for " + group);
            for (String recipe : recipes) {
                var id = Identifier.fromNamespaceAndPath(ModInfo.ID, recipe);
                h.assertTrue(player.getRecipeBook().contains(ResourceKey.create(Registries.RECIPE, id)), "Locked recipe " + id);
            }
        });
    }
}
