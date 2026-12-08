package worldcraft.fabric;

import com.bawnorton.mixinsquared.api.MixinCanceller;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.slf4j.LoggerFactory;

/** Avoid loading a SeedGen/DH mixin whose accessor cannot link against this DH build. */
public final class SeedGenCompatibility implements MixinCanceller {
    private static final String PREFIX = "mobius.seedrenderer.mixin.dh.";
    private static final String FIELD = "worldGeneratorByLevelWrapper";
    private static final String INJECTOR = "com/seibel/distanthorizons/coreapi/DependencyInjection/WorldGeneratorInjector.class";
    private static final String ACCESSOR = "mobius/seedrenderer/mixin/dh/WorldGeneratorInjectorAccessor.class";
    private static final String DISABLED_REASON = detectConflict();

    public static boolean blocked() { return DISABLED_REASON != null; }

    public static String statusLine() {
        return blocked() ? "SeedGen/Distant Horizons: " + DISABLED_REASON : "";
    }

    @Override
    public boolean shouldCancel(List<String> targets, String mixinClassName) {
        return blocked() && mixinClassName.startsWith(PREFIX);
    }

    private static String detectConflict() {
        var loader = FabricLoader.getInstance();
        Optional<ModContainer> seedgen = loader.getModContainer("seedrenderer");
        Optional<ModContainer> distantHorizons = loader.getModContainer("distanthorizons");
        if (seedgen.isEmpty() || distantHorizons.isEmpty()) {
            return null;
        }
        try {
            var options = new Properties();
            var config = loader.getConfigDir().resolve("worldcraft-compatibility.properties");
            if (Files.isRegularFile(config)) {
                try (var reader = Files.newBufferedReader(config)) {
                    options.load(reader);
                }
            }
            if ("off".equalsIgnoreCase(options.getProperty("seedgen_integration", "auto").trim())) {
                return "integration disabled by WorldCraft settings";
            }
        } catch (IOException | IllegalArgumentException error) {
            LoggerFactory.getLogger("WorldCraft").warn("Could not read WorldCraft compatibility settings; using automatic detection", error);
        }
        try {
            Optional<ClassNode> accessor = read(seedgen.get(), ACCESSOR);
            Optional<ClassNode> injector = read(distantHorizons.get(), INJECTOR);
            if (accessor.isPresent() && injector.isPresent()
                    && accessor.get().methods.stream().anyMatch(method -> method.name.equals("seedgen$generatorsByLevel")
                    && method.desc.equals("()Ljava/util/HashMap;"))
                    && injector.get().fields.stream().noneMatch(field -> field.name.equals(FIELD)
                    && field.desc.equals("Ljava/util/HashMap;"))) {
                return "integration disabled because the generator accessor is incompatible";
            }
        } catch (IOException error) {
            LoggerFactory.getLogger("WorldCraft").warn("Could not inspect the SeedGen/Distant Horizons combination", error);
        }
        return null;
    }

    private static Optional<ClassNode> read(ModContainer mod, String name) throws IOException {
        var path = mod.findPath(name);
        if (path.isEmpty()) {
            return Optional.empty();
        }
        var node = new ClassNode();
        try (var bytes = Files.newInputStream(path.get())) {
            new ClassReader(bytes).accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return Optional.of(node);
    }
}
