package sophisticated_wolves.gametest;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.animal.wolf.WolfVariants;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import sophisticated_wolves.api.ModInfo;
import sophisticated_wolves.core.SWConfiguration;
import sophisticated_wolves.core.SWEntities;
import sophisticated_wolves.core.SWItems;
import sophisticated_wolves.entity.SophisticatedWolf;
import sophisticated_wolves.packets.PetNameMessageToServer;

import java.util.List;
import java.util.function.Consumer;

import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

/**
 * Sophisticated Wolves
 *
 * @author NightKosh
 * @license Lesser GNU Public License v3 (http://www.gnu.org/licenses/lgpl.html)
 */
public class ItemInteractionTests {

    static void register() {
        add("tag_owner", helper -> tag(helper, GameType.SURVIVAL));
        add("tag_creative", helper -> tag(helper, GameType.CREATIVE));
        add("tag_other_pets", ItemInteractionTests::otherPets);
        add("tag_foreign", helper -> rejectedTag(helper, true));
        add("tag_wild", helper -> rejectedTag(helper, false));
        add("treat_owner", helper -> upgrade(helper, GameType.SURVIVAL, false));
        add("treat_puppy", helper -> upgrade(helper, GameType.SURVIVAL, true));
        add("treat_creative", helper -> upgrade(helper, GameType.CREATIVE, false));
        add("treat_foreign", helper -> rejectedTreat(helper, true));
        add("treat_wild", helper -> rejectedTreat(helper, false));
        add("treat_breeding", ItemInteractionTests::breeding);
        add("two_players_one_wolf", ItemInteractionTests::twoPlayers);
        var arena = Identifier.fromNamespaceAndPath(ModInfo.ID, "gametest/whistle");
        SWGameTests.add("interactions", "whistle_short", arena, helper -> whistle(helper, false, false));
        SWGameTests.add("interactions", "whistle_long", arena, helper -> whistle(helper, true, false));
        SWGameTests.add("interactions", "whistle_unsafe", arena, helper -> whistle(helper, true, true));
    }

    private static void add(String name, Consumer<GameTestHelper> test) {
        SWGameTests.add("interactions", name, helper -> {
            test.accept(helper);
            helper.succeed();
        });
    }

    private static <T extends TamableAnimal> T tame(T pet, Player player) {
        pet.setOwner(player);
        pet.setTame(true, true);
        return pet;
    }

    private static void tag(GameTestHelper helper, GameType mode) {
        var player = helper.makeMockPlayer(mode);
        mode.updatePlayerAbilities(player.getAbilities());
        var pet = tame(helper.spawn(SWEntities.getSophisticatedWolfType(), BlockPos.ZERO), player);
        pet.setCustomName(Component.literal("Old"));
        player.setItemInHand(MAIN_HAND, new ItemStack(SWItems.getDogTag(), 3));
        player.interactOn(pet, MAIN_HAND, Vec3.ZERO);
        helper.assertTrue(player.getMainHandItem().getCount() == (mode == GameType.CREATIVE ? 3 : 2), "Wrong tag cost");
        var buffer = Unpooled.buffer();
        try {
            PetNameMessageToServer.STREAM_CODEC.encode(buffer, new PetNameMessageToServer(pet.getId(), "Луна 🐾"));
            PetNameMessageToServer.STREAM_CODEC.decode(buffer).applyTo(player);
        } finally {
            buffer.release();
        }
        helper.assertTrue(Component.literal("Луна 🐾").equals(pet.getCustomName()), "Rename failed");
    }

    private static void otherPets(GameTestHelper helper) {
        var owner = helper.makeMockPlayer(GameType.SURVIVAL);
        for (var type : List.of(EntityTypes.WOLF, EntityTypes.CAT, EntityTypes.PARROT)) {
            var pet = tame(helper.spawn(type, BlockPos.ZERO), owner);
            owner.setItemInHand(OFF_HAND, new ItemStack(SWItems.getDogTag(), 2));
            owner.interactOn(pet, OFF_HAND, Vec3.ZERO);
            boolean enabled = SWConfiguration.NAME_TAG_FOR_ANY_PETS.get();
            helper.assertTrue(owner.getOffhandItem().getCount() == (enabled ? 1 : 2), "Wrong tag cost for " + type);
            new PetNameMessageToServer(pet.getId(), "Max").applyTo(owner);
            helper.assertTrue(enabled ? "Max".equals(pet.getName().getString()) : !pet.hasCustomName(), "Tag setting ignored");
            pet.discard();
        }
    }

    private static void rejectedTag(GameTestHelper helper, boolean owned) {
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        var pet = helper.spawn(SWEntities.getSophisticatedWolfType(), BlockPos.ZERO);
        if (owned) tame(pet, helper.makeMockPlayer(GameType.SURVIVAL));
        pet.setCustomName(Component.literal("Max"));
        player.setItemInHand(MAIN_HAND, new ItemStack(SWItems.getDogTag(), 2));
        player.interactOn(pet, MAIN_HAND, Vec3.ZERO);
        helper.assertTrue(player.getMainHandItem().getCount() == 2, "Rejected tag consumed");
        new PetNameMessageToServer(pet.getId(), "Rex").applyTo(player);
        helper.assertTrue("Max".equals(pet.getName().getString()), "Unauthorized rename");
    }

    private static void upgrade(GameTestHelper helper, GameType mode, boolean puppy) {
        var owner = helper.makeMockPlayer(mode);
        mode.updatePlayerAbilities(owner.getAbilities());
        var pet = tame(helper.spawn(EntityTypes.WOLF, BlockPos.ZERO), owner);
        pet.setCustomName(Component.literal("Max"));
        pet.setCollarColor(DyeColor.BLUE);
        pet.setVariant(helper.getLevel().registryAccess().getOrThrow(WolfVariants.SNOWY));
        pet.setAge(puppy ? -1234 : 0);
        pet.setAgeLocked(puppy);
        pet.setOrderedToSit(true);
        pet.setHealth(1);
        var armor = puppy ? ItemStack.EMPTY : new ItemStack(Items.WOLF_ARMOR);
        if (!puppy) armor.setDamageValue(7);
        pet.setItemSlot(EquipmentSlot.BODY, armor.copy());
        owner.setItemInHand(MAIN_HAND, new ItemStack(SWItems.getDogTreat(), 3));
        owner.interactOn(pet, MAIN_HAND, Vec3.ZERO);
        var wolves = helper.getLevel().getEntitiesOfClass(Wolf.class, new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(1));
        helper.assertTrue(pet.isRemoved() && wolves.size() == 1 && wolves.getFirst() instanceof SophisticatedWolf,
                "Expected one upgraded wolf");
        var wolf = wolves.getFirst();
        helper.assertTrue(owner.getMainHandItem().getCount() == (mode == GameType.CREATIVE ? 3 : 2), "Wrong treat cost");
        helper.assertTrue(wolf.isTame() && wolf.isOwnedBy(owner) && wolf.getHealth() == 1, "Owner or health lost");
        helper.assertTrue("Max".equals(wolf.getName().getString()) && wolf.getCollarColor() == DyeColor.BLUE
                && wolf.getVariant().is(WolfVariants.SNOWY), "Wolf appearance changed");
        helper.assertTrue(wolf.getAge() == (puppy ? -1234 : 0), "Age changed");
        helper.assertTrue(wolf.isAgeLocked() == puppy, "Age lock changed");
        helper.assertTrue(ItemStack.matches(armor, wolf.getItemBySlot(EquipmentSlot.BODY)), "Armor lost");
        helper.assertTrue(wolf.isOrderedToSit(), "Sit order lost");
    }

    private static void rejectedTreat(GameTestHelper helper, boolean owned) {
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        var pet = helper.spawn(EntityTypes.WOLF, BlockPos.ZERO);
        var owner = helper.makeMockPlayer(GameType.SURVIVAL);
        if (owned) tame(pet, owner);
        player.setItemInHand(MAIN_HAND, new ItemStack(SWItems.getDogTreat(), 2));
        player.interactOn(pet, MAIN_HAND, Vec3.ZERO);
        helper.assertTrue(pet.isAlive() && !pet.isRemoved() && pet.isTame() == owned
                && (!owned || pet.isOwnedBy(owner)), "Unexpected upgrade or change of owner");
        helper.assertTrue(player.getMainHandItem().getCount() == 2, "Rejected treat consumed");
    }

    private static void twoPlayers(GameTestHelper helper) {
        var owner = helper.makeMockPlayer(GameType.SURVIVAL);
        var visitor = helper.makeMockPlayer(GameType.SURVIVAL);
        var wolf = tame(helper.spawn(SWEntities.getSophisticatedWolfType(), BlockPos.ZERO), owner);
        owner.setItemInHand(MAIN_HAND, new ItemStack(SWItems.getDogTag()));
        visitor.setItemInHand(MAIN_HAND, new ItemStack(SWItems.getDogTag()));
        owner.interactOn(wolf, MAIN_HAND, Vec3.ZERO);
        visitor.interactOn(wolf, MAIN_HAND, Vec3.ZERO);
        new PetNameMessageToServer(wolf.getId(), "Max").applyTo(owner);
        new PetNameMessageToServer(wolf.getId(), "Rex").applyTo(visitor);
        helper.assertTrue(owner.getMainHandItem().isEmpty() && visitor.getMainHandItem().is(SWItems.getDogTag()),
                "Only the owner should spend a tag");
        helper.assertTrue(wolf.isOwnedBy(owner) && "Max".equals(wolf.getName().getString()), "Visitor overwrote name");
        visitor.setItemInHand(MAIN_HAND, new ItemStack(SWItems.getPetCarrier()));
        visitor.interactOn(wolf, MAIN_HAND, Vec3.ZERO);
        helper.assertTrue(!wolf.isRemoved(), "Visitor captured the wolf");
        owner.setItemInHand(MAIN_HAND, new ItemStack(SWItems.getPetCarrier()));
        owner.interactOn(wolf, MAIN_HAND, Vec3.ZERO);
        helper.assertTrue(wolf.isRemoved(), "Owner could not capture the wolf");
    }

    private static void breeding(GameTestHelper helper) {
        var owner = helper.makeMockPlayer(GameType.SURVIVAL);
        var wolf = tame(helper.spawn(SWEntities.getSophisticatedWolfType(), BlockPos.ZERO), owner);
        owner.setItemInHand(MAIN_HAND, new ItemStack(SWItems.getDogTreat(), 2));
        owner.interactOn(wolf, MAIN_HAND, Vec3.ZERO);
        helper.assertTrue(!wolf.isRemoved() && wolf.isInLove(), "Expected breeding mode without replacement");
        helper.assertTrue(owner.getMainHandItem().getCount() == 1, "Wrong breeding cost");
    }

    // The test structure has a 43 x 5 floor, with space for a wolf beyond the 35-block range.
    private static void whistle(GameTestHelper helper, boolean shift, boolean unsafe) {
        var owner = helper.makeMockPlayer(GameType.SURVIVAL);
        var center = new BlockPos(2, 1, 2);
        owner.setPos(Vec3.atBottomCenterOf(helper.absolutePos(center)));
        owner.setShiftKeyDown(shift);
        owner.setItemInHand(MAIN_HAND, new ItemStack(SWItems.getWhistle()));
        var first = tame(helper.spawn(EntityTypes.WOLF, 9, 1, 2), owner);
        var second = tame(helper.spawn(SWEntities.getSophisticatedWolfType(), 11, 1, 2), owner);
        var sitting = tame(helper.spawn(EntityTypes.WOLF, 13, 1, 2), owner);
        sitting.setOrderedToSit(true);
        sitting.setInSittingPose(true);
        var guard = tame(helper.spawn(SWEntities.getSophisticatedWolfType(), 15, 1, 2), owner);
        guard.updateCommands(false, true);
        var other = tame(helper.spawn(EntityTypes.WOLF, 17, 1, 2), helper.makeMockPlayer(GameType.SURVIVAL));
        var wild = helper.spawn(EntityTypes.WOLF, 19, 1, 2);
        var distant = tame(helper.spawn(EntityTypes.WOLF, 41, 1, 2), owner);
        if (unsafe) {
            for (int x = 0; x < 5; x++) {
                for (int z = 0; z < 5; z++) helper.setBlock(x, 0, z, Blocks.MAGMA_BLOCK);
            }
        }
        var pack = List.of(first, second, sitting, guard, other, wild, distant);
        var before = pack.stream().map(Wolf::position).toList();
        SWItems.getWhistle().use(helper.getLevel(), owner, MAIN_HAND);
        for (int i = 0; i < pack.size(); i++) {
            var wolf = pack.get(i);
            boolean called = !unsafe && (wolf == first || wolf == second || wolf == sitting && shift);
            helper.assertTrue(called ? wolf.distanceToSqr(owner) <= 8 : before.get(i).equals(wolf.position()),
                    "Incorrect whistle response from wolf " + i);
        }
        helper.assertTrue(owner.getMainHandItem().is(SWItems.getWhistle()), "Whistle consumed");
        helper.succeed();
    }
    
}
