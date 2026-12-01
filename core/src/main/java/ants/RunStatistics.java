package ants;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

final class RunStatistics implements AutoCloseable {
    static final String HEADER = "Statistics:";
    private static final int SAMPLE_INTERVAL_MS = 10;
    private static final double BYTES_PER_MIB = 1_048_576.0;

    private final long startedAt = System.nanoTime();
    private final MemoryMXBean memory = ManagementFactory.getMemoryMXBean();
    private final AtomicLong peakHeapBytes = new AtomicLong();
    private final ScheduledExecutorService sampler = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "heap-sampler");
        thread.setDaemon(true);
        return thread;
    });

    RunStatistics() {
        sampleHeap();
        sampler.scheduleAtFixedRate(this::sampleHeap, SAMPLE_INTERVAL_MS, SAMPLE_INTERVAL_MS,
                TimeUnit.MILLISECONDS);
    }

    private void sampleHeap() {
        peakHeapBytes.accumulateAndGet(memory.getHeapMemoryUsage().getUsed(), Math::max);
    }

    Snapshot snapshot() {
        sampleHeap();
        return new Snapshot(System.nanoTime() - startedAt, peakHeapBytes.get());
    }

    @Override
    public void close() {
        sampler.shutdownNow();
    }

    record Snapshot(long elapsedNanos, long peakHeapBytes) {
        String format() {
            return String.format(Locale.ROOT,
                    "%s%nElapsed time: %.3f ms%nPeak JVM heap used (sampled every %d ms): %.2f MiB%n",
                    HEADER, elapsedNanos / 1_000_000.0, SAMPLE_INTERVAL_MS, peakHeapBytes / BYTES_PER_MIB);
        }
    }
}
