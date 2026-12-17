package sophisticated_wolves.gametest;

import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ItemLike;
import sophisticated_wolves.api.ModInfo;
import sophisticated_wolves.core.SWBlocks;
import sophisticated_wolves.core.SWItems;

import java.util.Arrays;
import java.util.function.Supplier;

import static net.minecraft.world.item.Items.*;

/**
 * Sophisticated Wolves
 *
 * @author NightKosh
 * @license Lesser GNU Public License v3 (http://www.gnu.org/licenses/lgpl.html)
 */
public class CraftingRecipesTests {

    static void register() {
        recipe("dog_bowl", SWBlocks::getDogBowl, 1, () -> grid(2, BOWL, BRICK));
        recipe("kennel", SWBlocks::getKennel, 1, () -> grid(3,
                BRICK, BRICK, BRICK,
                OAK_PLANKS, WOOL.red(), SPRUCE_PLANKS,
                BIRCH_PLANKS, SWBlocks.getDogBowl(), OAK_PLANKS));
        recipe("pet_carrier", SWItems::getPetCarrier, 1, () -> grid(2,
                IRON_INGOT, SMOOTH_STONE_SLAB,
                IRON_BARS, WOOL.white()));
        recipe("whistle", SWItems::getWhistle, 1, () -> grid(2,
                IRON_INGOT, GOLD_INGOT,
                DYE.orange(), IRON_INGOT));
        recipe("dog_tag", SWItems::getDogTag, 5, () -> grid(2, LEATHER, STRING));
        recipe("dog_tag_rabbit", SWItems::getDogTag, 1, () -> grid(2, RABBIT_HIDE, STRING));

        treats("beef", BEEF, COOKED_BEEF);
        treats("chicken", CHICKEN, COOKED_CHICKEN);
        treats("mutton", MUTTON, COOKED_MUTTON);
        treats("pork", PORKCHOP, COOKED_PORKCHOP);
        treats("rabbit", RABBIT, COOKED_RABBIT);
    }

    private static void treats(String meat, ItemLike raw, ItemLike cooked) {
        recipe("dog_treat_" + meat, SWItems::getDogTreat, 1, () -> grid(2, raw, WHEAT));
        recipe("dog_treat_" + meat + "_cooked", SWItems::getDogTreat, 2, () -> grid(2, cooked, WHEAT));
    }

    private static CraftingInput grid(int width, ItemLike... items) {
        return CraftingInput.of(width, items.length / width, Arrays.stream(items).map(ItemStack::new).toList());
    }

    private static void recipe(String name, Supplier<ItemLike> output, int count, Supplier<CraftingInput> input) {
        SWGameTests.add("crafting", name, helper -> {
            var level = helper.getLevel();
            var recipes = level.getServer().getRecipeManager();
            var grid = input.get();
            var id = Identifier.fromNamespaceAndPath(ModInfo.ID, name);
            var match = recipes.getRecipeFor(RecipeType.CRAFTING, grid, level);
            helper.assertTrue(match.isPresent(), "No crafting recipe matched " + id);
            var recipe = match.orElseThrow();
            helper.assertTrue(recipe.id().identifier().equals(id), "Expected " + id + ", got " + recipe.id());

            var actual = recipe.value().assemble(grid);
            var expected = new ItemStack(output.get(), count);
            helper.assertTrue(ItemStack.matches(actual, expected), id + ": expected " + expected + ", got " + actual);
            helper.succeed();
        });
    }
    
}
