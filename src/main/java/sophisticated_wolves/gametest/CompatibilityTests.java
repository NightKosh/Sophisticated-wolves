package sophisticated_wolves.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import sophisticated_wolves.api.ModInfo;
import sophisticated_wolves.block.BlockDogBowl;
import sophisticated_wolves.block_entity.BlockEntityDogBowl;
import sophisticated_wolves.core.*;

import java.util.List;

import static net.minecraft.core.component.DataComponents.BLOCK_STATE;
import static net.minecraft.core.component.DataComponents.CUSTOM_DATA;

/**
 * Sophisticated Wolves
 *
 * @author NightKosh
 * @license Lesser GNU Public License v3 (http://www.gnu.org/licenses/lgpl.html)
 */
public class CompatibilityTests {

    static void register() {
        SWGameTests.add("compatibility", "registry_ids", CompatibilityTests::registries);
        SWGameTests.add("compatibility", "wolf_attributes", CompatibilityTests::attributes);
        SWGameTests.add("compatibility", "recipe_loading", CompatibilityTests::recipes);
        SWGameTests.add("compatibility", "dog_bowl_loot", helper -> loot(helper, SWBlocks.getDogBowl()));
        SWGameTests.add("compatibility", "kennel_loot", helper -> loot(helper, SWBlocks.getKennel()));
    }

    static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(ModInfo.ID, path);
    }

    private static <T> void entry(GameTestHelper helper, Registry<T> registry, String name, T value) {
        helper.assertTrue(id(name).equals(registry.getKey(value)), "Missing or renamed " + registry.key() + " / " + name);
    }

    private static void registries(GameTestHelper helper) {
        entry(helper, BuiltInRegistries.ITEM, "dog_tag", SWItems.getDogTag());
        entry(helper, BuiltInRegistries.ITEM, "dog_treat", SWItems.getDogTreat());
        entry(helper, BuiltInRegistries.ITEM, "pet_carrier", SWItems.getPetCarrier());
        entry(helper, BuiltInRegistries.ITEM, "whistle", SWItems.getWhistle());
        entry(helper, BuiltInRegistries.ITEM, "dog_bowl", SWBlocks.getDogBowl().asItem());
        entry(helper, BuiltInRegistries.ITEM, "kennel", SWBlocks.getKennel().asItem());
        entry(helper, BuiltInRegistries.BLOCK, "dog_bowl", SWBlocks.getDogBowl());
        entry(helper, BuiltInRegistries.BLOCK, "kennel", SWBlocks.getKennel());
        entry(helper, BuiltInRegistries.BLOCK_ENTITY_TYPE, "dog_bowl_entity", SWBlockEntities.DOG_BOWL.get());
        entry(helper, BuiltInRegistries.BLOCK_ENTITY_TYPE, "kennel_entity", SWBlockEntities.KENNEL.get());
        entry(helper, BuiltInRegistries.ENTITY_TYPE, "sophisticated_wolf", SWEntities.getSophisticatedWolfType());
        entry(helper, BuiltInRegistries.MENU, "dog_bowl", SWMenu.DOG_BOWL.get());
        entry(helper, BuiltInRegistries.VILLAGER_PROFESSION, "zoologist", SWVillagers.ZOOLOGIST.get());
        entry(helper, BuiltInRegistries.POINT_OF_INTEREST_TYPE, "kennel_poi", SWVillagers.KENNEL_BLOCK_POI.get());
        helper.succeed();
    }

    private static void attributes(GameTestHelper helper) {
        var type = SWEntities.getSophisticatedWolfType();
        var attributes = DefaultAttributes.getSupplier(type);
        helper.assertTrue(attributes != null, "Missing wolf attribute supplier");
        var wolf = helper.spawn(type, BlockPos.ZERO);
        for (var key : List.of(Attributes.MAX_HEALTH, Attributes.MOVEMENT_SPEED, Attributes.ATTACK_DAMAGE)) {
            helper.assertTrue(attributes.hasAttribute(key) && wolf.getAttribute(key) != null
                    && wolf.getAttributeValue(key) > 0, "Missing or invalid wolf attribute " + key);
        }
        helper.succeed();
    }

    private static void recipes(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var files = server.getResourceManager().listResources("recipe",
                key -> key.getNamespace().equals(ModInfo.ID) && key.getPath().endsWith(".json"));
        helper.assertTrue(files.size() >= 16, "Missing recipe resources: " + files.size());
        for (var file : files.keySet()) {
            var path = file.getPath();
            var recipe = id(path.substring("recipe/".length(), path.length() - ".json".length()));
            helper.assertTrue(server.getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE, recipe)).isPresent(),
                    "Recipe failed to load: " + file);
        }
        helper.succeed();
    }

    private static void loot(GameTestHelper helper, Block block) {
        helper.setBlock(BlockPos.ZERO, block);
        var bowl = helper.getBlockEntity(BlockPos.ZERO, BlockEntityDogBowl.class);
        bowl.setFoodAmount(63);
        var state = bowl.getBlockState();
        var drops = Block.getDrops(state, helper.getLevel(), bowl.getBlockPos(), bowl, null, ItemStack.EMPTY);
        helper.assertTrue(drops.size() == 1 && drops.getFirst().is(block.asItem()) && drops.getFirst().getCount() == 1,
                "Unexpected loot from " + block + ": " + drops);
        var data = drops.getFirst().get(CUSTOM_DATA);
        helper.assertTrue(data != null && data.copyTag().getIntOr("FoodAmount", -1) == 63, "Food amount lost in loot");
        var properties = drops.getFirst().get(BLOCK_STATE);
        helper.assertTrue(properties != null && state.getValue(BlockDogBowl.FOOD_LEVEL).equals(properties.get(BlockDogBowl.FOOD_LEVEL)),
                "Food level lost in loot");
        helper.setBlock(BlockPos.ZERO, Blocks.AIR);
        helper.setBlock(BlockPos.ZERO, block);
        block.setPlacedBy(helper.getLevel(), helper.absolutePos(BlockPos.ZERO), block.defaultBlockState(),
                helper.makeMockPlayer(GameType.SURVIVAL), drops.getFirst());
        var restored = helper.getBlockEntity(BlockPos.ZERO, BlockEntityDogBowl.class);
        helper.assertTrue(restored.getFoodAmount() == 63, "Food amount lost after placement");
        helper.succeed();
    }
    
}
