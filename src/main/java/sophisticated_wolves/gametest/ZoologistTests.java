package sophisticated_wolves.gametest;

import com.google.gson.JsonParser;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import sophisticated_wolves.core.SWBlocks;
import sophisticated_wolves.core.SWItems;
import sophisticated_wolves.core.SWVillagers;
import sophisticated_wolves.entity.SophisticatedWolf;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

import static net.minecraft.core.component.DataComponents.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static sophisticated_wolves.gametest.CompatibilityTests.id;

/**
 * Sophisticated Wolves
 *
 * @author NightKosh
 * @license Lesser GNU Public License v3 (http://www.gnu.org/licenses/lgpl.html)
 */
public class ZoologistTests {

    static void register() {
        SWGameTests.add("compatibility", "zoologist_job", ZoologistTests::job);
        for (int level = 1; level <= 5; level++) {
            int rank = level;
            SWGameTests.add("compatibility", "zoologist_level_" + rank, helper -> trades(helper, rank));
        }
        SWGameTests.add("compatibility", "legacy_carriers_26_3", ZoologistTests::legacy);
        SWGameTests.add("compatibility", "legacy_pet_26_3", ZoologistTests::legacyPet);
    }

    private static void job(GameTestHelper helper) {
        var poi = SWVillagers.KENNEL_BLOCK_POI;
        var profession = SWVillagers.ZOOLOGIST.get();
        helper.assertTrue(poi.is(PoiTypeTags.ACQUIRABLE_JOB_SITE) && profession.heldJobSite().test(poi)
                && profession.acquirableJobSite().test(poi), "Zoologist cannot use the kennel");
        for (var state : SWBlocks.getKennel().getStateDefinition().getPossibleStates()) {
            helper.assertTrue(poi.get().is(state), "Missing kennel job state " + state);
        }
        helper.succeed();
    }

    private static void trades(GameTestHelper helper, int rank) {
        var level = helper.getLevel();
        var key = id("zoologist/level_" + rank);
        var setKey = SWVillagers.ZOOLOGIST.get().getTrades(rank);
        helper.assertTrue(ResourceKey.create(Registries.TRADE_SET, key).equals(setKey), "Wrong trade set " + key);
        var set = level.registryAccess().getOrThrow(setKey).value();
        var tag = TagKey.create(Registries.VILLAGER_TRADE, key);
        var villager = helper.spawn(EntityTypes.VILLAGER, BlockPos.ZERO);
        villager.setVillagerData(villager.getVillagerData().withProfession(SWVillagers.ZOOLOGIST).withLevel(rank));
        int expectedOffers = rank == 5 ? 3 : 2;
        helper.assertTrue(villager.getOffers().size() == expectedOffers, "Unexpected offer count for " + key);
        var context = new LootContext.Builder(new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, villager.position())
                .withParameter(LootContextParams.THIS_ENTITY, villager)
                .withParameter(LootContextParams.ADDITIONAL_COST_COMPONENT_ALLOWED, Unit.INSTANCE)
                .create(LootContextParamSets.VILLAGER_TRADE)).create(set.randomSequence());
        helper.assertTrue(set.calculateNumberOfTrades(context) == expectedOffers, "Changed trade count for " + key);
        var seen = new HashSet<String>();
        for (var trade : set.trades()) {
            var tradeId = trade.unwrapKey().orElseThrow().identifier();
            String path = tradeId.getPath();
            helper.assertTrue(trade.is(tag) && path.startsWith("zoologist/" + rank + "/") && seen.add(path),
                    "Misplaced or duplicate trade " + tradeId);
            var offer = trade.value().getOffer(context);
            helper.assertTrue(offer != null && offer.getBaseCostA().is(Items.EMERALD)
                    && offer.getBaseCostA().getCount() > 0, "Invalid cost " + tradeId);
            var result = offer.getResult();
            String name = path.substring(path.lastIndexOf('/') + 1);
            if (rank == 2) {
                helper.assertTrue(result.is(name.equals("axolotl_bucket") ? Items.AXOLOTL_BUCKET : Items.TADPOLE_BUCKET),
                        "Wrong bucket " + tradeId);
            } else {
                verifyCarrier(helper, name, result);
            }
        }
        var expected = new HashSet<String>();
        if (rank == 2) {
            expected.addAll(Set.of("zoologist/2/axolotl_bucket", "zoologist/2/tadpole_bucket"));
        } else {
            for (var path : samples().keySet()) {
                if (path.startsWith(rank + "/")) {
                    expected.add("zoologist/" + path);
                }
            }
        }
        helper.assertTrue(seen.equals(expected), "Unexpected trades for " + key + ": " + seen);
        helper.succeed();
    }

    // Frozen custom_data from minecraft-26.3 commit c8fc8fe, independent of current trade files.
    private static com.google.gson.JsonObject samples() {
        var stream = ZoologistTests.class.getResourceAsStream("/gametest/sophisticated_wolves/carriers-26.3.json");
        try (var reader = new InputStreamReader(Objects.requireNonNull(stream), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static void legacy(GameTestHelper helper) {
        var samples = samples();
        helper.assertTrue(samples.size() == 38, "Incomplete 26.3 carrier fixtures");
        samples.entrySet().forEach(entry -> verifyCarrier(helper, entry.getKey().split("/")[1],
                legacyStack(entry.getValue().getAsString())));
        helper.succeed();
    }

    private static ItemStack legacyStack(String snbt) {
        var stack = new ItemStack(SWItems.getPetCarrier());
        try {
            stack.set(CUSTOM_DATA, CustomData.of(TagParser.parseCompoundFully(snbt)));
        } catch (CommandSyntaxException e) {
            throw new IllegalArgumentException(snbt, e);
        }
        return stack;
    }

    // Synthetic player pet using the old field names, including non-default wolf settings.
    private static void legacyPet(GameTestHelper helper) {
        var stack = legacyStack("""
                {ClassName:"SophisticatedWolf",CustomName:"Luna",MobData:{variant:"minecraft:snowy",
                 Age:-1200,Health:3.5f,Owner:[I;1,2,3,4],Sitting:1b,RawMeat:0b,CookedFish:1b,
                 AttackSkeletons:0b,AttackZombies:1b,FollowOwner:0b,GuardZone:1b}}
                """);
        var wolf = (SophisticatedWolf) release(helper, stack);
        helper.assertTrue(wolf.get(WOLF_VARIANT).unwrapKey().orElseThrow().identifier().toString().equals("minecraft:snowy"),
                "Legacy wolf variant lost");
        helper.assertTrue("Luna".equals(wolf.getName().getString()) && wolf.getAge() == -1200
                && wolf.getHealth() == 3.5F && wolf.isOrderedToSit(), "Legacy wolf identity or health lost");
        helper.assertTrue(!wolf.eatRawMeat() && wolf.eatCookedFish() && !wolf.attackSkeletons()
                && wolf.attackZombies() && !wolf.followOwner() && wolf.guardZone(), "Legacy settings lost");
        helper.succeed();
    }

    private static void verifyCarrier(GameTestHelper helper, String expected, ItemStack stack) {
        helper.assertTrue(stack.is(SWItems.getPetCarrier()) && stack.getCount() == 1, "Invalid carrier " + expected);
        var pet = release(helper, stack.copy());
        String actual;
        if (pet instanceof SophisticatedWolf) {
            actual = "carrier_wolf_" + pet.get(WOLF_VARIANT).unwrapKey().orElseThrow().identifier().getPath();
        } else if (pet.getType() == EntityTypes.CAT) {
            actual = "carrier_cat_" + pet.get(CAT_VARIANT).unwrapKey().orElseThrow().identifier().getPath();
        } else if (pet.getType() == EntityTypes.CHICKEN) {
            actual = "carrier_chicken_" + pet.get(CHICKEN_VARIANT).unwrapKey().orElseThrow().identifier().getPath();
        } else if (pet.getType() == EntityTypes.FOX) {
            actual = "carrier_fox_" + pet.get(FOX_VARIANT).getSerializedName();
        } else if (pet.getType() == EntityTypes.PARROT) {
            actual = "carrier_parrot_" + pet.get(PARROT_VARIANT).getId();
        } else if (pet.getType() == EntityTypes.RABBIT) {
            actual = "rabbit_" + pet.get(RABBIT_VARIANT).id();
        } else {
            actual = "carrier_" + pet.getType().builtInRegistryHolder().key().identifier().getPath();
        }
        helper.assertTrue(expected.equals(actual), "Expected " + expected + ", got " + actual);
        pet.discard();
    }

    private static Animal release(GameTestHelper helper, ItemStack stack) {
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(MAIN_HAND, stack);
        var pos = helper.absolutePos(BlockPos.ZERO);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        var result = stack.getItem().useOn(new UseOnContext(player, MAIN_HAND, hit));
        var pets = helper.getLevel().getEntitiesOfClass(Animal.class, new AABB(pos).inflate(1));
        helper.assertTrue(result.consumesAction() && pets.size() == 1, "Expected one pet from carrier");
        var pet = pets.getFirst();
        if (pet instanceof TamableAnimal tame) {
            helper.assertTrue(tame.isTame() && tame.isOwnedBy(player), "Pet was not assigned to its buyer");
        }
        return pet;
    }

}
