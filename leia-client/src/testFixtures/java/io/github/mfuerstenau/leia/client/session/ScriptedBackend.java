package io.github.mfuerstenau.leia.client.session;

import io.github.mfuerstenau.leia.protocol.Backend;
import io.github.mfuerstenau.leia.protocol.RpcMethod;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/**
 * A server whose calls a test answers: each call is kept with its future, which the test completes,
 * unless an answer was given for its method beforehand.
 */
public final class ScriptedBackend implements Backend {

    /** A call made, with the future its caller waits for. */
    public record Call(RpcMethod<?, ?> method, Object params, CompletableFuture<Object> future) {

        /** Answers the call with {@code result}. */
        public void complete(Object result) {
            future.complete(result);
        }

        /** Fails the call with {@code failure}. */
        public void fail(Throwable failure) {
            future.completeExceptionally(failure);
        }
    }

    private final List<Call> calls = new ArrayList<>();
    private final Map<RpcMethod<?, ?>, Function<Object, Object>> answers = new HashMap<>();

    /** Answers every call of {@code method} at once, with {@code answer} of its params. */
    public synchronized <P, R> void answer(RpcMethod<P, R> method, Function<P, R> answer) {
        @SuppressWarnings("unchecked")
        Function<Object, Object> any = params -> answer.apply((P) params);
        answers.put(method, any);
    }

    /** Answers no call of {@code method} at once from now on: the test completes each. */
    public synchronized void unanswered(RpcMethod<?, ?> method) {
        answers.remove(method);
    }

    @Override
    public <P, R> CompletableFuture<R> call(RpcMethod<P, R> method, P params) {
        CompletableFuture<Object> future = new CompletableFuture<>();
        Function<Object, Object> answer;
        synchronized (this) {
            calls.add(new Call(method, params, future));
            answer = answers.get(method);
        }
        if (answer != null) {
            future.complete(answer.apply(params));
        }
        @SuppressWarnings("unchecked")
        CompletableFuture<R> typed = (CompletableFuture<R>) future;
        return typed;
    }

    /** Every call so far. */
    public synchronized List<Call> calls() {
        return List.copyOf(calls);
    }

    /** The names of every call so far, in order. */
    public synchronized List<String> names() {
        return calls.stream().map(call -> call.method().name()).toList();
    }

    /** The calls of {@code method} so far. */
    public synchronized List<Call> calls(RpcMethod<?, ?> method) {
        return calls.stream().filter(call -> call.method().equals(method)).toList();
    }

    /** The last call of {@code method}, which must have been made. */
    public synchronized Call last(RpcMethod<?, ?> method) {
        List<Call> made = calls(method);
        if (made.isEmpty()) {
            throw new AssertionError("No call of " + method.name() + " in " + names());
        }
        return made.getLast();
    }

    /** The calls of {@code method} whose future isn't complete. */
    public synchronized List<Call> pending(RpcMethod<?, ?> method) {
        return calls(method).stream().filter(call -> !call.future().isDone()).toList();
    }

    /** Forgets the calls so far. */
    public synchronized void clear() {
        calls.clear();
    }
}
