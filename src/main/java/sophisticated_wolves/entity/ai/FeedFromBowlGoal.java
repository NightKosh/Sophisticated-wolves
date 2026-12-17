package sophisticated_wolves.entity.ai;

import sophisticated_wolves.block_entity.BlockEntityDogBowl;
import sophisticated_wolves.core.SWConfiguration;
import sophisticated_wolves.entity.SophisticatedWolf;

/**
 * Sophisticated Wolves
 *
 * @author NightKosh
 * @license Lesser GNU Public License v3 (http://www.gnu.org/licenses/lgpl.html)
 */
public class FeedFromBowlGoal extends AFeedGoal<BlockEntityDogBowl> {

    public FeedFromBowlGoal(SophisticatedWolf wolf) {
        super(wolf);
    }

    @Override
    protected boolean findFeedObject() {
        var center = this.pet.chunkPosition();
        if (tryToGetBowl(center.x(), center.z())) {
            return true;
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if ((dx != 0 || dz != 0) && tryToGetBowl(center.x() + dx, center.z() + dz)) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    protected boolean ifFeedObjectAlive() {
        return !this.feedObject.isRemoved() && this.feedObject.getFoodAmount() > 0;
    }

    @Override
    protected double getFeedObjectPosX() {
        return this.feedObject.getBlockPos().getX();
    }

    @Override
    protected double getFeedObjectPosY() {
        return this.feedObject.getBlockPos().getY();
    }

    @Override
    protected double getFeedObjectPosZ() {
        return this.feedObject.getBlockPos().getZ();
    }

    @Override
    protected void moveTo() {
        this.pet.getNavigation().moveTo(
                this.pet.getNavigation().createPath(this.feedObject.getBlockPos(), 0),
                1);
    }

    @Override
    protected void feed() {
        this.pet.heal(1);

        this.feedObject.addFood(-1);
        if (this.feedObject.getFoodAmount() <= 0 ||
                this.pet.getHealth() >= SWConfiguration.WOLVES_HEALTH_TAMED.get()) {
            this.stop();
        }
    }

    private boolean tryToGetBowl(int chunkX, int chunkZ) {
        // Use the current dimension's loaded chunks without keeping block entities alive.
        var chunk = this.pet.level().getChunkSource().getChunkNow(chunkX, chunkZ);
        if (chunk == null) {
            return false;
        }
        for (var entity : chunk.getBlockEntities().values()) {
            if (entity instanceof BlockEntityDogBowl bowl && !bowl.isRemoved() && bowl.getFoodAmount() > 0) {
                var pos = bowl.getBlockPos();
                if (this.pet.guardZone() || this.owner.distanceToSqr(pos.getX(), pos.getY(), pos.getZ())
                        < SophisticatedWolf.DISTANCE_TO_TELEPORT_TO_OWNER_SQR) {
                    this.feedObject = bowl;
                    return true;
                }
            }
        }
        return false;
    }
}
