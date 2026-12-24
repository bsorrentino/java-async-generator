package org.bsc.async;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.*;
import java.util.stream.Collectors;

import static java.util.Arrays.asList;
import static java.util.Optional.ofNullable;
import static org.bsc.async.AsyncGenerator.IsCancellable.CANCELLED;
import static org.junit.jupiter.api.Assertions.*;

public class AsyncGeneratorTest {


    @Test
    public void asyncGeneratorForEachTest() throws Exception {
        final List<String> data = List.of("e1", "e2", "e3", "e4", "e5");
        final AsyncGenerator<String> it = AsyncGenerator.from(data.iterator());

        List<String> forEachResult = new ArrayList<>();
        it.forEachAsync(forEachResult::add).thenAccept(t -> {
            System.out.println("Finished forEach");
        }).join();

        List<String> iterationResult = new ArrayList<>();
        for (String i : it) {
            iterationResult.add(i);
            System.out.println(i);
        }
        System.out.println("Finished iteration");

        assertEquals(data.size(), forEachResult.size());
        assertIterableEquals(data, forEachResult);
        assertEquals(0, iterationResult.size());
    }

    @Test
    public void asyncGeneratorForEachCancelTest() throws Exception {
        final var data = List.of("e1", "e2", "e3", "e4", "e5", "e6", "e7", "e8", "e9", "e10");
        final var it = AsyncGenerator.from(data.iterator());
        final var stepsBeforeInterruption = new CountDownLatch(4);

        try( final var cancellableIt = it) {

            CompletableFuture.runAsync(() -> {
                try {
                    stepsBeforeInterruption.await();
                    System.out.printf("cancellation invoked on thread[%s]\n", Thread.currentThread().getName());
                    cancellableIt.cancel(true);
                } catch (InterruptedException e) {
                    throw new RuntimeException(e);
                }
            });

            List<String> forEachResult = new ArrayList<>();
            var futureResult = cancellableIt.forEachAsync(value -> {
                try {
                    System.out.printf("adding element: %s on thread[%s]\n", value, Thread.currentThread().getName());
                    stepsBeforeInterruption.countDown();
                    Thread.sleep(500);
                    forEachResult.add(value);
                    System.out.printf("added element: %s\n", value);
                } catch (InterruptedException e) {
                    System.err.printf("interrupted on : %s\n", value);
                    Thread.currentThread().interrupt();
                    throw new CompletionException(e);
                }
            }).exceptionally(throwable -> {
                assertInstanceOf(InterruptedException.class, throwable.getCause());
                return CANCELLED;
            });

            var result = futureResult.get(5, TimeUnit.SECONDS);

            assertNotNull(result);
            assertEquals(CANCELLED, result);
            assertEquals(3, forEachResult.size());
            assertIterableEquals(data.subList(0, 3), forEachResult);
        }
    }

    @Test
    public void asyncGeneratorIteratorCancelTest() throws Exception {

        final var data = List.of("e1", "e2", "e3", "e4", "e5", "e6", "e7", "e8", "e9", "e10");
        final var it = AsyncGenerator.from(data.iterator());
        final var stepsBeforeInterruption = new CountDownLatch(5);
        try(final var cancellableIt = it) {

            CompletableFuture.runAsync(() -> {
                try {
                    stepsBeforeInterruption.await();
                    System.out.printf("cancellation invoked on thread[%s]\n", Thread.currentThread().getName());
                    cancellableIt.cancel(true);
                } catch (InterruptedException e) {
                    throw new RuntimeException(e);
                }
            });

            final var iteratorResult = new ArrayList<String>();

            for (String value : cancellableIt) {
                try {
                    System.out.printf("adding element: %s on thread[%s]\n", value, Thread.currentThread().getName());
                    stepsBeforeInterruption.countDown();
                    Thread.sleep(500);
                    iteratorResult.add(value);
                    System.out.printf("added element: %s\n", value);
                } catch (InterruptedException e) {
                    System.err.printf("interrupted on : %s\n", value);
                    Thread.currentThread().interrupt();
                    throw new CompletionException(e);
                }
            }
            assertNotEquals(data.size(), iteratorResult.size());
        }
    }


    @Test
    public void asyncGeneratorReduceAsyncTest() throws Exception {
        final List<String> data = List.of("a1", "b2", "c3", "d4", "e1");
        final AsyncGenerator<String> it = AsyncGenerator.from(data.iterator());

        var forEachResult = it.map(s -> s + "0")
                .reduceAsync(new ArrayList<>(), (result, v) -> {
                    System.out.printf("add element: %s - thread[%s]%n", v, Thread.currentThread().getName());
                    result.add(v);
                    return result;
                }).join();

        System.out.printf("Finished iteration - Thread[%s]%n", Thread.currentThread().getName());

        assertEquals(data.size(), forEachResult.size());
        assertIterableEquals(asList("a10", "b20", "c30", "d40", "e10"), forEachResult);
    }

    @Test
    public void  asyncGeneratorCompletableFutureCancelTest() throws Exception {

        final var data = List.of(1, 2, 3, 4, 5);

        final var taskIt = AsyncGenerator.from(data.iterator())
                .flatMap( v -> Task.async(v, Duration.ofMillis(1000)) );

        try( final var it = taskIt ) {

        CompletableFuture.runAsync(() -> {
            try {
                Thread.sleep(2000);
                System.out.println("cancellation invoked");
                var cancelled = it.cancel(false);
                assertTrue(cancelled);
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
        });

        final var value = it.toCompletableFuture()
                .exceptionally( ex -> ( ex.getCause() instanceof CancellationException ) ? CANCELLED : null )
                .join();

        assertNotNull( value );
        assertEquals(CANCELLED, value);
        assertTrue(it.isCancelled() );
        }
    }

    @Test
    public void asyncGeneratorCompletableFutureTest() throws Exception {
        final var data = List.of(1, 2, 3, 4, 5);

        final AsyncGenerator<String> it = AsyncGenerator.from(data.iterator())
                .flatMap(Task::sync);

        var futureResult = it.toCompletableFuture();

        System.out.printf("Finished iteration - Thread[%s]%n", Thread.currentThread().getName());

        final var result = futureResult.join();
        assertNull( result );
        // assertEquals(data.size(), futureResult.get().size());
        // assertIterableEquals(asList("a10", "b20", "c30", "d40", "e10"), forEachResult);
    }

    @Test
    public void asyncGeneratorCompletableFutureAsyncTest() throws Exception {
        final var data = List.of(1, 2, 3, 4, 5);

        final AsyncGenerator<String> it = AsyncGenerator.from(data.iterator())
                .flatMap(Task::sync);

        var futureResult = it.toCompletableFutureAsync();

        System.out.printf("Finished iteration - Thread[%s]%n", Thread.currentThread().getName());

        final var result = futureResult.join();
        assertNull( result );
        // assertEquals(data.size(), futureResult.get().size());
        // assertIterableEquals(asList("a10", "b20", "c30", "d40", "e10"), forEachResult);
    }


    @Test
    public void asyncGeneratorFlatMapTest() throws Exception {
        final var data = List.of(1, 2, 3, 4, 5);

        final AsyncGenerator<String> it = AsyncGenerator.from(data.iterator())
                .flatMap(index -> Task.async(index, Duration.ofMillis(500)));

        List<String> forEachResult = new ArrayList<>();
        it.forEachAsync(forEachResult::add).thenAccept(t -> {
            System.out.println("Finished forEach " + t);
        }).join();

        List<String> iterationResult = new ArrayList<>();
        for (String i : it) {
            iterationResult.add(i);
            System.out.println(i);
        }
        System.out.println("Finished iteration");


        assertEquals(data.size(), forEachResult.size());
        List<String> expected = data.stream().map(index -> "e" + index).collect(Collectors.toList());
        assertIterableEquals(expected, forEachResult);
        assertEquals(0, iterationResult.size());
    }

    @Test
    public void asyncGeneratorIteratorTest() throws Exception {

        final var data = List.of("e1", "e2", "e3", "e4", "e5");
        final AsyncGenerator<String> it = AsyncGenerator.from(data.iterator());

        List<String> iterationResult = new ArrayList<>();
        for (String i : it) {
            iterationResult.add(i);
            System.out.println(i);
        }
        System.out.println("Finished iteration " + iterationResult);

        List<String> forEachResult = new ArrayList<>();
        it.forEachAsync(forEachResult::add).thenAccept(t -> {
            System.out.println("Finished forEach");
        }).join();

        assertEquals(data.size(), iterationResult.size());
        assertIterableEquals(data, iterationResult);
        assertEquals(0, forEachResult.size());
    }

    @Test
    public void asyncGeneratorStreamTest() throws Exception {

        final var data = List.of("e1", "e2", "e3", "e4", "e5");
        final AsyncGenerator<String> it = AsyncGenerator.from(data.iterator());
        List<String> iterationResult = it.stream().collect(Collectors.toList());
        System.out.println("Finished iteration " + iterationResult);

        List<String> forEachResult = new ArrayList<>();
        it.forEachAsync(forEachResult::add).thenAccept(t -> {
            System.out.println("Finished forEach");
        }).join();

        assertEquals(data.size(), iterationResult.size());
        assertIterableEquals(data, iterationResult);
        assertEquals(0, forEachResult.size());
    }

    static class NestedAsyncGenerator extends AsyncGenerator.Base<String> {
        int index = -1;
        final List<String> data = asList("e1", "e2", "e3", null, "e4", "e5", "e6", "e7");
        final List<String> nestedData = asList("n1", "n2", "n3", "n4", "n5");

        @Override
        public Data<String> next() {

            ++index;
            if (index >= data.size()) {
                index = -1;
                return Data.done(data.size() - 1);
            }
            if (index == 3) {
                return Data.composeWith(
                        AsyncGenerator.from(nestedData.iterator()),
                        (v) -> {
                            System.out.println("Nested done ");
                            assertNull(v);
                        });
            }

            return Data.of(data.get(index));
        }
    }

    @Test
    public void asyncEmbedGeneratorToCompletableFuTest() throws Exception {
        final var it = new AsyncGenerator.WithEmbed<>(new NestedAsyncGenerator());

        var result = it.toCompletableFuture().join();
        assertNotNull(result);
        assertEquals(7, result);

        result = it.toCompletableFutureAsync().join();
        assertNotNull(result);
        assertEquals(7, result);

    }

    @Test
    public void asyncEmbedGeneratorReduceTest() throws Exception {
        final var expected = List.of("e1", "e2", "e3", "n1", "n2", "n3", "n4", "n5", "e4", "e5", "e6", "e7");
        final var it = new AsyncGenerator.WithEmbed<>(new NestedAsyncGenerator());


        var result = it.reduce(new ArrayList<>(), (list, value) -> {
            list.add(value);
            return list;
        }).join();
        assertNotNull(result);
        assertEquals(expected, result);

        result = it.reduceAsync(new ArrayList<>(), (list, value) -> {
            list.add(value);
            return list;
        }).join();
        assertNotNull(result);
        assertEquals(expected, result);

        final var reduceResult = it.reduce( ( a, b ) -> b ).join();

        assertNotNull(reduceResult);
        assertEquals("e7", reduceResult.result());
        assertEquals(7, reduceResult.resultValue());


    }

    @Test
    public void asyncEmbedGeneratorForEachAsyncTest() throws Exception {
        final List<String> expected = List.of("e1", "e2", "e3", "n1", "n2", "n3", "n4", "n5", "e4", "e5", "e6", "e7");
        final var it = new AsyncGenerator.WithEmbed<>(new NestedAsyncGenerator());

        List<String> forEachResult = new ArrayList<>();
        it.forEachAsync(forEachResult::add)
                .thenAccept(result -> {
                    assertEquals(7, result);
                    System.out.println("Finished forEach");
                })
                .join();

        assertEquals(12, forEachResult.size());
        assertIterableEquals(expected, forEachResult);

        List<String> iterationResult = new ArrayList<>();
        for (String i : it) {
            iterationResult.add(i);
        }

        System.out.println("Finished Iterator");
        assertEquals(12, iterationResult.size());
        assertIterableEquals(expected, iterationResult);

        forEachResult.clear();
        it.forEachAsync(forEachResult::add)
                .thenAccept(result -> {
                    assertEquals(7, result);
                    System.out.println("Finished forEach");
                })
                .join();

        assertEquals(12, forEachResult.size());
        assertIterableEquals(expected, forEachResult);
        assertTrue(it.generatorStack.isEmpty(), "generator stack should be empty");

    }

    @Test
    public void asyncEmbedGeneratorWithResultTest() throws Exception {
        final List<String> expected = asList("e1", "e2", "e3", "n1", "n2", "n3", "n4", "n5", "e4", "e5", "e6", "e7");
        final var it = new AsyncGenerator.WithEmbed<>(new NestedAsyncGenerator(), result -> {
            System.out.println("generator done ");
            assertNotNull(result);
            assertEquals(7, result);

        });

        List<String> forEachResult = new ArrayList<>();
        it.forEachAsync(forEachResult::add)
                .thenAccept(result -> {
                    assertEquals(7, result);
                    System.out.println("Finished forEach");
                })
                .join();

        assertEquals(12, forEachResult.size());
        assertIterableEquals(expected, forEachResult);
        assertEquals(2, it.resultValues().size());
        Object resultValue = it.resultValues().getFirst().orElse(null);
        assertNotNull(resultValue);
        assertEquals(7, resultValue);
        assertNull(it.resultValues().getLast().orElse(null));

        List<String> iterationResult = new ArrayList<>();
        for (String i : it) {
            iterationResult.add(i);
        }
        System.out.println("Finished Iterator");
        assertEquals(2, it.resultValues().size());
        resultValue = it.resultValues().getFirst().orElse(null);
        assertNotNull(resultValue);
        assertEquals(7, resultValue);
        assertNull(it.resultValues().getLast().orElse(null));


        assertEquals(12, iterationResult.size());
        assertIterableEquals(expected, iterationResult);

        forEachResult.clear();
        it.forEachAsync(forEachResult::add)
                .thenAccept(result -> {
                    assertEquals(7, result);
                    System.out.println("Finished forEach");
                })
                .join();

        assertEquals(12, forEachResult.size());
        assertIterableEquals(expected, forEachResult);
        assertEquals(2, it.resultValues().size());
        resultValue = it.resultValues().getFirst().orElse(null);
        assertNotNull(resultValue);
        assertEquals(7, resultValue);
        assertNull(it.resultValues().getLast().orElse(null));
        assertTrue(it.generatorStack.isEmpty(), "generator stack should be empty");

    }

    @Test
    public void asyncEmbedGeneratorWithResultCancelTest() throws Exception {

        final var stepsBeforeInterruption = new CountDownLatch(10);

        final var it = new AsyncGenerator.WithEmbed<>(new NestedAsyncGenerator(), result -> {
            System.out.printf("generator done [%s]%n", result );
            assertNotNull(result);
            assertEquals(7, result);
        });

        CompletableFuture.runAsync(() -> {
            try {
                stepsBeforeInterruption.await();
                System.out.println("cancellation invoked");
                var cancelled = it.cancel(false);
                assertTrue(cancelled);
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
        });

        final var forEachResult = new ArrayList<String>();
        it.forEachAsync(value -> {
                    try {
                        stepsBeforeInterruption.countDown();
                        Thread.sleep(200);
                        forEachResult.add(value);

                    } catch (InterruptedException e) {
                        throw new RuntimeException(e);
                    }
                })
                .thenAccept(result -> {
                    assertEquals(CANCELLED, result);
                    System.out.printf("Finished forEach [%s]%n", result);
                }).join();

        System.out.printf( "Finished forEach [%d]%n ", forEachResult.size() );

        assertTrue(it.isCancelled(), "generator should be cancelled");
        assertTrue(forEachResult.size() < 12, "result should be partial");
        assertEquals(1, it.resultValues().size()); // cancelled on second iterator
        assertTrue(it.generatorStack.isEmpty(), "generator stack should be empty");

    }

    static class AsyncGeneratorWithResult extends AsyncGenerator.BaseCancellable<String> implements AsyncGenerator.HasResultValue {
        final List<String> elements;
        int index = -1;
        Object result;

        AsyncGeneratorWithResult(List<String> elements) {
            this.elements = elements;
        }

        @Override
        public Data<String> next() {
            ++index;
            if (index >= elements.size()) {
                index = -1;
                result = elements.size();
                return Data.done(result);
            }
            return Data.of(elements.get(index));
        }

        @Override
        public Optional<Object> resultValue() {
            return ofNullable(result);
        }
    }

    @Test
    public void asyncGeneratorWithResultTest() throws Exception {
        final var it = new AsyncGeneratorWithResult(
                List.of("e1", "e2", "e3", "n1", "n2", "n3", "n4", "n5", "e4", "e5", "e6", "e7"));



        it.stream().forEach(System.out::print);
        System.out.println();

        assertTrue(AsyncGenerator.resultValue(it).isPresent());
        assertEquals(12, AsyncGenerator.resultValue(it).get());

        for (var element : it) {
            System.out.print(element);
        }

        assertTrue(AsyncGenerator.resultValue(it).isPresent());
        assertEquals(12, AsyncGenerator.resultValue(it).get());
    }


}
