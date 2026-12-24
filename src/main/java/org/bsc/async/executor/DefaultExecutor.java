package org.bsc.async.executor;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;

import static java.util.Objects.requireNonNullElse;

public enum DefaultExecutor {

    VIRTUAL_THREAD_PER_TASK(name -> {
        final AtomicLong idGenerator = new AtomicLong(0);

        ThreadFactory factory = Thread.ofVirtual()
                .name("%s[%d]".formatted(
                        requireNonNullElse(name, "AsyncGenerator"),
                        idGenerator.getAndIncrement()))
                .factory();
        return Executors.newThreadPerTaskExecutor(factory);

    }),
    PLATFORM_THREAD_PER_TASK(name -> {
        final AtomicLong idGenerator = new AtomicLong(0);

        return ( task ) ->
                new Thread(task, "%s[%d]".formatted( requireNonNullElse(name, "AsyncGenerator"), idGenerator.getAndIncrement()))
                        .start();
    });

    private final Function<String, Executor> executorFactory;

    DefaultExecutor(Function<String, Executor> executorFactory) {
        this.executorFactory = executorFactory;
    }

    public Executor withName(String name) {
        return executorFactory.apply(name);
    }

}
