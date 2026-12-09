package io.github.mfuerstenau.leia.client.platform;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/** The index folders of the open index, in which leia never writes (hard rule 1). */
public final class IndexFolders {

    private IndexFolders() {}

    /**
     * The index folder of {@code indexDirs} that {@code realPath} is or lies below. Real paths are
     * compared, so a link into an index folder is caught; an index folder that can't be resolved
     * is compared as it is.
     */
    public static Optional<String> containing(Path realPath, List<String> indexDirs) {
        for (String dir : indexDirs) {
            Path realDir;
            try {
                realDir = Path.of(dir).toRealPath();
            } catch (IOException _) {
                realDir = Path.of(dir);
            }
            if (realPath.startsWith(realDir)) {
                return Optional.of(dir);
            }
        }
        return Optional.empty();
    }
}
