package sophisticated_wolves.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import sophisticated_wolves.api.ModInfo;
import sophisticated_wolves.block_entity.BlockEntityKennel;
import sophisticated_wolves.core.SWBlocks;
import sophisticated_wolves.core.SWVillagers;

import java.util.Collections;
import java.util.List;

/**
 * Sophisticated Wolves
 *
 * @author NightKosh
 * @license Lesser GNU Public License v3 (http://www.gnu.org/licenses/lgpl.html)
 */
public class VillageHouseTests {

    static void register() {
        for (String village : List.of("plains", "savanna", "desert", "taiga", "snowy")) {
            var house = Identifier.fromNamespaceAndPath(ModInfo.ID, "village/" + village + "/houses/dogs_house");
            SWGameTests.add("villages", "zoologist_house_" + village, house,
                    helper -> generate(helper, village, house));
        }
    }

    private static void generate(GameTestHelper helper, String village, Identifier house) {
        var level = helper.getLevel();
        var manager = level.getServer().getStructureTemplateManager();
        var pools = level.registryAccess().lookupOrThrow(Registries.TEMPLATE_POOL);
        var housesId = Identifier.withDefaultNamespace("village/" + village + "/houses");
        var streetsId = Identifier.withDefaultNamespace("village/" + village + "/streets");
        var houses = pools.get(housesId).orElseThrow().value();
        var streets = pools.get(streetsId).orElseThrow().value();
        var entries = houses.getTemplates().stream()
                .filter(entry -> entry.getFirst() instanceof SinglePoolElement piece
                        && house.equals(piece.getTemplateLocation())).toList();
        helper.assertTrue(entries.size() == 1, "Expected one entry for " + house + ", got " + entries.size());
        var entry = entries.getFirst();
        var piece = entry.getFirst();
        var random = RandomSource.create(42L);
        helper.assertTrue(entry.getSecond() == 2 && Collections.frequency(houses.getShuffledTemplates(random), piece) == 2,
                "Incorrect generation weight for " + house);
        helper.assertTrue(piece.getProjection() == StructureTemplatePool.Projection.RIGID, "Non-rigid house " + house);

        var template = manager.get(house).orElseThrow();
        var origin = helper.absolutePos(BlockPos.ZERO);
        var rotation = helper.getTestRotation();
        var entrances = piece.getShuffledJigsawBlocks(manager, origin, rotation, random).stream()
                .filter(joint -> streetsId.equals(joint.pool().identifier())
                        && Identifier.withDefaultNamespace("building_entrance").equals(joint.name())).toList();
        helper.assertTrue(entrances.size() == 1, "Expected one street entrance for " + house);
        var entrance = entrances.getFirst();
        helper.assertTrue(canConnect(manager, streets, housesId, entrance, random), "No matching street for " + house);
        checkVillageLayout(helper, village, house);

        var kennels = template.filterBlocks(origin, new StructurePlaceSettings().setRotation(rotation), SWBlocks.getKennel());
        helper.assertTrue(kennels.size() == 2, "Expected two kennels in " + house);
        // GameTest preloads the template to reserve its bounds. Clear it before testing pool placement.
        var bounds = piece.getBoundingBox(manager, origin, rotation);
        BlockPos.betweenClosedStream(bounds).forEach(pos ->
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS));
        boolean placed = piece.place(manager, level, level.structureManager(), level.getChunkSource().getGenerator(),
                origin, origin, rotation, bounds, random, LiquidSettings.APPLY_WATERLOGGING, false);
        helper.assertTrue(placed, "Failed to place " + house);
        helper.assertTrue(level.getBlockState(entrance.pos()).isAir(), "Blocked entrance in " + house);
        for (var kennel : kennels) {
            var state = level.getBlockState(kennel.pos());
            helper.assertTrue(state.is(SWBlocks.getKennel()) && level.getBlockEntity(kennel.pos()) instanceof BlockEntityKennel,
                    "Missing kennel at " + kennel.pos());
            helper.assertTrue(SWVillagers.KENNEL_BLOCK_POI.get().is(state), "Invalid job site at " + kennel.pos());
        }
        helper.succeed();
    }

    private static void checkVillageLayout(GameTestHelper helper, String village, Identifier house) {
        var level = helper.getLevel();
        var key = ResourceKey.create(Registries.STRUCTURE, Identifier.withDefaultNamespace("village_" + village));
        var structure = level.registryAccess().getOrThrow(key);
        var generator = level.getChunkSource().getGenerator();
        var state = level.getChunkSource().randomState();
        var climate = state.createClimateSampler(SamplerContext.EMPTY_UNCACHED);
        // Force the village type on the flat test map, but let Minecraft assemble the full layout.
        // The house is optional, so try a bounded, reproducible sequence of layout seeds.
        for (long seed = 0; seed < 64; seed++) {
            var start = structure.value().generate(structure, level.dimension(), level.registryAccess(),
                    generator, generator.getBiomeSource(), climate, state, level.getStructureTemplateManager(),
                    seed, ChunkPos.ZERO, level, biome -> true);
            if (start == null) continue;
            for (var part : start.getPieces()) {
                if (part instanceof PoolElementStructurePiece poolPiece
                        && poolPiece.getElement() instanceof SinglePoolElement element
                        && house.equals(element.getTemplateLocation())) {
                    return;
                }
            }
        }
        helper.fail("No generated village contained " + house + " for layout seeds 0..63");
    }

    private static boolean canConnect(StructureTemplateManager manager, StructureTemplatePool streets,
                                      Identifier houses, StructureTemplate.JigsawBlockInfo entrance, RandomSource random) {
        for (var street : streets.getTemplates()) {
            for (var rotation : Rotation.values()) {
                var connectors = street.getFirst().getShuffledJigsawBlocks(manager, BlockPos.ZERO, rotation, random);
                for (var connector : connectors) {
                    if (houses.equals(connector.pool().identifier()) && JigsawBlock.canAttach(connector, entrance)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

}
