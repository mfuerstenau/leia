package io.github.mfuerstenau.leia.i18n;

import io.github.mfuerstenau.leia.i18n.Ftl.Element;
import io.github.mfuerstenau.leia.i18n.Ftl.Expression;
import io.github.mfuerstenau.leia.i18n.Ftl.FunctionReference;
import io.github.mfuerstenau.leia.i18n.Ftl.Message;
import io.github.mfuerstenau.leia.i18n.Ftl.MessageReference;
import io.github.mfuerstenau.leia.i18n.Ftl.Nested;
import io.github.mfuerstenau.leia.i18n.Ftl.NumberLiteral;
import io.github.mfuerstenau.leia.i18n.Ftl.Pattern;
import io.github.mfuerstenau.leia.i18n.Ftl.Placeable;
import io.github.mfuerstenau.leia.i18n.Ftl.Resource;
import io.github.mfuerstenau.leia.i18n.Ftl.Select;
import io.github.mfuerstenau.leia.i18n.Ftl.StringLiteral;
import io.github.mfuerstenau.leia.i18n.Ftl.Term;
import io.github.mfuerstenau.leia.i18n.Ftl.TermReference;
import io.github.mfuerstenau.leia.i18n.Ftl.Text;
import io.github.mfuerstenau.leia.i18n.Ftl.VariableReference;
import io.github.mfuerstenau.leia.i18n.Ftl.Variant;
import java.io.Serial;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The parser of leia's subset of Fluent (ADR 0155 §3), in two steps per entry:
 *
 * <ol>
 *   <li>Fluent's grammar, ported from the structure of {@code fluent-syntax} 0.12's parser, so that what
 *       it reads as Junk is broken here too, with the line where its Junk starts: the entry's;
 *   <li>the subset's own checks, in this order: the id twice, an attribute twice, the patterns (the value,
 *       then each attribute, each in document order), then a {@code language-plural-*} as a rule.
 * </ol>
 *
 * <p>The first problem breaks the file whole. leia-egui's {@code src/i18n/parse.rs} is the same parser in
 * Rust; the fixture {@code i18n-cases.json} keeps the two alike.
 */
final class FtlParser {

    /** The prefix of a plural rule's message in {@code language.ftl} (ADR 0155 §5). */
    static final String PLURAL_PREFIX = "language-plural-";

    private final String source;
    private final int length;
    private int ptr;

    private FtlParser(String source) {
        this.source = source;
        this.length = source.length();
    }

    /** The resource of a file's text, or why the file is broken. */
    static Resource parse(String text) throws FtlException {
        String source = text.startsWith("﻿") ? text.substring(1) : text;
        return new FtlParser(source.replace("\r\n", "\n")).resource();
    }

    private Resource resource() throws FtlException {
        Map<String, Message> messages = new LinkedHashMap<>();
        Map<String, Term> terms = new LinkedHashMap<>();
        skipBlankBlock();
        while (ptr < length) {
            int entryStart = ptr;
            Reason refused;
            try {
                refused = entry(messages, terms);
            } catch (Junk junk) {
                throw new FtlException(line(entryStart), junk.reason);
            }
            if (refused != null) {
                throw new FtlException(line(entryStart), refused);
            }
            skipBlankBlock();
        }
        return new Resource(messages, terms);
    }

    /** Parses an entry, and adds it unless the subset refuses it: then the reason. */
    private @Nullable Reason entry(Map<String, Message> messages, Map<String, Term> terms) {
        int c = peek();
        if (c == '#') {
            comment();
            return null;
        }
        boolean term = c == '-';
        if (term) {
            ptr++;
        }
        String id = identifier();
        skipBlankInline();
        expect('=');
        if (term) {
            skipBlankInline();
        }
        Pattern value = pattern();
        skipBlankBlock();
        List<Map.Entry<String, Pattern>> attributes = attributes();
        if (value == null && (term || attributes.isEmpty())) {
            throw new Junk(Reason.SYNTAX);
        }
        if (term ? terms.containsKey(id) : messages.containsKey(id)) {
            return Reason.DUPLICATE;
        }
        Map<String, Pattern> named = new LinkedHashMap<>();
        for (Map.Entry<String, Pattern> attribute : attributes) {
            if (named.putIfAbsent(attribute.getKey(), attribute.getValue()) != null) {
                return Reason.DUPLICATE;
            }
        }
        Reason refused = value == null ? null : Subset.check(value);
        for (Pattern pattern : named.values()) {
            if (refused == null) {
                refused = Subset.check(pattern);
            }
        }
        if (refused == null && !term && id.startsWith(PLURAL_PREFIX)) {
            refused = Subset.checkPluralRule(id.substring(PLURAL_PREFIX.length()), value);
        }
        if (refused != null) {
            return refused;
        }
        if (term) {
            // Checked above: a term without a value is Junk.
            terms.put(id, new Term(id, Objects.requireNonNull(value)));
        } else {
            messages.put(id, new Message(id, value, Collections.unmodifiableMap(named)));
        }
        return null;
    }

    private void comment() {
        int level = 0;
        boolean first = true;
        while (ptr < length) {
            int lineStart = ptr;
            int lineLevel = 0;
            while (lineLevel < 3 && peek() == '#') {
                ptr++;
                lineLevel++;
            }
            if (lineLevel == 0 || (level != 0 && lineLevel != level)) {
                ptr = lineStart;
                return;
            }
            level = lineLevel;
            if (ptr == length) {
                return;
            }
            if (peek() != '\n') {
                if (peek() != ' ') {
                    if (first) {
                        throw new Junk(Reason.SYNTAX);
                    }
                    ptr = lineStart;
                    return;
                }
                while (ptr < length && peek() != '\n') {
                    ptr++;
                }
            }
            first = false;
            skipEol();
        }
    }

    private List<Map.Entry<String, Pattern>> attributes() {
        List<Map.Entry<String, Pattern>> attributes = new ArrayList<>();
        while (true) {
            int lineStart = ptr;
            skipBlankInline();
            if (!take('.')) {
                ptr = lineStart;
                return attributes;
            }
            try {
                String id = identifier();
                skipBlankInline();
                expect('=');
                Pattern value = pattern();
                if (value == null) {
                    throw new Junk(Reason.SYNTAX);
                }
                attributes.add(Map.entry(id, value));
            } catch (Junk junk) {
                // As Fluent does: the attribute's line then starts an entry of its own, which is Junk.
                ptr = lineStart;
                return attributes;
            }
        }
    }

    /** The role of a text element in its pattern, which the dedent depends on. */
    private enum Role {
        INITIAL_LINE_START,
        LINE_START,
        CONTINUATION,
    }

    /** A text element before the dedent: where it is in the source, and its indent. */
    private record TextSlice(int start, int end, int indent, Role role) {}

    private @Nullable Pattern pattern() {
        List<Object> elements = new ArrayList<>();
        int lastNonBlank = -1;
        int commonIndent = -1;
        skipBlankInline();
        Role role;
        if (skipEol()) {
            skipBlankBlock();
            role = Role.LINE_START;
        } else {
            role = Role.INITIAL_LINE_START;
        }
        while (ptr < length) {
            if (take('{')) {
                if (role == Role.LINE_START) {
                    commonIndent = 0;
                }
                Expression expression = placeable();
                lastNonBlank = elements.size();
                elements.add(expression);
                role = Role.CONTINUATION;
                continue;
            }
            int sliceStart = ptr;
            int indent = 0;
            if (role == Role.LINE_START) {
                indent = skipBlankInline();
                if (ptr >= length) {
                    break;
                }
                int b = peek();
                if (indent == 0) {
                    if (b != '\r' && b != '\n') {
                        break;
                    }
                } else if (b == '.' || b == '}' || b == '[' || b == '*') {
                    ptr = sliceStart;
                    break;
                }
            }
            int start = ptr;
            int stop = start;
            while (stop < length && "\n{}".indexOf(source.charAt(stop)) < 0) {
                stop++;
            }
            if (stop < length && source.charAt(stop) == '}') {
                throw new Junk(Reason.SYNTAX);
            }
            boolean blank = true;
            for (int i = start; i < stop; i++) {
                if (source.charAt(i) != ' ') {
                    blank = false;
                    break;
                }
            }
            boolean lineFeed = stop < length && source.charAt(stop) == '\n';
            int end = lineFeed ? stop + 1 : stop;
            ptr = end;
            if (start != end) {
                if (role == Role.LINE_START && !blank) {
                    commonIndent = commonIndent < 0 ? indent : Math.min(commonIndent, indent);
                }
                if (role != Role.LINE_START || !blank || lineFeed) {
                    if (!blank) {
                        lastNonBlank = elements.size();
                    }
                    elements.add(new TextSlice(sliceStart, end, indent, role));
                }
            }
            role = lineFeed ? Role.LINE_START : Role.CONTINUATION;
        }
        if (lastNonBlank < 0) {
            return null;
        }
        List<Element> pattern = new ArrayList<>();
        for (int i = 0; i <= lastNonBlank; i++) {
            if (elements.get(i) instanceof TextSlice(int start, int end, int indent, Role sliceRole)) {
                int from = sliceRole == Role.LINE_START
                        ? start + (commonIndent < 0 ? indent : Math.min(indent, commonIndent))
                        : start;
                String value = source.substring(from, end);
                if (i == lastNonBlank) {
                    value = trimEnd(value);
                }
                pattern.add(new Text(value));
            } else {
                pattern.add(new Placeable((Expression) elements.get(i)));
            }
        }
        return new Pattern(List.copyOf(pattern));
    }

    private static String trimEnd(String value) {
        int end = value.length();
        while (end > 0 && " \r\n".indexOf(value.charAt(end - 1)) >= 0) {
            end--;
        }
        return value.substring(0, end);
    }

    private Expression placeable() {
        skipBlank();
        Expression expression = expression();
        skipBlankInline();
        expect('}');
        if (expression instanceof TermReference reference && reference.attribute() != null) {
            throw new Junk(Reason.TERM_ATTRIBUTE);
        }
        return expression;
    }

    private Expression expression() {
        Expression expression = inlineExpression(false);
        skipBlank();
        if (peek() != '-' || peekAt(ptr + 1) != '>') {
            if (expression instanceof TermReference reference && reference.attribute() != null) {
                throw new Junk(Reason.TERM_ATTRIBUTE);
            }
            return expression;
        }
        switch (expression) {
            case MessageReference _ -> throw new Junk(Reason.SELECTOR);
            case TermReference reference when reference.attribute() == null -> throw new Junk(Reason.SELECTOR);
            case Nested _ -> throw new Junk(Reason.SELECTOR);
            default -> {}
        }
        ptr += 2;
        skipBlankInline();
        if (!skipEol()) {
            throw new Junk(Reason.SYNTAX);
        }
        skipBlank();
        return new Select(expression, variants());
    }

    private Expression inlineExpression(boolean onlyLiteral) {
        int c = peek();
        if (c == '"') {
            ptr++;
            int start = ptr;
            while (ptr < length) {
                char b = source.charAt(ptr);
                if (b == '\\') {
                    int next = peekAt(ptr + 1);
                    if (next == '\\' || next == '{' || next == '"') {
                        ptr += 2;
                    } else if (next == 'u') {
                        ptr += 2;
                        skipHex(4);
                    } else if (next == 'U') {
                        ptr += 2;
                        skipHex(6);
                    } else {
                        throw new Junk(Reason.SYNTAX);
                    }
                } else if (b == '"') {
                    break;
                } else if (b == '\n') {
                    throw new Junk(Reason.SYNTAX);
                } else {
                    ptr++;
                }
            }
            expect('"');
            return new StringLiteral(source.substring(start, ptr - 1));
        }
        if (isDigit(c)) {
            return new NumberLiteral(numberLiteral());
        }
        if (c == '-' && !onlyLiteral) {
            ptr++;
            if (isAlpha(peek())) {
                String id = identifier();
                String attribute = attributeAccessor();
                boolean arguments = callArguments();
                return new TermReference(id, attribute, arguments);
            }
            ptr--;
            return new NumberLiteral(numberLiteral());
        }
        if (c == '$' && !onlyLiteral) {
            ptr++;
            return new VariableReference(identifier());
        }
        if (isAlpha(c)) {
            String id = identifier();
            if (callArguments()) {
                if (!isCallee(id)) {
                    throw new Junk(Reason.FUNCTION);
                }
                return new FunctionReference(id);
            }
            return new MessageReference(id, attributeAccessor());
        }
        if (c == '{' && !onlyLiteral) {
            ptr++;
            return new Nested(placeable());
        }
        throw new Junk(Reason.SYNTAX);
    }

    /** Fluent's call arguments, if any, parsed only to find their end: the subset refuses every call. */
    private boolean callArguments() {
        skipBlank();
        if (!take('(')) {
            return false;
        }
        Set<String> named = new HashSet<>();
        skipBlank();
        while (ptr < length) {
            if (peek() == ')') {
                break;
            }
            Expression argument = inlineExpression(false);
            boolean isNamed = false;
            if (argument instanceof MessageReference reference && reference.attribute() == null) {
                String id = reference.id();
                skipBlank();
                if (peek() == ':') {
                    if (!named.add(id)) {
                        throw new Junk(Reason.SYNTAX);
                    }
                    ptr++;
                    skipBlank();
                    inlineExpression(true);
                    isNamed = true;
                }
            }
            if (!isNamed && !named.isEmpty()) {
                throw new Junk(Reason.SYNTAX);
            }
            skipBlank();
            take(',');
            skipBlank();
        }
        expect(')');
        return true;
    }

    private List<Variant> variants() {
        List<Variant> variants = new ArrayList<>();
        boolean hasDefault = false;
        while (true) {
            boolean fallback = take('*');
            if (fallback) {
                if (hasDefault) {
                    throw new Junk(Reason.NO_DEFAULT);
                }
                hasDefault = true;
            }
            if (!take('[')) {
                break;
            }
            skipBlank();
            int c = peek();
            boolean number = isDigit(c) || c == '-';
            String key = number ? numberLiteral() : identifier();
            skipBlank();
            expect(']');
            Pattern value = pattern();
            if (value == null) {
                throw new Junk(Reason.SYNTAX);
            }
            variants.add(new Variant(key, number, value, fallback));
            skipBlank();
        }
        if (!hasDefault) {
            throw new Junk(Reason.NO_DEFAULT);
        }
        return List.copyOf(variants);
    }

    private String numberLiteral() {
        int start = ptr;
        take('-');
        skipDigits();
        if (take('.')) {
            skipDigits();
        }
        return source.substring(start, ptr);
    }

    private void skipDigits() {
        int start = ptr;
        while (isDigit(peek())) {
            ptr++;
        }
        if (start == ptr) {
            throw new Junk(Reason.SYNTAX);
        }
    }

    private void skipHex(int count) {
        for (int i = 0; i < count; i++) {
            int c = peek();
            if (!isDigit(c) && !(c >= 'a' && c <= 'f') && !(c >= 'A' && c <= 'F')) {
                throw new Junk(Reason.SYNTAX);
            }
            ptr++;
        }
    }

    private @Nullable String attributeAccessor() {
        return take('.') ? identifier() : null;
    }

    private String identifier() {
        if (!isAlpha(peek())) {
            throw new Junk(Reason.SYNTAX);
        }
        int start = ptr;
        ptr++;
        while (isAlpha(peek()) || isDigit(peek()) || peek() == '-' || peek() == '_') {
            ptr++;
        }
        return source.substring(start, ptr);
    }

    private static boolean isCallee(String id) {
        for (int i = 0; i < id.length(); i++) {
            char c = id.charAt(i);
            if (!((c >= 'A' && c <= 'Z') || isDigit(c) || c == '_' || c == '-')) {
                return false;
            }
        }
        return true;
    }

    private void expect(char c) {
        if (!take(c)) {
            throw new Junk(Reason.SYNTAX);
        }
    }

    private boolean take(char c) {
        if (peek() == c) {
            ptr++;
            return true;
        }
        return false;
    }

    private int peek() {
        return peekAt(ptr);
    }

    private int peekAt(int at) {
        return at < length ? source.charAt(at) : -1;
    }

    private boolean skipEol() {
        return take('\n');
    }

    private int skipBlankInline() {
        int start = ptr;
        while (peek() == ' ') {
            ptr++;
        }
        return ptr - start;
    }

    private void skipBlankBlock() {
        while (true) {
            int start = ptr;
            skipBlankInline();
            if (!skipEol()) {
                ptr = start;
                return;
            }
        }
    }

    private void skipBlank() {
        while (peek() == ' ' || peek() == '\n') {
            ptr++;
        }
    }

    private int line(int offset) {
        int line = 1;
        for (int i = 0; i < offset; i++) {
            if (source.charAt(i) == '\n') {
                line++;
            }
        }
        return line;
    }

    private static boolean isAlpha(int c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
    }

    private static boolean isDigit(int c) {
        return c >= '0' && c <= '9';
    }

    /** What Fluent reads as Junk: the entry is broken, for the reason given. */
    private static final class Junk extends RuntimeException {

        @Serial
        private static final long serialVersionUID = 1L;

        private final Reason reason;

        Junk(Reason reason) {
            super(reason.name(), null, false, false);
            this.reason = reason;
        }
    }
}
