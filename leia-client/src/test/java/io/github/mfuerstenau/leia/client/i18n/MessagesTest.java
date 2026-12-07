package io.github.mfuerstenau.leia.client.i18n;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.mfuerstenau.leia.i18n.Arg;
import io.github.mfuerstenau.leia.i18n.ArgKind;
import io.github.mfuerstenau.leia.i18n.Lang;
import io.github.mfuerstenau.leia.i18n.LocaleLoader;
import io.github.mfuerstenau.leia.i18n.Tr;
import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import io.github.mfuerstenau.leia.protocol.app.i18n.MessageArg;
import io.github.mfuerstenau.leia.protocol.app.i18n.MessageArgKind;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/** leia's words as messages, which a frontend renders in its language (ADR 0155 §6). */
class MessagesTest {

    private static final Tr GERMAN = LocaleLoader.bundled().tr(new Lang("de"));

    @Test
    void aMessageCarriesItsKeyItsArgumentsAndItsEnglish() {
        Message message = Messages.of("client-failure", Arg.text("failure", "internal"), Arg.text("cause", "boom"));

        assertThat(message.key()).isEqualTo("client-failure");
        assertThat(message.args())
                .containsExactly(
                        new MessageArg("failure", MessageArgKind.TEXT, "internal"),
                        new MessageArg("cause", MessageArgKind.TEXT, "boom"));
        assertThat(message.fallback()).isEqualTo("Internal error: boom");
    }

    @Test
    void aFrontendRendersItInItsLanguage() {
        Message message = Messages.of("client-failure", Arg.text("failure", "internal"), Arg.text("cause", "boom"));

        assertThat(Messages.render(GERMAN, message)).isEqualTo("Interner Fehler: boom");
        assertThat(Messages.english(message)).isEqualTo("Internal error: boom");
    }

    @Test
    void aKeyThatNoLanguageHasRendersAsItsFallback() {
        Message message = new Message("client-from-a-newer-leia", List.of(), "Something new");

        assertThat(Messages.render(GERMAN, message)).isEqualTo("Something new");
    }

    @Test
    void theArgumentsGoBackAsTheyCame() {
        List<Arg> args = List.of(
                Arg.text("t", "x"),
                Arg.number("n", 2048),
                Arg.size("s", 1280),
                Arg.date("d", 0),
                Arg.key("k", "client-error-corrupt-index"));

        assertThat(Messages.args(Messages.of("client-verbatim", Arg.text("text", "a"))))
                .containsExactly(Arg.text("text", "a"));
        assertThat(args.stream().map(Messages::arg).map(Messages::arg)).containsExactlyElementsOf(args);
    }

    @Test
    void theKindsAreLeiaI18nsKinds() {
        assertThat(Arrays.stream(MessageArgKind.values()).map(Enum::name))
                .containsExactlyElementsOf(
                        Arrays.stream(ArgKind.values()).map(Enum::name).toList());
    }

    @Test
    void verbatimTextIsShownAsItIs() {
        Message message = Messages.verbatim("read past EOF: {$x} 1000");

        assertThat(message.fallback()).isEqualTo("read past EOF: {$x} 1000");
        assertThat(Messages.render(GERMAN, message)).isEqualTo("read past EOF: {$x} 1000");
    }

    @Test
    void anExceptionWithWordsGivesThem() {
        Message words = Messages.verbatim("worded");

        assertThat(Messages.of(new InvalidInput(words))).isEqualTo(words);
        assertThat(new InvalidInput(words)).hasMessage("worded");
        assertThat(Messages.of(new IllegalArgumentException("plain"))).isEqualTo(Messages.verbatim("plain"));
        assertThat(Messages.of(new IllegalArgumentException())).isEqualTo(Messages.verbatim("null"));
    }

    @Test
    void aKeyThatEnglishLacksFailsTheTests() {
        assertThatThrownBy(() -> Messages.of("client-no-such-key")).isInstanceOf(AssertionError.class);
    }

    @Test
    void anArgumentMissingFailsTheTests() {
        assertThatThrownBy(() -> Messages.of("client-verbatim")).isInstanceOf(AssertionError.class);
    }
}
