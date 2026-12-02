package io.github.mfuerstenau.leia.tui;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * leia-tui is the screens (ADR 0126): what any frontend needs that isn't drawing or keys is in
 * leia-client, so that another UI uses it as it is. No class of the TUI downloads, hashes, writes
 * JSON, finds the platform's folders or starts a thread of its own for the runtimes' install; and
 * none but the {@code Session} adapter builds a call's params: the models decide the requests. The
 * overview, the terms, documents and search screens draw the views of their screen sessions, whose
 * models the TUI doesn't hold (ADR 0140).
 */
class ScreensOnlyTest {

    /** What belongs to leia-client, and the classes of the TUI that may use it anyway. */
    private static final List<Rule> RULES = List.of(
            new Rule(Pattern.compile("^import java\\.net\\.http\\."), "a download: leia-client's runtimes", Set.of()),
            new Rule(
                    Pattern.compile("^import java\\.security\\.(MessageDigest|DigestInputStream)"),
                    "a hash: leia-client's runtimes",
                    Set.of()),
            new Rule(
                    Pattern.compile("^import tools\\.jackson\\.databind\\.(ObjectWriter|json\\.JsonMapper)"),
                    "JSON: leia-client's export",
                    // The value viewer reads and pretty-prints the JSON it shows (ADR 0034 §10).
                    Set.of("documents/Viewer.java")),
            new Rule(
                    Pattern.compile("System\\.getenv\\(\"XDG_|\"user\\.home\""),
                    "the platform's folders: leia-client's Platform",
                    Set.of()),
            new Rule(
                    Pattern.compile("\"leia-runtime-(install|plan)\""),
                    "the install's threads: leia-client's InstallJob and RuntimeService",
                    Set.of()),
            new Rule(
                    Pattern.compile("^import io\\.github\\.mfuerstenau\\.leia\\.client\\.overview\\.OverviewModel;"),
                    "the overview's model: the overview's screen session holds it (ADR 0140)",
                    Set.of()),
            new Rule(
                    Pattern.compile(
                            "^import io\\.github\\.mfuerstenau\\.leia\\.client\\.terms\\.(TermsModel|PointTree|KnnGraphTree)\\b"),
                    "the terms screen's model: the terms screen's session holds it (ADR 0140)",
                    Set.of()),
            new Rule(
                    Pattern.compile(
                            "^import io\\.github\\.mfuerstenau\\.leia\\.client\\.search\\.(SearchModel|StoredScan|KnnRecall)\\b"),
                    "the search screen's model: the search screen's session holds it (ADR 0143)",
                    Set.of()),
            new Rule(
                    Pattern.compile("^import io\\.github\\.mfuerstenau\\.leia\\.client\\.analysis\\.AnalysisModel\\b"),
                    "the analysis screen's model: the analysis screen's session holds it (ADR 0144)",
                    Set.of()),
            new Rule(
                    Pattern.compile("^import io\\.github\\.mfuerstenau\\.leia\\.client\\.commits\\.CommitsModel\\b"),
                    "the commits screen's model: the commits screen's session holds it (ADR 0145)",
                    Set.of()),
            new Rule(
                    Pattern.compile("^import io\\.github\\.mfuerstenau\\.leia\\.client\\.check\\.CheckModel\\b"),
                    "the check screen's model: the check screen's session holds it (ADR 0146)",
                    Set.of()),
            new Rule(
                    Pattern.compile("^import io\\.github\\.mfuerstenau\\.leia\\.client\\.convert\\.ConvertModel\\b"),
                    "the convert window's model: the convert window's session holds it (ADR 0147)",
                    Set.of()),
            new Rule(
                    Pattern.compile(
                            "^import io\\.github\\.mfuerstenau\\.leia\\.client\\.runtimes\\.(RuntimesModel|InstallJob|RuntimeInstall|RuntimeService)\\b"),
                    "the runtimes window's model and the install: the runtimes window's session holds them (ADR 0148)",
                    // Hands the install to the client it builds.
                    Set.of("Tui.java")),
            new Rule(
                    Pattern.compile(
                            "^import io\\.github\\.mfuerstenau\\.leia\\.client\\.export\\.(ExportModel|DocumentExporter|ExportJob)\\b"),
                    "the export window's model and the export: the export window's session holds them (ADR 0149)",
                    Set.of()),
            new Rule(
                    Pattern.compile(
                            "^import io\\.github\\.mfuerstenau\\.leia\\.client\\.open\\.(OpenModel|OpenSession)\\b"),
                    "the open window's model: the open window's session holds it (ADR 0150)",
                    Set.of()),
            new Rule(
                    Pattern.compile(
                            "^import io\\.github\\.mfuerstenau\\.leia\\.client\\.log\\.(LogModel|LogBuffer|LogSession)\\b"),
                    "the log window's model and the log's records: the log window's session holds them (ADR 0151)",
                    Set.of()),
            new Rule(
                    Pattern.compile("^import io\\.github\\.mfuerstenau\\.leia\\.client\\.history\\.History\\b"),
                    "the recent paths: the open window's session adds to them (ADR 0150)",
                    // Hands the history to the client it builds.
                    Set.of("Tui.java")),
            new Rule(
                    Pattern.compile("\\bnew [A-Z]\\w*Params\\("),
                    "a call's params: leia-client's models decide the requests (ADR 0136)",
                    // The adapter that turns the actions into calls of the backend.
                    Set.of("app/Session.java")));

    private record Rule(Pattern pattern, String what, Set<String> allowed) {}

    @Test
    void theTuiLeavesWhatIsntDrawingOrKeysToTheClient() throws IOException {
        Path main = Path.of("src/main/java/io/github/mfuerstenau/leia/tui");
        List<String> found = new ArrayList<>();
        try (Stream<Path> files = Files.walk(main)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                String relative = main.relativize(file).toString().replace('\\', '/');
                List<String> lines = Files.readAllLines(file);
                for (int i = 0; i < lines.size(); i++) {
                    String line = lines.get(i).strip();
                    if (line.startsWith("*") || line.startsWith("//")) {
                        continue;
                    }
                    for (Rule rule : RULES) {
                        Matcher matcher = rule.pattern().matcher(line);
                        if (matcher.find() && !rule.allowed().contains(relative)) {
                            found.add(relative + ":" + (i + 1) + ": " + rule.what() + ": " + line);
                        }
                    }
                }
            }
        }

        assertThat(found).as("non-UI logic in the TUI (ADR 0126)").isEmpty();
    }
}
