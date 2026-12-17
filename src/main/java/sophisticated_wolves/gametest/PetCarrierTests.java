package sophisticated_wolves.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.chicken.ChickenVariants;
import net.minecraft.world.entity.animal.feline.CatVariants;
import net.minecraft.world.entity.animal.fox.Fox;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.entity.animal.wolf.WolfVariants;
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
import java.util.function.Supplier;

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
        test("wolf", () -> EntityTypes.WOLF);
        test("sophisticated_wolf", SWEntities::getSophisticatedWolfType);
        test("cat", () -> EntityTypes.CAT);
        test("chicken", () -> EntityTypes.CHICKEN);
        test("rabbit", () -> EntityTypes.RABBIT);
        test("ocelot", () -> EntityTypes.OCELOT);
        test("fox", () -> EntityTypes.FOX);
        test("armadillo", () -> EntityTypes.ARMADILLO);
        SWGameTests.add("pet_carrier", "carrier_parrot", helper -> roundTrip(helper, EntityTypes.PARROT, 0));
    }

    private static void test(String name, Supplier<EntityType<? extends Animal>> type) {
        SWGameTests.add("pet_carrier", "carrier_" + name, helper -> roundTrip(helper, type.get(), 0));
        SWGameTests.add("pet_carrier", "carrier_baby_" + name, helper -> roundTrip(helper, type.get(), -1234));
    }

    private static void roundTrip(GameTestHelper helper, EntityType<? extends Animal> type, int age) {
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        var pet = helper.spawn(type, BlockPos.ZERO);
        if (pet instanceof TamableAnimal tame) {
            tame.setOwner(player);
            tame.setTame(true, true);
            tame.setOrderedToSit(true);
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
        helper.succeed();
    }

    private static void customize(Animal pet) {
        var registry = pet.level().registryAccess();
        if (pet.get(WOLF_VARIANT) != null) {
            pet.setComponent(WOLF_VARIANT, registry.getOrThrow(WolfVariants.SNOWY));
            pet.setComponent(WOLF_COLLAR, DyeColor.BLUE);
        }
        if (pet instanceof SophisticatedWolf wolf) {
            wolf.updateFood(false, true, false, true, false, true);
            wolf.updateTargets(true, false, true, false, true, false);
            wolf.updateCommands(false, true);
        }
        if (pet.get(CAT_VARIANT) != null) {
            pet.setComponent(CAT_VARIANT, registry.getOrThrow(CatVariants.JELLIE));
            pet.setComponent(CAT_COLLAR, DyeColor.BLUE);
        }
        if (pet.get(CHICKEN_VARIANT) != null) {
            pet.setComponent(CHICKEN_VARIANT, registry.getOrThrow(ChickenVariants.COLD));
        }
        if (pet instanceof Fox) pet.setComponent(FOX_VARIANT, Fox.Variant.SNOW);
        if (pet instanceof Rabbit) pet.setComponent(RABBIT_VARIANT, Rabbit.Variant.GOLD);
        if (pet instanceof Parrot) pet.setComponent(PARROT_VARIANT, Parrot.Variant.GRAY);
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
