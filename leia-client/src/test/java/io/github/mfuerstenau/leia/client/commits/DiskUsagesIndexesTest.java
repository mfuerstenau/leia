package io.github.mfuerstenau.leia.client.commits;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.mfuerstenau.leia.client.runtimes.FakeRepository;
import io.github.mfuerstenau.leia.protocol.Methods;
import io.github.mfuerstenau.leia.protocol.app.commits.DiskGroup;
import io.github.mfuerstenau.leia.protocol.app.commits.DiskShare;
import io.github.mfuerstenau.leia.protocol.app.commits.DiskUsage;
import io.github.mfuerstenau.leia.protocol.commits.Commit;
import io.github.mfuerstenau.leia.protocol.commits.CommitFile;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitParams;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitResult;
import io.github.mfuerstenau.leia.protocol.commits.GetCommitsParams;
import io.github.mfuerstenau.leia.protocol.commits.Segment;
import io.github.mfuerstenau.leia.protocol.index.CloseIndexParams;
import io.github.mfuerstenau.leia.protocol.index.OpenIndexParams;
import io.github.mfuerstenau.leia.protocol.index.OpenMode;
import io.github.mfuerstenau.leia.server.LeiaBackend;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The disk usage (CO-5) of the test indexes of every runtime, from Lucene 2.4 to 10, through the real
 * backend: every file of their commits is in a group of what it holds, but for the commit's and the
 * segments' own files, and the groups add up to the commit. The runtimes stay loaded in the JVM, so it
 * runs in one of its own ({@code runtimesTest}).
 */
@Tag("runtimes")
@Timeout(value = 120, unit = TimeUnit.SECONDS)
class DiskUsagesIndexesTest {

    /** The extensions of what describes a segment rather than holding its data. */
    private static final Set<String> DESCRIBING = Set.of("si", "fnm");

    private static LeiaBackend server;

    @BeforeAll
    static void start() throws Exception {
        server = LeiaBackend.start(FakeRepository.TEST_RUNTIMES, List.of());
    }

    @AfterAll
    static void stop() {
        server.close();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "lucene24",
                "lucene3",
                "lucene4",
                "lucene5",
                "lucene6",
                "lucene6completion",
                "lucene7",
                "lucene8",
                "lucene8completion",
                "lucene8to9",
                "lucene9",
                "demo",
                "merge-hints"
            })
    void everyFileHasItsGroup(String index) throws Exception {
        String path = Path.of(System.getProperty("leia.test.index." + index))
                .toAbsolutePath()
                .normalize()
                .toString();
        server.call(
                        Methods.OPEN_INDEX,
                        new OpenIndexParams(path, Optional.empty(), Optional.of(OpenMode.DIRECTORY_ONLY)))
                .get();
        try {
            List<Commit> commits = server.call(Methods.GET_COMMITS, new GetCommitsParams())
                    .get()
                    .commits();
            assertThat(commits).isNotEmpty();
            Set<DiskGroup> seen = EnumSet.noneOf(DiskGroup.class);
            for (Commit commit : commits) {
                GetCommitResult details = server.call(Methods.GET_COMMIT, new GetCommitParams(commit.generation()))
                        .get();
                for (CommitFile file : details.files()) {
                    DiskGroup group = DiskUsages.group(file.name());
                    seen.add(group);
                    if (group == DiskGroup.OTHER) {
                        assertThat(describing(file.name()))
                                .as("%s's %s is in a group", index, file.name())
                                .isTrue();
                    }
                }
                DiskUsage usage = DiskUsages.ofCommit(details);
                long bytes = details.files().stream()
                        .mapToLong(file -> file.size().orElseThrow())
                        .sum();
                assertThat(usage.bytes()).isEqualTo(bytes);
                assertThat(usage.files()).isEqualTo(details.files().size());
                assertThat(usage.groups().stream().mapToLong(DiskShare::bytes).sum())
                        .isEqualTo(bytes);
                for (Segment segment : details.segments()) {
                    DiskUsage ofSegment = DiskUsages.ofSegment(segment, details);
                    assertThat(ofSegment.bytes()).isPositive();
                    assertThat(ofSegment.groups().stream().map(DiskShare::group))
                            .as("%s's %s", index, segment.name())
                            .contains(segment.compound() ? DiskGroup.COMPOUND : DiskGroup.POSTINGS);
                }
            }
            assertThat(seen).contains(DiskGroup.OTHER);
        } finally {
            server.call(Methods.CLOSE_INDEX, new CloseIndexParams()).get();
        }
    }

    private static boolean describing(String name) {
        return name.startsWith("segments") || DESCRIBING.contains(name.substring(name.lastIndexOf('.') + 1));
    }
}
