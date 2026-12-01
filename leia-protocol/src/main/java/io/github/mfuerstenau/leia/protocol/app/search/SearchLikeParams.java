package io.github.mfuerstenau.leia.protocol.app.search;

/**
 * Params of {@code setSearchLike}.
 *
 * @param session the search screen's session
 * @param like the More-Like-This settings, whose fields are among the view's {@code likeFields}
 */
public record SearchLikeParams(long session, SearchLike like) {}
