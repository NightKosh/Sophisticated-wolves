package sophisticated_wolves.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.sun.source.tree.*;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreeScanner;
import net.minecraft.gametest.framework.GameTestHelper;
import sophisticated_wolves.api.ModInfo;

import javax.tools.ToolProvider;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;

import static sophisticated_wolves.SophisticatedWolvesMod.LOGGER;

/**
 * Sophisticated Wolves
 *
 * @author NightKosh
 * @license Lesser GNU Public License v3 (http://www.gnu.org/licenses/lgpl.html)
 */
public class LocalizationTests {

    private static final Pattern FORMAT = Pattern.compile("%(?:(\\d+)\\$)?([sd])|%%");
    private final List<String> errors = new ArrayList<>();
    private final Map<String, String> required = new TreeMap<>();

    static void register() {
        SWGameTests.add("localization", "localization_keys", helper -> new LocalizationTests().validate(helper));
    }

    private void validate(GameTestHelper helper) {
        // Gradle launches the server inside runs/gameTestServer. IDE runs can start at the project root.
        var root = Path.of("").toAbsolutePath();
        while (root != null && !Files.isRegularFile(root.resolve("build.gradle"))) root = root.getParent();
        if (root == null) {
            helper.fail("Localization tests need the mod source checkout");
            return;
        }
        try {
            var resources = root.resolve("src/main/resources");
            scanJava(root.resolve("src/main/java"), root.resolve("api/sophisticated-wolves"));
            scanResources(resources);
            validateLocales(resources.resolve("assets").resolve(ModInfo.ID).resolve("lang"));
        } catch (IOException e) {
            helper.fail(e.toString());
            return;
        }
        if (!errors.isEmpty()) {
            errors.forEach(error -> LOGGER.error("Localization: {}", error));
            helper.fail(errors.size() + " localization errors. First: " + errors.getFirst());
            return;
        }
        helper.succeed();
    }

    private void validateLocales(Path lang) throws IOException {
        var english = lang.resolve("en_us.json");
        var reference = read(english);
        if (reference.isEmpty()) {
            errors.add("Empty or invalid en_us.json");
            return;
        }
        required.forEach((key, source) -> {
            if (!reference.containsKey(key)) errors.add("en_us.json: missing " + key + " used by " + source);
        });
        for (String key : reference.keySet()) {
            if (!required.containsKey(key)) errors.add("en_us.json: no matching code or resource for " + key);
        }

        var locales = files(lang, ".json");
        for (var file : locales) {
            if (file.equals(english)) continue;
            var translations = read(file);
            for (var key : reference.keySet()) {
                if (!translations.containsKey(key)) {
                    errors.add(file.getFileName() + ": missing " + key);
                } else if (!translations.get(key).equals(reference.get(key))) {
                    errors.add(file.getFileName() + ": " + key + " expected parameters " + reference.get(key)
                            + ", got " + translations.get(key));
                }
            }
            for (var key : translations.keySet()) {
                if (!reference.containsKey(key)) errors.add(file.getFileName() + ": extra key " + key);
            }
        }
        if (errors.isEmpty()) {
            LOGGER.info("Localization OK: {} locales, {} keys, {} referenced keys",
                    locales.size(), reference.size(), required.size());
        }
    }

    // Reading tokens directly preserves duplicate keys that a JSON map would silently overwrite.
    private Map<String, List<String>> read(Path file) {
        var entries = new TreeMap<String, List<String>>();
        try (var reader = new JsonReader(Files.newBufferedReader(file))) {
            reader.setStrictness(Strictness.STRICT);
            reader.beginObject();
            while (reader.hasNext()) {
                String key = reader.nextName();
                String location = file.getFileName() + ": " + key;
                if (key.isBlank()) errors.add(location + " blank key");
                if (entries.containsKey(key)) errors.add(location + " duplicate key");
                if (reader.peek() != JsonToken.STRING) {
                    errors.add(location + " expected a string");
                    reader.skipValue();
                    entries.put(key, List.of());
                    continue;
                }
                var value = reader.nextString();
                if (value.isBlank()) errors.add(location + " empty translation");
                entries.put(key, parameters(value, location));
            }
            reader.endObject();
            if (reader.peek() != JsonToken.END_DOCUMENT) errors.add(file + ": trailing content");
        } catch (IOException | IllegalStateException e) {
            errors.add(file + ": " + e.getMessage());
        }
        return entries;
    }

    private List<String> parameters(String value, String location) {
        var result = new ArrayList<String>();
        var matcher = FORMAT.matcher(value);
        int next = 1;
        for (int i = value.indexOf('%'); i >= 0; i = value.indexOf('%', matcher.end())) {
            if (!matcher.region(i, value.length()).lookingAt()) {
                errors.add(location + " invalid format at character " + (i + 1));
                break;
            }
            if (matcher.group(2) == null) continue;
            String index = matcher.group(1) == null ? Integer.toString(next++) : matcher.group(1);
            if (index.startsWith("0")) errors.add(location + " invalid parameter " + matcher.group());
            result.add("%" + index + "$" + matcher.group(2));
        }
        Collections.sort(result);
        return result;
    }

    private static List<Path> files(Path directory, String suffix) throws IOException {
        try (var paths = Files.walk(directory)) {
            return paths.filter(path -> path.toString().endsWith(suffix)).sorted().toList();
        }
    }

    private void scanResources(Path resources) throws IOException {
        var assets = resources.resolve("assets").resolve(ModInfo.ID);
        for (var item : files(assets.resolve("items"), ".json")) {
            required.put("item." + ModInfo.ID + "." + item.getFileName().toString().replaceFirst("\\.json$", ""), item.toString());
        }
        for (var file : files(resources, ".json")) {
            if (file.startsWith(assets.resolve("lang"))) continue;
            var text = Files.readString(file);
            if (text.contains("\"translate\"") || text.contains("\"subtitle\"")) {
                collectComponents(JsonParser.parseString(text), file);
            }
        }
    }

    private void collectComponents(JsonElement node, Path file) {
        if (node.isJsonArray()) node.getAsJsonArray().forEach(child -> collectComponents(child, file));
        if (node.isJsonObject()) node.getAsJsonObject().entrySet().forEach(entry -> {
            var child = entry.getValue();
            if ((entry.getKey().equals("translate") || entry.getKey().equals("subtitle")) && child.isJsonPrimitive()) {
                var key = child.getAsString();
                if (isModKey(key) || file.endsWith("sounds.json")) required.put(key, file.toString());
            } else {
                collectComponents(child, file);
            }
        });
    }

    private boolean isModKey(String key) {
        return key.startsWith(ModInfo.ID + ".") || key.contains("." + ModInfo.ID + ".") || key.endsWith("." + ModInfo.ID);
    }

    // Parse without resolving Minecraft classes or running annotation processors.
    private void scanJava(Path source, Path api) throws IOException {
        var compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) throw new IOException("Localization tests require a JDK to parse Java sources");
        try (var manager = compiler.getStandardFileManager(null, null, java.nio.charset.StandardCharsets.UTF_8)) {
            var paths = new ArrayList<>(files(source, ".java"));
            paths.addAll(files(api, ".java"));
            var task = (JavacTask) compiler.getTask(null, manager, null, List.of("-proc:none"), null,
                    manager.getJavaFileObjectsFromPaths(paths));
            var units = task.parse();
            var constants = new HashMap<String, String>();
            constants.put("ModInfo.ID", ModInfo.ID);
            for (var unit : units) {
                for (var decl : unit.getTypeDecls()) {
                    if (!(decl instanceof ClassTree type)) continue;
                    for (var member : type.getMembers()) {
                        if (member instanceof VariableTree field && field.getInitializer() instanceof LiteralTree literal
                                && literal.getValue() instanceof String value) {
                            constants.put(type.getSimpleName() + "." + field.getName(), value);
                        }
                    }
                }
            }
            for (var unit : units) new Keys(unit.getSourceFile().getName(), constants).scan(unit, null);
        }
    }

    private class Keys extends TreeScanner<Void, Void> {
        private final String file;
        private final Map<String, String> constants;
        private final Deque<String> classes = new ArrayDeque<>();
        private final Set<String> variants = new TreeSet<>();
        private String prefix;

        Keys(String file, Map<String, String> constants) {
            this.file = file;
            this.constants = constants;
        }

        private String resolve(ExpressionTree expr) {
            if (expr instanceof LiteralTree literal && literal.getValue() instanceof String text) return text;
            if (expr instanceof BinaryTree sum && sum.getKind() == Tree.Kind.PLUS) {
                var left = resolve(sum.getLeftOperand());
                var right = resolve(sum.getRightOperand());
                return left == null || right == null ? null : left + right;
            }
            if (expr instanceof ParenthesizedTree group) return resolve(group.getExpression());
            if (expr instanceof IdentifierTree name) {
                for (String type : classes) {
                    var value = constants.get(type + "." + name.getName());
                    if (value != null) return value;
                }
            }
            return constants.get(expr.toString());
        }

        @Override
        public Void visitMethodInvocation(MethodInvocationTree call, Void unused) {
            String method = call.getMethodSelect().toString();
            if (!call.getArguments().isEmpty() && (method.endsWith(".translatable") || method.equals("translatable")
                    || method.endsWith(".translatableWithFallback") || method.equals("I18n.get"))) {
                var expr = call.getArguments().getFirst();
                var key = resolve(expr);
                if (key != null && isModKey(key)) required.put(key, file);
                if (key == null && expr instanceof BinaryTree sum) {
                    var start = resolve(sum.getLeftOperand());
                    if (start != null && start.endsWith("_type.")) prefix = start;
                }
            }
            return super.visitMethodInvocation(call, unused);
        }

        @Override
        public Void visitVariable(VariableTree variable, Void unused) {
            if (file.endsWith("PetCarrier.java")) {
                // Named variants are enum constants. Rabbits and parrots use numeric species arrays.
                if (variable.getInitializer() instanceof NewClassTree init && init.getIdentifier().toString().endsWith("Type")) {
                    variants.add(variable.getName().toString().toLowerCase(Locale.ROOT));
                }
                if (variable.getName().toString().endsWith("_SPECIES") && variable.getInitializer() instanceof NewArrayTree array) {
                    array.getInitializers().forEach(id -> variants.add(id.toString()));
                }
            }
            return super.visitVariable(variable, unused);
        }

        @Override
        public Void visitClass(ClassTree type, Void unused) {
            classes.push(type.getSimpleName().toString());
            super.visitClass(type, unused);
            classes.pop();
            return null;
        }

        @Override
        public Void visitReturn(ReturnTree statement, Void unused) {
            if (statement.getExpression() != null && file.endsWith("PetCarrier.java")) {
                var key = resolve(statement.getExpression());
                if (key != null && isModKey(key)) required.put(key, file);
            }
            return super.visitReturn(statement, unused);
        }

        @Override
        public Void visitCompilationUnit(CompilationUnitTree unit, Void unused) {
            super.visitCompilationUnit(unit, unused);
            if (prefix != null) variants.forEach(variant -> required.put(prefix + variant, file));
            return null;
        }
    }
    
}
