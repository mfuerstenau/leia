package io.github.mfuerstenau.leia.tui.about;

import dev.tamboui.style.Style;
import dev.tamboui.text.Line;
import io.github.mfuerstenau.leia.client.platform.RuntimesDirs;
import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.protocol.jars.GetRuntimesResult;
import io.github.mfuerstenau.leia.protocol.jars.RuntimeFolder;
import io.github.mfuerstenau.leia.protocol.jars.RuntimeState;
import io.github.mfuerstenau.leia.protocol.jars.ServerRuntimeInfo;
import io.github.mfuerstenau.leia.protocol.version.VersionResult;
import io.github.mfuerstenau.leia.tui.text.Words;
import io.github.mfuerstenau.leia.tui.theme.Palette;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** The lines about the Java and the runtimes in use, which the start screen and the about window share. */
public final class RuntimeLines {

    private RuntimeLines() {}

    /** The Java leia runs on. */
    public static Line java(Words words, VersionResult version) {
        return Line.from(words.t(
                "tui-about-java",
                Arg.text("version", version.java().version()),
                Arg.text("vendor", version.java().vendor()),
                Arg.text("home", version.java().home())));
    }

    /**
     * The loaded runtimes, the missing ones with where to put them, the incomplete and refused ones
     * with why (ADR 0072, ADR 0073), and an empty line after them; none until they are known.
     */
    public static List<Line> runtimes(Words words, @Nullable GetRuntimesResult runtimes, RuntimesDirs runtimeFolders) {
        if (runtimes == null) {
            return List.of();
        }
        List<RuntimeFolder> loaded = runtimes.runtimes().stream()
                .filter(runtime -> runtime.state() == RuntimeState.LOADED)
                .toList();
        List<RuntimeFolder> missing = runtimes.runtimes().stream()
                .filter(runtime -> runtime.state() == RuntimeState.MISSING)
                .toList();
        List<Line> lines = new ArrayList<>();
        lines.add(Line.from(
                loaded.isEmpty()
                        ? words.t("tui-about-runtimes-none")
                        : words.t(
                                "tui-about-runtimes",
                                Arg.text(
                                        "runtimes",
                                        String.join(
                                                ", ",
                                                loaded.stream()
                                                        .map(runtime -> runtime.luceneVersion()
                                                                        .orElseThrow() + " (" + majors(runtime) + ")")
                                                        .toList())))));
        // Where each was found, when it was in more than one place it could have been (ADR 0122).
        for (RuntimeFolder runtime : loaded) {
            runtime.path()
                    .ifPresent(path -> lines.add(Line.from("  "
                            + words.t(
                                    "tui-about-runtime-from",
                                    Arg.text("folder", runtime.folder()),
                                    Arg.text("path", path)))));
        }
        for (ServerRuntimeInfo server : runtimes.servers()) {
            lines.add(Line.from(words.t(
                    server.label().isPresent() ? "tui-about-server-labelled" : "tui-about-server",
                    Arg.text("label", server.label().orElse("")),
                    Arg.text("version", server.luceneVersion()),
                    Arg.text("majors", majors(server.indexMajors())),
                    Arg.text("home", server.home()))));
        }
        Style warning = Palette.current().warning();
        String download = words.keys("D");
        if (!missing.isEmpty()) {
            String where = runtimeFolders
                    .dir()
                    .map(dir -> words.t(
                            "tui-about-runtimes-download", Arg.text("key", download), Arg.text("dir", dir.toString())))
                    .orElse(words.t("tui-about-runtimes-no-folder"));
            lines.add(Line.styled(
                    words.t(
                            "tui-about-runtimes-missing",
                            Arg.text(
                                    "runtimes",
                                    String.join(
                                            ", ",
                                            missing.stream()
                                                    .map(runtime -> words.t(
                                                            "tui-about-runtime-missing",
                                                            Arg.text("folder", runtime.folder()),
                                                            Arg.text("majors", majors(runtime))))
                                                    .toList())),
                            Arg.text("where", where)),
                    warning));
        }
        for (RuntimeFolder runtime : runtimes.runtimes()) {
            String problem = runtime.problem().orElse("");
            Arg folder = Arg.text("folder", runtime.folder());
            switch (runtime.state()) {
                case INCOMPLETE ->
                    lines.add(Line.styled(
                            words.t(
                                    "tui-about-runtime-incomplete",
                                    folder,
                                    Arg.text("problem", problem),
                                    Arg.text("key", download)),
                            warning));
                case REFUSED ->
                    lines.add(Line.styled(
                            words.t("tui-about-runtime-refused", folder, Arg.text("problem", problem)), warning));
                case RESTART -> lines.add(Line.styled(words.t("tui-about-runtime-restart", folder), warning));
                case LOADED, MISSING -> {}
            }
        }
        if (loaded.isEmpty()) {
            lines.add(Line.styled(words.t("tui-about-runtimes-without"), warning));
        }
        lines.add(Line.empty());
        return List.copyOf(lines);
    }

    /** The majors of the indexes a runtime reads, such as {@code 9–10} or {@code 8}. */
    private static String majors(RuntimeFolder runtime) {
        return majors(runtime.indexMajors());
    }

    /** {@code indexMajors}, oldest first, such as {@code 9–10} or {@code 8}. */
    private static String majors(List<Integer> indexMajors) {
        int first = indexMajors.getFirst();
        int last = indexMajors.getLast();
        return first == last ? Integer.toString(first) : first + "–" + last;
    }
}
