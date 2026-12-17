package sophisticated_wolves.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.fox.Fox;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import sophisticated_wolves.api.pet_carrier.PetCarrier;
import sophisticated_wolves.core.SWEntities;
import sophisticated_wolves.core.SWItems;
import sophisticated_wolves.entity.SophisticatedWolf;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static sophisticated_wolves.SophisticatedWolvesMod.LOGGER;

import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.core.component.DataComponents.*;

/**
 * Sophisticated Wolves
 *
 * @author NightKosh
 * @license Lesser GNU Public License v3 (http://www.gnu.org/licenses/lgpl.html)
 */
public class PetCarrierTests {

    static void register() {
        registered("wolf", () -> EntityTypes.WOLF, WOLF_VARIANT, Registries.WOLF_VARIANT);
        registered("sophisticated_wolf", SWEntities::getSophisticatedWolfType, WOLF_VARIANT, Registries.WOLF_VARIANT);
        registered("cat", () -> EntityTypes.CAT, CAT_VARIANT, Registries.CAT_VARIANT);
        registered("chicken", () -> EntityTypes.CHICKEN, CHICKEN_VARIANT, Registries.CHICKEN_VARIANT);
        for (var variant : Rabbit.Variant.values()) {
            test("rabbit_" + variant.getSerializedName(), () -> EntityTypes.RABBIT, RABBIT_VARIANT, variant);
        }
        for (var variant : Fox.Variant.values()) {
            test("fox_" + variant.getSerializedName(), () -> EntityTypes.FOX, FOX_VARIANT, variant);
        }
        for (var variant : Parrot.Variant.values()) {
            add("parrot_" + variant.getSerializedName(),
                    helper -> roundTrip(helper, EntityTypes.PARROT, 0, PARROT_VARIANT, variant));
        }
        test("ocelot", () -> EntityTypes.OCELOT, null, null);
        test("armadillo", () -> EntityTypes.ARMADILLO, null, null);

        ownership("wolf", () -> EntityTypes.WOLF);
        ownership("sophisticated_wolf", SWEntities::getSophisticatedWolfType);
        ownership("cat", () -> EntityTypes.CAT);
        ownership("parrot", () -> EntityTypes.PARROT);
        add("reject_unsupported", helper -> {
            for (var type : List.of(EntityTypes.COW, EntityTypes.PIG, EntityTypes.SHEEP, EntityTypes.TURTLE)) {
                var pet = helper.spawn(type, BlockPos.ZERO);
                rejectBothHands(helper, pet);
                pet.discard();
            }
        });
    }

    private static void ownership(String name, Supplier<EntityType<? extends TamableAnimal>> type) {
        add("reject_wild_" + name, helper -> {
            var pet = helper.spawn(type.get(), BlockPos.ZERO);
            helper.assertTrue(!pet.isTame(), "Expected an untamed animal");
            rejectBothHands(helper, pet);
            helper.assertTrue(!pet.isTame() && pet.getOwnerReference() == null, "Wild animal gained an owner");
        });
        add("reject_foreign_" + name, helper -> {
            var pet = helper.spawn(type.get(), BlockPos.ZERO);
            var owner = helper.makeMockPlayer(GameType.SURVIVAL);
            pet.setOwner(owner);
            pet.setTame(true, true);
            rejectBothHands(helper, pet);
            helper.assertTrue(pet.isTame() && pet.getOwnerReference() != null
                    && pet.getOwnerReference().matches(owner), "Owner changed");
        });
    }

    private static void rejectBothHands(GameTestHelper helper, Animal pet) {
        for (var hand : InteractionHand.values()) {
            var player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.setItemInHand(hand, new ItemStack(SWItems.getPetCarrier()));
            rejectCapture(helper, player, pet, hand);
        }
    }

    private static void rejectCapture(GameTestHelper helper, Player player, Animal pet, InteractionHand hand) {
        var before = player.getItemInHand(hand).copy();
        player.interactOn(pet, hand, Vec3.ZERO);
        helper.assertTrue(pet.isAlive() && !pet.isRemoved(), "Unexpected capture of " + pet.getType());
        helper.assertTrue(ItemStack.matches(before, player.getItemInHand(hand)),
                "Carrier changed after rejected capture of " + pet.getType());
    }

    private static void add(String name, Consumer<GameTestHelper> run) {
        SWGameTests.add("pet_carrier", "carrier_" + name, helper -> {
            run.accept(helper);
            helper.succeed();
        });
    }

    // Data pack registries are available only after test functions have been registered.
    private static <T> void registered(String name, Supplier<EntityType<? extends Animal>> type,
                                       DataComponentType<Holder<T>> component, ResourceKey<Registry<T>> key) {
        for (int age : List.of(0, -1234)) {
            String testName = age == 0 ? name : "baby_" + name;
            add(testName, helper -> {
                var variants = helper.getLevel().registryAccess().lookupOrThrow(key).listElements().toList();
                helper.assertTrue(!variants.isEmpty(), "Empty variant registry " + key);
                for (var variant : variants) {
                    LOGGER.info("Testing carrier {} with {}", testName, variant.key().identifier());
                    roundTrip(helper, type.get(), age, component, variant);
                }
            });
        }
    }

    private static <T> void test(String name, Supplier<EntityType<? extends Animal>> type,
                                 DataComponentType<T> component, T variant) {
        add(name, helper -> roundTrip(helper, type.get(), 0, component, variant));
        add("baby_" + name, helper -> roundTrip(helper, type.get(), -1234, component, variant));
    }

    private static <T> void roundTrip(GameTestHelper helper, EntityType<? extends Animal> type, int age,
                                      DataComponentType<T> component, T variant) {
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        var pet = helper.spawn(type, BlockPos.ZERO);
        if (pet instanceof TamableAnimal tame) {
            tame.setOwner(player);
            tame.setTame(true, true);
            tame.setOrderedToSit(true);
        }
        if (component != null) {
            pet.setComponent(component, variant);
            check(helper, "initial variant", variant, pet.get(component));
        }
        customize(pet);
        pet.setCustomName(Component.literal("Pet_Name"));
        pet.setAge(age);
        var armor = ItemStack.EMPTY;
        if (age == 0 && pet.get(WOLF_VARIANT) != null) {
            armor = new ItemStack(Items.WOLF_ARMOR);
            armor.setDamageValue(7);
            pet.setItemSlot(EquipmentSlot.BODY, armor.copy());
        }
        pet.setHealth(1.5F);
        pet.addEffect(new MobEffectInstance(MobEffects.SPEED, 321, 1));

        var appearance = List.of(WOLF_VARIANT, WOLF_COLLAR, CAT_VARIANT, CAT_COLLAR, CHICKEN_VARIANT,
                FOX_VARIANT, RABBIT_VARIANT, PARROT_VARIANT);
        var expectedAppearance = appearance.stream().map(pet::get).toList();
        var expectedSettings = pet instanceof SophisticatedWolf wolf ? settings(wolf) : List.of();
        float maxHealth = pet.getMaxHealth();
        var carrier = new ItemStack(SWItems.getPetCarrier());
        player.setItemInHand(MAIN_HAND, carrier);
        player.interactOn(pet, MAIN_HAND, Vec3.ZERO);
        helper.assertTrue(pet.isRemoved(), "Animal was not captured");
        var data = carrier.get(CUSTOM_DATA);
        helper.assertTrue(data != null && data.copyTag().getStringOr(PetCarrier.CLASS_NAME, "")
                .equals(pet.getClass().getSimpleName()), "Missing or incorrect pet in carrier");

        // A second eligible animal must not replace the first, even if they share a type.
        var second = helper.spawn(type, BlockPos.ZERO);
        if (second instanceof TamableAnimal tame) {
            tame.setOwner(player);
            tame.setTame(true, true);
        }
        rejectCapture(helper, player, second, MAIN_HAND);
        second.discard();
        var other = pet instanceof Rabbit ? helper.spawn(EntityTypes.CHICKEN, BlockPos.ZERO)
                : helper.spawn(EntityTypes.RABBIT, BlockPos.ZERO);
        rejectCapture(helper, player, other, MAIN_HAND);
        other.discard();

        // Simulate saving and reloading the occupied carrier before release.
        var ops = helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
        var saved = ItemStack.CODEC.encodeStart(ops, carrier).getOrThrow();
        carrier = ItemStack.CODEC.parse(ops, saved).getOrThrow();
        player.setItemInHand(MAIN_HAND, carrier);
        var pos = helper.absolutePos(BlockPos.ZERO);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        var result = carrier.getItem().useOn(new UseOnContext(player, MAIN_HAND, hit));
        helper.assertTrue(result.consumesAction(), "Release failed");
        helper.assertTrue(!carrier.getOrDefault(CUSTOM_DATA, CustomData.EMPTY)
                .contains(PetCarrier.CLASS_NAME), "Carrier still occupied");
        var animals = helper.getLevel().getEntitiesOfClass(Animal.class, new AABB(pos).inflate(1));
        helper.assertTrue(animals.size() == 1, "Expected one released animal, found " + animals.size());
        var released = animals.getFirst();
        check(helper, "type", type, released.getType());
        check(helper, "name", Component.literal("Pet_Name"), released.getCustomName());
        check(helper, "age", age, released.getAge());
        helper.assertTrue(ItemStack.matches(armor, released.getItemBySlot(EquipmentSlot.BODY)), "Body armor changed");
        check(helper, "health", 1.5F, released.getHealth());
        check(helper, "max health", maxHealth, released.getMaxHealth());
        check(helper, "speed effect", new MobEffectInstance(MobEffects.SPEED, 321, 1), released.getEffect(MobEffects.SPEED));
        if (released instanceof TamableAnimal tame) {
            helper.assertTrue(tame.isTame() && tame.getOwnerReference() != null
                    && tame.getOwnerReference().matches(player), "Tame status or owner lost");
            helper.assertTrue(tame.isOrderedToSit(), "Sit order lost");
        }
        for (int i = 0; i < appearance.size(); i++) {
            var key = appearance.get(i);
            check(helper, key.toString(), expectedAppearance.get(i), released.get(key));
        }
        if (released instanceof SophisticatedWolf wolf) {
            check(helper, "wolf settings", expectedSettings, settings(wolf));
        }
        var empty = player.getItemInHand(MAIN_HAND).copy();
        helper.assertTrue(empty.is(SWItems.getPetCarrier()) && empty.getCount() == 1, "Carrier lost after release");
        for (int i = 0; i < 2; i++) {
            player.getItemInHand(MAIN_HAND).getItem().useOn(new UseOnContext(player, MAIN_HAND, hit));
            check(helper, "animals after empty carrier use", List.of(released),
                    helper.getLevel().getEntitiesOfClass(Animal.class, new AABB(pos).inflate(1)));
            helper.assertTrue(ItemStack.matches(empty, player.getItemInHand(MAIN_HAND)), "Empty carrier changed");
        }
        released.discard();
    }

    private static void customize(Animal pet) {
        if (pet.get(WOLF_VARIANT) != null) {
            pet.setComponent(WOLF_COLLAR, DyeColor.BLUE);
        }
        if (pet instanceof SophisticatedWolf wolf) {
            wolf.updateFood(false, true, false, true, false, true);
            wolf.updateTargets(true, false, true, false, true, false);
            wolf.updateCommands(false, true);
        }
        if (pet.get(CAT_VARIANT) != null) {
            pet.setComponent(CAT_COLLAR, DyeColor.BLUE);
        }
    }

    private static List<Boolean> settings(SophisticatedWolf wolf) {
        return List.of(wolf.eatRottenMeatAndBones(), wolf.eatRawMeat(), wolf.eatRawFish(),
                wolf.eatSpecialFish(), wolf.eatCookedMeat(), wolf.eatCookedFish(),
                wolf.attackSkeletons(), wolf.attackZombies(), wolf.attackSpiders(),
                wolf.attackSlimes(), wolf.attackNether(), wolf.attackRaider(),
                wolf.followOwner(), wolf.guardZone());
    }

    private static void check(GameTestHelper helper, String property, Object expected, Object actual) {
        helper.assertTrue(Objects.equals(expected, actual), property + ": expected " + expected + ", got " + actual);
    }

}
