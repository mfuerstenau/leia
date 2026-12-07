package io.github.mfuerstenau.leia.client.i18n;

import io.github.mfuerstenau.leia.client.platform.Platform;
import io.github.mfuerstenau.leia.i18n.BrokenFile;
import io.github.mfuerstenau.leia.i18n.ConfigFolder;
import io.github.mfuerstenau.leia.i18n.Lang;
import io.github.mfuerstenau.leia.i18n.LocaleLoader;
import io.github.mfuerstenau.leia.i18n.Locales;
import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.jspecify.annotations.Nullable;

/**
 * The languages of the config folders' {@code locales/}, beside the bundled ones (ADR 0155 §8), and
 * the language saved last, {@code language} in a config folder (§9), kept as {@code theme} is (ADR
 * 0095, ADR 0122): read from the first config folder that has one, the system's included, and
 * written to the user's. A file left out is logged once (ADR 0155 §8).
 */
public final class LanguageStore {

    private static final Logger LOG = Logger.getLogger(LanguageStore.class.getName());

    private final List<ConfigFolder> folders;
    private final List<Path> readFiles;
    private final @Nullable Path writeFile;

    /** The files left out that are logged, each once, though the folders are read on each call. */
    private final Set<BrokenFile> logged = ConcurrentHashMap.newKeySet();

    /**
     * @param folders the config folders whose {@code locales/} are read, the user's first
     * @param readFiles where the saved language may be, the first that exists holding
     * @param writeFile where it is saved; null saves it nowhere
     */
    public LanguageStore(List<ConfigFolder> folders, List<Path> readFiles, @Nullable Path writeFile) {
        this.folders = List.copyOf(folders);
        this.readFiles = List.copyOf(readFiles);
        this.writeFile = writeFile;
    }

    /** The platform's folders. */
    public static LanguageStore of(Platform platform) {
        return new LanguageStore(
                platform.localeFolders(),
                platform.languageFiles(),
                platform.languageWriteFile().orElse(null));
    }

    /** The bundled languages alone, with none saved and nowhere to save one. */
    public static LanguageStore none() {
        return new LanguageStore(List.of(), List.of(), null);
    }

    /**
     * The languages, read anew from the folders on each call: they are small, and a user's edit
     * shows without a restart.
     */
    public Locales locales() {
        Locales locales = LocaleLoader.load(folders);
        for (BrokenFile file : locales.broken()) {
            if (logged.add(file)) {
                LOG.warning(() -> "Language file left out: " + file.path() + ":" + file.line() + ": " + file.reason());
            }
        }
        return locales;
    }

    /**
     * The language saved last, by its primary subtag, from the first file that exists: its first
     * line, stripped. A blank one saves none, and an unreadable one is passed over.
     */
    public Optional<String> saved() {
        for (Path file : readFiles) {
            if (!Files.isRegularFile(file)) {
                continue;
            }
            try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                String line = reader.readLine();
                String code = line == null ? "" : Lang.primary(line);
                return code.isEmpty() ? Optional.empty() : Optional.of(code);
            } catch (IOException e) {
                LOG.log(Level.FINE, e, () -> "The saved language can't be read: " + file);
            }
        }
        return Optional.empty();
    }

    /** Whether a language can be saved: there is a user config folder to save it in. */
    public boolean canSave() {
        return writeFile != null;
    }

    /**
     * Saves {@code lang}, through a temporary file. A failed write is logged and no error: the saved
     * language is a convenience.
     */
    public void save(Lang lang) {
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
            Files.writeString(temporary, lang.code() + "\n", StandardCharsets.UTF_8);
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            LOG.log(Level.WARNING, e, () -> "The language can't be saved: " + target);
            try {
                Files.deleteIfExists(temporary);
            } catch (IOException _) {
                // Nothing else to do: the saved language is a convenience.
            }
        }
    }

    /**
     * Deletes the user's saved language, so that a system folder's, if there is one, holds again. A
     * failed delete is logged and no error.
     */
    public void clear() {
        Path target = writeFile;
        if (target == null) {
            return;
        }
        try {
            Files.deleteIfExists(target);
        } catch (IOException e) {
            LOG.log(Level.WARNING, e, () -> "The saved language can't be deleted: " + target);
        }
    }
}
