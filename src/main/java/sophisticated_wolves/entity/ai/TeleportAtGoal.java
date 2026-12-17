package sophisticated_wolves.entity.ai;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import sophisticated_wolves.entity.SophisticatedWolf;
import sophisticated_wolves.util.LevelUtils;

/**
 * Sophisticated Wolves
 *
 * @author NightKosh
 * @license Lesser GNU Public License v3 (http://www.gnu.org/licenses/lgpl.html)
 */
public class TeleportAtGoal extends Goal {

    protected final SophisticatedWolf wolf;
    protected final Level level;

    protected LivingEntity owner;
    protected boolean isActive = false;

    public TeleportAtGoal(SophisticatedWolf wolf) {
        this.wolf = wolf;
        this.owner = wolf.getOwner();
        this.level = wolf.level();
    }

    @Override
    public boolean canUse() {
        return canContinueToUse();
    }

    @Override
    public boolean canContinueToUse() {
        if (this.isActive &&
                this.wolf.isTame()) {
            if (this.owner == null) {
                this.owner = this.wolf.getOwner();
            }

            return this.owner != null && this.customConditions();
        }
        return false;
    }

    protected boolean customConditions() {
        return true;
    }

    @Override
    public void start() {
    }

    @Override
    public void stop() {
        this.setActive(false);
    }

    @Override
    public void tick() {
        LevelUtils.teleportTo(wolf, owner);
    }

    public void setActive(boolean isActive) {
        this.isActive = isActive;
    }

}
