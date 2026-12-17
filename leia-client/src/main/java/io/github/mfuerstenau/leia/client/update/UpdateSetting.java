package io.github.mfuerstenau.leia.client.update;

import io.github.mfuerstenau.leia.client.platform.Platform;
import io.github.mfuerstenau.leia.protocol.app.update.UpdateCheckChoice;
import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.jspecify.annotations.Nullable;

/**
 * Whether leia looks for a newer release at start (ADR 0171), {@code update-check} in a config
 * folder, {@code yes} or {@code no}, kept as {@code language} is (ADR 0155 §9): read from the first
 * config folder that has one, the system's included, and written to the user's.
 */
public final class UpdateSetting {

    private static final Logger LOG = Logger.getLogger(UpdateSetting.class.getName());

    private final List<Path> readFiles;
    private final @Nullable Path writeFile;

    /**
     * @param readFiles where the choice may be, the first that holds one counting
     * @param writeFile where it is saved; null saves it nowhere
     */
    public UpdateSetting(List<Path> readFiles, @Nullable Path writeFile) {
        this.readFiles = List.copyOf(readFiles);
        this.writeFile = writeFile;
    }

    /** The platform's folders. */
    public static UpdateSetting of(Platform platform) {
        return new UpdateSetting(
                platform.updateCheckFiles(), platform.updateCheckWriteFile().orElse(null));
    }

    /** Nothing chosen and nowhere to save a choice. */
    public static UpdateSetting none() {
        return new UpdateSetting(List.of(), null);
    }

    /**
     * The choice of the first file that holds one: its first line, {@code yes} or {@code no}. A file
     * of neither, or one that can't be read, is passed over.
     */
    public UpdateCheckChoice choice() {
        for (Path file : readFiles) {
            if (!Files.isRegularFile(file)) {
                continue;
            }
            try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                String line = reader.readLine();
                String answer = line == null ? "" : line.strip().toLowerCase(Locale.ROOT);
                switch (answer) {
                    case "yes" -> {
                        return UpdateCheckChoice.ON;
                    }
                    case "no" -> {
                        return UpdateCheckChoice.OFF;
                    }
                    default -> LOG.fine(() -> "Neither yes nor no, passed over: " + file);
                }
            } catch (IOException e) {
                LOG.log(Level.FINE, e, () -> "The update check's choice can't be read: " + file);
            }
        }
        return UpdateCheckChoice.UNSET;
    }

    /** Whether a choice can be saved: there is a user config folder to save it in. */
    public boolean canSave() {
        return writeFile != null;
    }

    /**
     * Saves {@code enabled}, through a temporary file. A failed write is logged and no error: the
     * choice is a convenience.
     */
    public void save(boolean enabled) {
        Path target = writeFile;
        if (target == null) {
            return;
        }
        Path temporary = target.resolveSibling(
                target.getFileName() + "." + ProcessHandle.current().pid() + ".tmp");
        try {
            Path dir = target.getParent();
            if (dir != null) {
                Files.createDirectories(dir);
            }
            Files.writeString(temporary, (enabled ? "yes" : "no") + "\n", StandardCharsets.UTF_8);
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            LOG.log(Level.WARNING, e, () -> "The update check's choice can't be saved: " + target);
            try {
                Files.deleteIfExists(temporary);
            } catch (IOException _) {
                // Nothing else to do: the choice is a convenience.
            }
        }
    }
}
