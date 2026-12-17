package sophisticated_wolves.gui.slot;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import sophisticated_wolves.util.FoodUtils;
import sophisticated_wolves.block.BlockDogBowl;
import sophisticated_wolves.block_entity.BlockEntityDogBowl;

/**
 * Sophisticated Wolves
 *
 * @author NightKosh
 * @license Lesser GNU Public License v3 (http://www.gnu.org/licenses/lgpl.html)
 */
public class SlotDogBowl extends Slot {

    private final BlockEntityDogBowl bowl;

    public SlotDogBowl(BlockEntityDogBowl bowl, int slotNum, int xPos, int yPos) {
        super(new SimpleContainer(1), slotNum, xPos, yPos, Slot.Section.CONTAINER);
        this.bowl = bowl;
    }

    @Override
    public void set(ItemStack stack) {
        if (mayPlace(stack)) {
            bowl.addFood(FoodUtils.getHealPoints(stack) * stack.getCount());
        }
    }

    @Override
    public ItemStack getItem() {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean hasItem() {
        return false;
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return getMaxStackSize(stack) > 0;
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        int points = FoodUtils.getHealPoints(stack);
        int remaining = BlockDogBowl.EnumDogBowl.FULL.getAmountOfFood() - bowl.getFoodAmount();
        if (points <= 0 || remaining <= 0) {
            return 0;
        }
        // The last item may fill a partial serving.
        return Math.min(super.getMaxStackSize(stack), Math.ceilDiv(remaining, points));
    }

}
