package worldcraft.fabric.mixin;

import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import com.github.xandergos.terraindiffusionmc.pipeline.ModelAssetManager;
import com.github.xandergos.terraindiffusionmc.pipeline.OnnxModel;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import worldcraft.fabric.WorldCraft;

@Mixin(value = OnnxModel.class, remap = false)
abstract class TerrainDiffusionModelMixin {
    @Shadow @Final private OrtEnvironment env;
    @Shadow @Final private String name;

    @Shadow
    private static String resolveOnnxRuntimeVersionTag() {
        throw new AssertionError();
    }

    @WrapOperation(method = "<init>", at = @At(value = "INVOKE",
            target = "Ljava/nio/file/Files;readAllBytes(Ljava/nio/file/Path;)[B"))
    private byte[] worldcraft$prepareLargeModel(Path model, Operation<byte[]> read) throws IOException {
        if (Files.size(model) >= 512L * 1024 * 1024) {
            try {
                worldcraft$prepareOptimizedCache(model);
            } catch (IOException | OrtException | NoSuchAlgorithmException problem) {
                WorldCraft.LOGGER.warn("Could not pre-optimize {}, handing it back to Terrain Diffusion", name, problem);
            }
        }
        return read.call(model);
    }

    @Unique
    private void worldcraft$prepareOptimizedCache(Path model)
            throws IOException, OrtException, NoSuchAlgorithmException {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (var input = new DigestInputStream(Files.newInputStream(model), digest)) {
            input.transferTo(OutputStream.nullOutputStream());
        }
        // Match the cache key and graph optimization level used by Terrain Diffusion 2.2.0.
        String prefix = HexFormat.of().formatHex(digest.digest(), 0, 8);
        Path cache = ModelAssetManager.resolveAssetPath("onnx-cache");
        Path target = cache.resolve(name + "-" + resolveOnnxRuntimeVersionTag() + "-" + prefix + ".onnx");
        if (Files.isRegularFile(target)) {
            return;
        }

        Files.createDirectories(cache);
        Path temporary = Files.createTempFile(cache, name + "-", ".tmp");
        try (var settings = new OrtSession.SessionOptions()) {
            settings.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.EXTENDED_OPT);
            settings.setIntraOpNumThreads(4);
            settings.setOptimizedModelFilePath(temporary.toAbsolutePath().toString());
            // Load by path before Terrain Diffusion allocates the original model's Java byte array.
            try (var session = env.createSession(model.toAbsolutePath().toString(), settings)) {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            }
            WorldCraft.LOGGER.info("Prepared Terrain Diffusion's {} model cache from disk", name);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
