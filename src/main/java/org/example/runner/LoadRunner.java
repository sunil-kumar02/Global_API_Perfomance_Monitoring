package org.example.runner;

import org.example.client.ApiClient;
import org.example.config.ApiCatalog;
import org.example.config.Config;
import org.example.config.UserCatalog;
import org.example.model.ApiEndpoint;
import org.example.model.ApiResult;
import org.example.model.User;
import org.example.store.ResultStore;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

/** One run = every user calls every API once. All calls share a run id so runs can be compared. */
public final class LoadRunner {

    private LoadRunner() {
    }

    /** Executes a run and returns its run id. */
    public static String run(ResultStore store) {
        List<User> users = UserCatalog.load();
        List<ApiEndpoint> endpoints = ApiCatalog.load();
        String runId = Instant.now().truncatedTo(ChronoUnit.SECONDS).toString();
        int total = users.size() * endpoints.size();
        System.out.printf("Run %s: %d users x %d APIs = %d calls, %d threads%n",
                runId, users.size(), endpoints.size(), total, Config.THREADS);

        ExecutorService pool = Executors.newFixedThreadPool(Config.THREADS);
        AtomicInteger done = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();
        try {
            for (User user : users) {
                for (ApiEndpoint endpoint : endpoints) {
                    futures.add(pool.submit(() -> {
                        ApiResult r = ApiClient.measure(endpoint.forUser(user), runId, user.username());
                        store.save(r);
                        if (!r.isSuccess()) {
                            failed.incrementAndGet();
                        }
                        int n = done.incrementAndGet();
                        if (n % 100 == 0 || n == total) {
                            System.out.printf("  %d/%d calls done%n", n, total);
                        }
                    }));
                }
            }
            for (Future<?> f : futures) {
                f.get();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Run interrupted", e);
        } catch (ExecutionException e) {
            throw new IllegalStateException("Run failed", e.getCause());
        } finally {
            pool.shutdown();
        }
        System.out.printf("Run %s finished: %d calls, %d failed%n", runId, total, failed.get());
        return runId;
    }
}
