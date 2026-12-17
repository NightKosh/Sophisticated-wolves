package sophisticated_wolves.item.pet_carrier;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.armadillo.Armadillo;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import sophisticated_wolves.api.pet_carrier.PetCarrier;

/**
 * Sophisticated Wolves
 *
 * @author NightKosh
 * @license Lesser GNU Public License v3 (http://www.gnu.org/licenses/lgpl.html)
 */
public class ArmadilloPetCarrier extends PetCarrier<Armadillo> {

    @Override
    public Class<Armadillo> getPetClass() {
        return Armadillo.class;
    }

    @Override
    public String getPetNameLocalizationKey() {
        return "entity.minecraft.armadillo";
    }

    @Override
    public void readPetData(Armadillo pet, CompoundTag tag) {
        pet.readAdditionalSaveData(TagValueInput.create(
                ProblemReporter.DISCARDING,
                pet.level().registryAccess(),
                tag));
    }

    @Override
    public CompoundTag addPetData(Armadillo pet) {
        var output = TagValueOutput.createWithContext(
                ProblemReporter.DISCARDING,
                pet.level().registryAccess());
        pet.addAdditionalSaveData(output);
        return output.buildResult();
    }

    @Override
    public EntityType<Armadillo> getEntityType() {
        return EntityTypes.ARMADILLO;
    }

}
