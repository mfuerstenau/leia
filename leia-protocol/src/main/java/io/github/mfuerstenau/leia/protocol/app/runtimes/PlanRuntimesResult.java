package io.github.mfuerstenau.leia.protocol.app.runtimes;

import io.github.mfuerstenau.leia.protocol.app.i18n.Message;
import java.util.List;

/**
 * Result of {@code planRuntimes}: what an install would do. Nothing is written or downloaded.
 *
 * @param runtimesDir the folder the runtimes are installed into
 * @param runtimes the plan of each runtime to offer, in the order asked for
 * @param present the plan of each runtime that is there, in the order asked for
 * @param unused what {@code runtimes/} holds that no runtime lists (ADR 0133)
 * @param mirrors the mirrors the install tries, in order (ADR 0124)
 * @param mirrorProblems the mirrors that were left out, and why, such as a bad line of a {@code
 *     mirrors} file
 */
public record PlanRuntimesResult(
        String runtimesDir,
        List<RuntimePlanInfo> runtimes,
        List<RuntimePlanInfo> present,
        List<UnusedFile> unused,
        List<MirrorInfo> mirrors,
        List<Message> mirrorProblems) {}
