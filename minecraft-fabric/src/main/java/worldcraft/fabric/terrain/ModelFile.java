package worldcraft.fabric.terrain;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;

final class ModelFile {
    private static final String REVISION = "ad2df557eca5645f588766101cf3bc3682455c3e";
    private static final String SHA256 = "d6ca15b21b2e35d5e594a9ac7a4249a2376590c0ad2b5b49a1e6e2d033450008";
    private static final long BYTES = 22_497_125;
    private static final URI DOWNLOAD = URI.create("https://huggingface.co/xandergos/terrain-diffusion-30m-onnx/resolve/"
            + REVISION + "/coarse_model.onnx?download=true");

    private ModelFile() {}

    static Path ensure(Path directory) throws IOException {
        Path model = directory.resolve(REVISION).resolve("coarse_model.onnx");
        if (Files.isRegularFile(model)) {
            verify(model);
            return model;
        }

        Files.createDirectories(model.getParent());
        Path temporary = Files.createTempFile(model.getParent(), "coarse-", ".download");
        try (HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(20))
                .followRedirects(HttpClient.Redirect.NORMAL).build()) {
            HttpRequest request = HttpRequest.newBuilder(DOWNLOAD).timeout(Duration.ofMinutes(3)).build();
            HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream body = response.body()) {
                if (response.statusCode() != 200) {
                    throw new IOException("Terrain Diffusion download returned HTTP " + response.statusCode());
                }
                if (Files.write(temporary, body.readNBytes((int) BYTES + 1)).toFile().length() != BYTES) {
                    throw new IOException("Unexpected Terrain Diffusion model size");
                }
            }
            verify(temporary);
            Files.move(temporary, model, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            return model;
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IOException("Terrain Diffusion download interrupted", error);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static void verify(Path model) throws IOException {
        if (Files.size(model) != BYTES) {
            throw new IOException("Incorrect Terrain Diffusion model size: " + model);
        }
        try (DigestInputStream stream = new DigestInputStream(Files.newInputStream(model),
                MessageDigest.getInstance("SHA-256"))) {
            stream.transferTo(java.io.OutputStream.nullOutputStream());
            String actual = HexFormat.of().formatHex(stream.getMessageDigest().digest());
            if (!SHA256.equals(actual)) {
                throw new IOException("Incorrect Terrain Diffusion model checksum: " + model);
            }
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 is unavailable", error);
        }
    }
}
