package sophisticated_wolves.gametest;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.gametest.GameTestHooks;
import net.neoforged.neoforge.registries.RegisterEvent;
import sophisticated_wolves.api.ModInfo;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Sophisticated Wolves
 *
 * @author NightKosh
 * @license Lesser GNU Public License v3 (http://www.gnu.org/licenses/lgpl.html)
 */
@EventBusSubscriber(modid = ModInfo.ID)
public class SWGameTests {

    private static final Map<String, Map<Identifier, Consumer<GameTestHelper>>> GROUPS = new LinkedHashMap<>();
    private static final Map<Identifier, Identifier> STRUCTURES = new LinkedHashMap<>();

    @SubscribeEvent
    public static void registerFunctions(RegisterEvent event) {
        if (GameTestHooks.isGametestEnabled()) {
            event.register(Registries.TEST_FUNCTION, registry -> {
                CraftingRecipesTests.register();
                PetCarrierTests.register();
                CompatibilityTests.register();
                ZoologistTests.register();
                ItemInteractionTests.register();
                VillageHouseTests.register();
                GROUPS.values().forEach(tests -> tests.forEach(registry::register));
            });
        }
    }

    static void add(String group, String name, Consumer<GameTestHelper> test) {
        add(group, name, Identifier.withDefaultNamespace("empty"), test);
    }

    static void add(String group, String name, Identifier structure, Consumer<GameTestHelper> test) {
        var id = Identifier.fromNamespaceAndPath(ModInfo.ID, name);
        var tests = GROUPS.computeIfAbsent(group, key -> new LinkedHashMap<>());
        if (STRUCTURES.putIfAbsent(id, structure) != null) {
            throw new IllegalStateException("Duplicate game test " + id);
        }
        tests.put(id, test);
    }

    @SubscribeEvent
    public static void registerTests(RegisterGameTestsEvent event) {
        GROUPS.forEach((group, tests) -> {
            var environment = event.registerEnvironment(Identifier.fromNamespaceAndPath(ModInfo.ID, group));

            for (var id : tests.keySet()) {
                var data = new TestData<>(environment, STRUCTURES.get(id), 20, 0, true);
                event.registerTest(id, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id), data));
            }
        });
    }
}
