package io.github.mfuerstenau.leia.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValues;
import io.github.mfuerstenau.leia.protocol.convert.ConvertDocValuesKind;
import io.github.mfuerstenau.leia.protocol.index.DirectoryImpl;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class CliTest {

    @Test
    void allArgumentsAreOptional() throws Exception {
        Cli cli = Cli.parse();

        assertThat(cli)
                .isEqualTo(new Cli(
                        false,
                        false,
                        java.util.List.of(),
                        java.util.List.of(),
                        false,
                        DirectoryImpl.FS,
                        false,
                        null,
                        false,
                        java.util.List.of(),
                        java.util.List.of(),
                        null,
                        null,
                        false,
                        java.util.List.of(),
                        false,
                        false,
                        null,
                        null));
    }

    @Test
    void parsesTheLanguageToWriteATemplateOf() throws Exception {
        assertThat(Cli.parse("--write-language", "fr").writeLanguage()).isEqualTo("fr");
        // Main checks the code, and --lang is taken and ignored as in every mode.
        assertThat(Cli.parse("--write-language=FR", "--lang", "de").writeLanguage())
                .isEqualTo("FR");
        assertThat(Cli.parse().writeLanguage()).isNull();
    }

    @Test
    void reportsAnOptionValueThatIsNoPath() {
        assertThatThrownBy(() -> Cli.parse("--jar", "bad\0name"))
                .isInstanceOf(Cli.UsageException.class)
                .hasMessageStartingWith("--jar: not a path: ");
    }

    @Test
    void parsesMcpMode() throws Exception {
        assertThat(Cli.parse("--mcp", "--directory", "nio", "--jar", "icu", "/data/index"))
                .satisfies(cli -> {
                    assertThat(cli.mcp()).isTrue();
                    assertThat(cli.indexPath()).isEqualTo("/data/index");
                    assertThat(cli.directory()).isEqualTo(DirectoryImpl.NIO);
                });
        assertThat(Cli.parse("--mcp").indexPath()).isNull();
        assertThat(Cli.parse().mcp()).isFalse();
    }

    @Test
    void parsesRpcMode() throws Exception {
        assertThat(Cli.parse("--rpc", "--jar", "icu", "--server", "/opt/es", "--no-default-jars"))
                .satisfies(cli -> {
                    assertThat(cli.rpc()).isTrue();
                    assertThat(cli.indexPath()).isNull();
                    assertThat(cli.jars()).containsExactly(Path.of("icu"));
                    assertThat(cli.servers()).containsExactly(Path.of("/opt/es"));
                });
        assertThat(Cli.parse().rpc()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "--rpc /data/index",
                "--rpc --directory nio",
                "--rpc --mcp",
                "--rpc --no-reader",
                "--rpc --theme nord",
                "--rpc --convert c --to lucene10",
                "--rpc --download-runtimes --runtime lucene9",
                "--rpc --download-url https://maven.example.com/"
            })
    void refusesRpcModeWithAnIndexPathOrAnOptionItTakesNot(String arguments) {
        assertThatThrownBy(() -> Cli.parse(arguments.split(" ")))
                .isInstanceOf(Cli.UsageException.class)
                .hasMessage("--rpc takes no INDEX_PATH and none of --mcp, --convert, --download-runtimes,"
                        + " --runtime, --download-url, --theme, --no-reader, --directory: the client opens an"
                        + " index with openIndex");
        assertThatThrownBy(() -> Cli.parse("--rpc=yes")).hasMessage("--rpc takes no value");
    }

    @Test
    void parsesTheRootsAndThePinOfMcpMode() throws Exception {
        Cli roots = Cli.parse("--mcp", "--mcp-root", "/data", "--mcp-root=/srv/indexes");
        assertThat(roots.mcpRoots()).containsExactly(Path.of("/data"), Path.of("/srv/indexes"));
        assertThat(roots.mcpPin()).isFalse();

        Cli pinned = Cli.parse("--mcp", "--mcp-pin", "/data/index");
        assertThat(pinned.mcpPin()).isTrue();
        assertThat(pinned.mcpRoots()).isEmpty();
    }

    @Test
    void parsesEveryOption() throws Exception {
        Cli cli = Cli.parse(
                "--jar",
                "icu",
                "--no-default-jars",
                "--directory",
                "nio",
                "--no-reader",
                "--jar=my.jar",
                "/data/index");

        assertThat(cli.jars()).containsExactly(Path.of("icu"), Path.of("my.jar"));
        assertThat(cli.noDefaultJars()).isTrue();
        assertThat(cli.directory()).isEqualTo(DirectoryImpl.NIO);
        assertThat(cli.noReader()).isTrue();
        assertThat(cli.indexPath()).isEqualTo("/data/index");
        assertThat(cli.help()).isFalse();
        assertThat(cli.version()).isFalse();
    }

    @Test
    void parsesTheDownloadOfTheRuntimes() throws Exception {
        assertThat(Cli.parse("--download-runtimes", "--runtime", "lucene9")).satisfies(cli -> {
            assertThat(cli.downloadRuntimes()).isTrue();
            assertThat(cli.runtimes()).containsExactly("lucene9");
        });
        assertThat(Cli.parse().downloadRuntimes()).isFalse();
        assertThat(Cli.parse("--runtime=lucene5", "--download-runtimes", "--runtime", "lucene9", "--runtime", "lucene5")
                        .runtimes())
                .containsExactly("lucene5", "lucene9");
    }

    @Test
    void parsesTheMirrorsOfTheDownloadInOrder() throws Exception {
        String eu = "https://maven-central-eu.storage-download.googleapis.com/maven2/";
        String own = "https://maven.example.com/central";
        assertThat(Cli.parse(
                                "--download-runtimes",
                                "--runtime",
                                "lucene9",
                                "--download-url",
                                own,
                                "--download-url=" + eu,
                                "--download-url",
                                own)
                        .downloadUrls())
                .containsExactly(own, eu);
        assertThat(Cli.parse().downloadUrls()).isEmpty();
    }

    @Test
    void parsesTheTheme() throws Exception {
        assertThat(Cli.parse("--theme", "nord").theme()).isEqualTo("nord");
        // A theme of the user's own is known only once Main reads their folder (ADR 0096).
        assertThat(Cli.parse("--theme=solar", "/data/index").theme()).isEqualTo("solar");
        assertThat(Cli.parse().theme()).isNull();
    }

    @Test
    void parsesTheLanguage() throws Exception {
        assertThat(Cli.parse("--lang", "de").lang()).isEqualTo("de");
        // A language of the user's own is known only once Main reads their folder (ADR 0155 §8).
        assertThat(Cli.parse("--lang=fr-CA", "/data/index").lang()).isEqualTo("fr-CA");
        assertThat(Cli.parse().lang()).isNull();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "--rpc --lang de",
                "--mcp --lang de /data/index",
                "--convert c --to lucene10 --lang de idx",
                "--download-runtimes --runtime lucene9 --lang de",
                "--version --lang de",
            })
    void everyModeTakesTheLanguageAndOnlyTheTuiUsesIt(String arguments) throws Exception {
        // --mcp and --rpc ignore it (ADR 0155 §9), and the console's words stay English (§10).
        assertThat(Cli.parse(arguments.split(" ")).lang()).isEqualTo("de");
    }

    @Test
    void parsesTheServersInOrder() throws Exception {
        assertThat(Cli.parse("--server", "/opt/es", "--server=/opt/os/lib", "/data/shard")
                        .servers())
                .containsExactly(Path.of("/opt/es"), Path.of("/opt/os/lib"));
        assertThat(Cli.parse().servers()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"fs, FS", "mmap, MMAP", "nio, NIO"})
    void parsesTheDirectory(String name, DirectoryImpl directory) throws Exception {
        assertThat(Cli.parse("--directory", name).directory()).isEqualTo(directory);
        assertThat(Cli.parse("--directory=" + name).directory()).isEqualTo(directory);
    }

    @ParameterizedTest
    @ValueSource(strings = {"--version", "-V"})
    void parsesTheVersionFlag(String flag) throws Exception {
        assertThat(Cli.parse(flag, "/data/index").version()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"--help", "-h"})
    void parsesTheHelpFlag(String flag) throws Exception {
        assertThat(Cli.parse(flag).help()).isTrue();
    }

    @Test
    void takesAnIndexPathThatLooksLikeAnOptionAfterTheSeparator() throws Exception {
        assertThat(Cli.parse("--no-reader", "--", "--odd").indexPath()).isEqualTo("--odd");
        assertThat(Cli.parse("-").indexPath()).isEqualTo("-");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            # arguments                 | message
            --frobnicate                | unknown option '--frobnicate'
            -x                          | unknown option '-x'
            --jar                       | --jar needs a value <PATH>
            --directory                 | --directory needs a value <IMPL>
            --directory ram             | invalid value 'ram' for --directory <IMPL>
            --no-reader=yes             | --no-reader takes no value
            /a /b                       | unexpected argument '/b'
            --download-runtimes=yes     | --download-runtimes takes no value
            --download-runtimes         | --download-runtimes needs --runtime <FOLDER>; to choose runtimes, start leia and press D on its start screen
            --download-runtimes /a      | --download-runtimes takes no INDEX_PATH
            --download-runtimes --jar a | --download-runtimes takes no INDEX_PATH and none of --jar
            --download-runtimes --server /opt/es | --download-runtimes takes no INDEX_PATH and none of --jar, --server
            --server                    | --server needs a value <PATH>
            --no-reader --download-runtimes | --download-runtimes takes no INDEX_PATH
            --download-runtimes --directory nio | --download-runtimes takes no INDEX_PATH
            --download-runtimes --no-default-jars | --download-runtimes takes no INDEX_PATH
            --yes                       | unknown option '--yes'
            --download-runtimes --runtime lucene9 --yes | unknown option '--yes'
            --runtime lucene9           | --runtime goes only with --download-runtimes
            --download-runtimes --runtime lucene99 | invalid value 'lucene99' for --runtime <FOLDER>: possible values are lucene10, lucene9, lucene7, lucene5, lucene3
            --download-runtimes --runtime | --runtime needs a value <FOLDER>
            --theme                     | --theme needs a value <THEME>
            --download-url https://maven.example.com/ | --download-url goes only with --download-runtimes
            --download-url https://maven.example.com/ /a | --download-url goes only with --download-runtimes
            --download-runtimes --runtime lucene9 --download-url | --download-url needs a value <URL>
            --download-runtimes --runtime lucene9 --download-url http://maven.example.com/ | invalid value for --download-url <URL>: 'http://maven.example.com/' is http, which a proxy may rewrite; use https, or start leia with -Dleia.download.insecure=true
            --download-runtimes --runtime lucene9 --download-url maven.example.com | invalid value for --download-url <URL>: 'maven.example.com' is not an absolute URL
            --download-runtimes --runtime lucene9 --download-url ftp://maven.example.com/ | invalid value for --download-url <URL>: 'ftp://maven.example.com/' must be https
            --download-runtimes --runtime lucene9 --download-url https://maven.example.com/?a=b | invalid value for --download-url <URL>: 'https://maven.example.com/?a=b' has a query
            --download-runtimes --runtime lucene9 --download-url https://someone@maven.example.com/ | invalid value for --download-url <URL>: 'https://someone@maven.example.com/' holds credentials
            --download-runtimes --runtime lucene9 --download-url https://maven.example.com/ /a | --download-runtimes takes no INDEX_PATH
            --download-runtimes --runtime lucene9 --theme nord | --download-runtimes takes no INDEX_PATH and none of --jar, --server, --no-default-jars, --directory, --no-reader, --theme
            --mcp=yes                   | --mcp takes no value
            --mcp --no-reader /a        | --mcp takes none of --download-runtimes, --runtime, --theme, --no-reader
            --mcp --theme nord          | --mcp takes none of
            --mcp --runtime lucene9     | --mcp takes none of
            --mcp --download-runtimes --runtime lucene9 | --mcp takes none of
            --mcp-root /data /a         | --mcp-root and --mcp-pin go only with --mcp
            --mcp-pin /a                | --mcp-root and --mcp-pin go only with --mcp
            --mcp --mcp-root            | --mcp-root needs a value <PATH>
            --lang                      | --lang needs a value <CODE>
            --write-language            | --write-language needs a value <CODE>
            --write-language fr /a      | --write-language takes no INDEX_PATH and no other option but --lang
            --write-language fr --theme nord | --write-language takes no INDEX_PATH
            --write-language fr --rpc   | --write-language takes no INDEX_PATH
            --write-language fr --jar x | --write-language takes no INDEX_PATH
            --mcp --mcp-pin=yes /a      | --mcp-pin takes no value
            --mcp --mcp-pin             | --mcp-pin needs the INDEX_PATH to serve
            --mcp --mcp-pin --mcp-root /data /a | --mcp-pin takes no --mcp-root
            -j /opt/jdk                 | -j is taken by the leia script
            --java=/opt/jdk             | --java is taken by the leia script
            """)
    void rejectsAWrongCommandLine(String arguments, String message) {
        assertThatThrownBy(() -> Cli.parse(arguments.split(" ")))
                .isInstanceOf(Cli.UsageException.class)
                .hasMessageStartingWith(message);
    }

    @Test
    void helpNamesEveryOption() {
        assertThat(Cli.HELP_TEXT)
                .contains(
                        "--java <PATH>",
                        "--jar <PATH>",
                        "--no-default-jars",
                        "--directory <IMPL>",
                        "--no-reader",
                        "--download-runtimes",
                        "--runtime <FOLDER>",
                        "--download-url <URL>",
                        "-Dleia.download.insecure=true",
                        "--theme <THEME>",
                        "--lang <CODE>",
                        "--write-language <CODE>",
                        "LEIA_LANG",
                        "--mcp",
                        "--mcp-root <PATH>",
                        "--mcp-pin",
                        "--rpc",
                        "NO_COLOR",
                        "repo1.maven.org",
                        "SHA-256",
                        "-Djava.net.useSystemProxies=true",
                        "--version",
                        "--help",
                        "[INDEX_PATH]",
                        "leia.log",
                        "LEIA_OPTS");
    }

    @Test
    void helpSaysWhatTheRuntimesAreFor() {
        assertThat(Cli.HELP_TEXT).doesNotContain("--yes");
        assertThat(Cli.HELP_TEXT.replaceAll("\\s+", " "))
                .contains("a folder for each Lucene from 3.6 to 10 in the folder runtimes, are loaded")
                .contains("Each runtime is taken from the first folder runtimes that has it: the one beside"
                        + " leia.jar, if there is one, then $XDG_DATA_HOME/leia/runtimes")
                .contains("without them, an index opens only without a reader. D on the start screen downloads them")
                .contains("To choose runtimes instead, start leia and press D on its start screen");
    }

    @Test
    void parsesAConversion() throws Exception {
        Cli cli =
                Cli.parse("--convert", "/tmp/copy", "--to=lucene9", "--segments", "one", "--norms", "recompute", "idx");

        assertThat(cli.convert())
                .isEqualTo(new Cli.Convert(
                        Path.of("/tmp/copy"),
                        "lucene9",
                        io.github.mfuerstenau.leia.protocol.convert.ConvertSegments.ONE,
                        io.github.mfuerstenau.leia.protocol.convert.ConvertNorms.RECOMPUTE));
        assertThat(cli.indexPath()).isEqualTo("idx");
        assertThat(Cli.parse("--convert", "/tmp/copy", "--to", "lucene10", "idx")
                        .convert())
                .isEqualTo(new Cli.Convert(Path.of("/tmp/copy"), "lucene10", null, null));
    }

    @Test
    void refusesAConversionWithoutWhatItNeedsOrWithWhatItTakesNot() {
        assertThatThrownBy(() -> Cli.parse("--convert", "/tmp/copy", "idx"))
                .hasMessageContaining("--convert <DIR> needs --to <FOLDER> and the INDEX_PATH");
        assertThatThrownBy(() -> Cli.parse("--convert", "/tmp/copy", "--to", "lucene10"))
                .hasMessageContaining("needs --to <FOLDER> and the INDEX_PATH");
        assertThatThrownBy(() -> Cli.parse("--to", "lucene10", "idx"))
                .hasMessage("--to, --segments, --norms and --doc-values go only with --convert");
        assertThatThrownBy(() -> Cli.parse("--convert", "c", "--to", "lucene3", "idx"))
                .hasMessage("invalid value 'lucene3' for --to <FOLDER>: possible values are lucene10, lucene9,"
                        + " lucene7, lucene5");
        assertThatThrownBy(() -> Cli.parse("--convert", "c", "--to", "lucene10", "--segments", "two", "idx"))
                .hasMessageContaining("possible values are keep, one");
        assertThatThrownBy(() -> Cli.parse("--convert", "c", "--to", "lucene10", "--mcp", "idx"))
                .hasMessageContaining("--convert takes none of --mcp");
        assertThatThrownBy(() -> Cli.parse("--convert", "c", "--to", "lucene10", "--no-reader", "idx"))
                .hasMessageContaining("--convert takes none of");
    }

    @Test
    void parsesTheDocValuesToDeriveFromTheRight() throws Exception {
        Cli cli = Cli.parse(
                "--convert",
                "c",
                "--to",
                "lucene10",
                "--doc-values",
                "id:sorted",
                "--doc-values=price:int:price_dv",
                "--doc-values",
                "a:b:long",
                "--doc-values",
                "x:y:double:x_dv",
                "idx");

        assertThat(cli.convert().docValues())
                .containsExactly(
                        new ConvertDocValues("id", ConvertDocValuesKind.SORTED),
                        new ConvertDocValues("price", ConvertDocValuesKind.INT, "price_dv"),
                        new ConvertDocValues("a:b", ConvertDocValuesKind.LONG),
                        new ConvertDocValues("x:y", ConvertDocValuesKind.DOUBLE, "x_dv"));
    }

    @Test
    void refusesDocValuesOfNoKindOrWithoutAConversion() {
        for (String value : new String[] {"id", "id:text", ":sorted", "id:sorted:", "id:text:x"}) {
            assertThatThrownBy(() -> Cli.parse("--convert", "c", "--to", "lucene10", "--doc-values", value, "idx"))
                    .as(value)
                    .hasMessageStartingWith("invalid value '" + value + "' for --doc-values <FIELD>:<KIND>[:<NAME>]");
        }
        assertThatThrownBy(() -> Cli.parse("--doc-values", "id:sorted", "idx"))
                .hasMessage("--to, --segments, --norms and --doc-values go only with --convert");
    }
}
