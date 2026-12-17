package sophisticated_wolves.entity.ai;

import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtTargetGoal;

/**
 * Sophisticated Wolves
 *
 * @author metroidfood
 * @license Lesser GNU Public License v3 (http://www.gnu.org/licenses/lgpl.html)
 */
public class SWOwnerHurtTargetGoal extends OwnerHurtTargetGoal {

    private final TamableAnimal animal;
    private static final int ASSIST_WINDOW_TICKS = 40;

    public SWOwnerHurtTargetGoal(TamableAnimal animal) {
        super(animal);
        this.animal = animal;
    }

    /**
     * Returns whether the Goal should begin execution.
     */
    @Override
    public boolean canUse() {
        if (!super.canUse()) {
            return false;
        }
        var owner = animal.getOwner();
        var target = owner.getLastHurtMob();
        return target != null && target.getLastHurtByMob() == owner
                && owner.tickCount - owner.getLastHurtMobTimestamp() <= ASSIST_WINDOW_TICKS
                && target.tickCount - target.getLastHurtByMobTimestamp() <= ASSIST_WINDOW_TICKS;
    }
}
