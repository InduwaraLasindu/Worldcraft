package worldcraft.fabric.terrain;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.Arrays;
import java.util.Comparator;
import java.util.zip.CRC32;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** A bounded on-disk cache for this generation recipe. It is safe to remove while the game is closed. */
final class RegionTileStore {
    private static final Logger LOGGER = LoggerFactory.getLogger("WorldCraft");
    private static final int PIXELS = CoarseDiffusion.SIDE * CoarseDiffusion.SIDE;
    private static final int DATA_BYTES = PIXELS * Float.BYTES;
    private static final int FILE_BYTES = DATA_BYTES + Integer.BYTES;
    private static final int MAX_TILES = 128;
    private final Path directory;
    private boolean disabled;

    RegionTileStore(Path directory) {
        this.directory = directory;
    }

    synchronized float[] get(long seed, long x, long z, LearnedRelief.TileSource generator) {
        Path path = directory.resolve("r-" + Long.toHexString(seed) + "_" + x + "_" + z + ".tile");
        if (!disabled) {
            try {
                float[] cached = load(path);
                if (cached != null) {
                    return cached;
                }
            } catch (IOException error) {
                disable(error);
            }
        }

        float[] relief = generator.generate(seed, x, z);
        if (!disabled) {
            try {
                save(path, relief);
            } catch (IOException error) {
                disable(error);
            }
        }
        return relief;
    }

    private float[] load(Path path) throws IOException {
        if (!Files.isRegularFile(path) || Files.size(path) != FILE_BYTES) {
            return null;
        }
        byte[] bytes = Files.readAllBytes(path);
        if (bytes.length != FILE_BYTES) {
            return null;
        }
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        if (buffer.getInt(DATA_BYTES) != checksum(bytes)) {
            return null;
        }

        float[] cached = new float[PIXELS];
        buffer.asFloatBuffer().get(cached);
        Files.setLastModifiedTime(path, FileTime.fromMillis(System.currentTimeMillis()));
        return cached;
    }

    private void save(Path target, float[] relief) throws IOException {
        Files.createDirectories(directory);
        ByteBuffer buffer = ByteBuffer.allocate(FILE_BYTES);
        buffer.asFloatBuffer().put(relief);
        buffer.putInt(DATA_BYTES, checksum(buffer.array()));
        Path temporary = Files.createTempFile(directory, "tmp-", ".tile");
        try {
            Files.write(temporary, buffer.array());
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }

        try (var entries = Files.list(directory)) {
            Path[] files = entries.filter(path -> path.getFileName().toString().matches("r-[0-9a-f]+_-?\\d+_-?\\d+\\.tile"))
                    .toArray(Path[]::new);
            if (files.length > MAX_TILES) {
                Arrays.sort(files, Comparator.comparingLong(path -> path.toFile().lastModified()));
                for (int index = 0; index < files.length - MAX_TILES; index++) {
                    Files.deleteIfExists(files[index]);
                }
            }
        }
    }

    private static int checksum(byte[] bytes) {
        CRC32 crc = new CRC32();
        crc.update(bytes, 0, DATA_BYTES);
        return (int) crc.getValue();
    }

    private void disable(IOException error) {
        disabled = true;
        LOGGER.warn("WorldCraft could not use the regional tile cache at {}", directory, error);
    }
}
