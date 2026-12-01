package ants.algorithms;

import ants.ConnectionParser;
import ants.IpTopology.Tag;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Packed IP pairs for the fast aggregator. Only distinct IP and tag strings are retained. */
final class CompactConnections {
    private static final byte[] HEADER = ("source_ip,source_port,destination_ip,destination_port,protocol,"
            + "destination_app_or_url,source_zone_id,destination_zone_id").getBytes(StandardCharsets.US_ASCII);
    private static final int PARALLEL_THRESHOLD_BYTES = 16 * 1024 * 1024;
    private static final int PARSER_WORKERS = 4;

    final Map<Tag, Pairs> groups = new TreeMap<>(Tag.ORDER);
    final Tokens ips = new Tokens();
    long skipped;

    private final Tokens tags = new Tokens();
    private byte[] lastTagFields = new byte[0];
    private int lastApp = -1, lastSourceZone, lastDestinationZone;
    private Pairs lastGroup;

    static CompactConnections read(Path path) throws IOException {
        long size = Files.size(path);
        var fast = size >= PARALLEL_THRESHOLD_BYTES ? readParallel(path, size) : readPart(path, 0, size);
        if (fast != null) {
            return fast;
        }
        // The general reader handles reordered headers, BOMs, quotes, and multiline fields.
        var general = new CompactConnections();
        ConnectionParser.forEachRule(path, rule -> {
            if (rule.sourceIp() == null || rule.destinationIp() == null) {
                general.skipped++;
            } else {
                general.add(general.ips.id(rule.sourceIp()), general.ips.id(rule.destinationIp()),
                        general.tags.id(rule.destinationAppOrUrl()), general.tags.id(rule.sourceZoneId()),
                        general.tags.id(rule.destinationZoneId()));
            }
        });
        return general;
    }

    private static CompactConnections readParallel(Path path, long size) throws IOException {
        int workers = Math.min(PARSER_WORKERS, Runtime.getRuntime().availableProcessors());
        if (workers == 1) {
            return readPart(path, 0, size);
        }
        long[] cuts = new long[workers + 1];
        cuts[workers] = size;
        try (FileChannel channel = FileChannel.open(path)) {
            ByteBuffer buffer = ByteBuffer.allocate(4096);
            for (int worker = 1; worker < workers; worker++) {
                cuts[worker] = nextLine(channel, buffer, size / workers * worker, size);
            }
        }
        var executor = Executors.newFixedThreadPool(workers - 1);
        try {
            var parts = new ArrayList<Future<CompactConnections>>();
            for (int worker = 1; worker < workers; worker++) {
                long start = cuts[worker], end = cuts[worker + 1];
                parts.add(executor.submit(() -> readPart(path, start, end)));
            }
            CompactConnections first = readPart(path, cuts[0], cuts[1]);
            if (first == null) {
                return null;
            }
            for (var part : parts) {
                CompactConnections next = part.get();
                if (next == null) {
                    return null;
                }
                first.merge(next);
            }
            return first;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while reading " + path, e);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof IOException io) {
                throw io;
            }
            throw new IOException("Cannot read a segment of " + path, e.getCause());
        } finally {
            executor.shutdownNow();
        }
    }

    private static long nextLine(FileChannel input, ByteBuffer buffer, long estimate, long size) throws IOException {
        input.position(estimate);
        buffer.clear();
        while (input.read(buffer) > 0) {
            long first = input.position() - buffer.position();
            for (int i = 0; i < buffer.position(); i++) {
                if (buffer.get(i) == '\n') {
                    return first + i + 1;
                }
            }
            buffer.clear();
        }
        return size;
    }

    private static CompactConnections readPart(Path path, long start, long end) throws IOException {
        var result = new CompactConnections();
        return result.readPlainCsv(path, start, end) ? result : null;
    }

    private void merge(CompactConnections next) {
        skipped += next.skipped;
        int[] remap = new int[next.ips.size()];
        for (int id = 0; id < remap.length; id++) {
            byte[] key = next.ips.keys.get(id);
            remap[id] = ips.id(key, 0, key.length);
        }
        next.groups.forEach((tag, pairs) -> {
            Pairs combined = groups.computeIfAbsent(tag, ignored -> new Pairs());
            combined.ensureCapacity(combined.size + pairs.size);
            for (int i = 0; i < pairs.size; i++) {
                long pair = pairs.values[i];
                combined.values[combined.size++] = pack(remap[(int) (pair >>> 32)], remap[(int) pair]);
            }
        });
    }

    private boolean readPlainCsv(Path path, long start, long endOffset) throws IOException {
        byte[] bytes = new byte[1 << 20];
        int[] commas = new int[7];
        int pending = 0;
        boolean header = start == 0;
        long remaining = endOffset - start;
        try (FileChannel file = FileChannel.open(path);
             InputStream input = Channels.newInputStream(file)) {
            file.position(start);
            while (true) {
                int read = remaining == 0 ? -1
                        : input.read(bytes, pending, (int) Math.min(remaining, bytes.length - pending - 1));
                if (read < 0 && pending == 0) {
                    return !header;
                }
                remaining -= Math.max(0, read);
                int limit = pending + Math.max(0, read);
                if (read < 0) {
                    bytes[limit++] = '\n';
                }
                int lineStart = 0, fields = 0;
                for (int i = 0; i < limit; i++) {
                    byte value = bytes[i];
                    if (value == ',') {
                        if (fields == commas.length) {
                            return false;
                        }
                        commas[fields++] = i;
                    } else if (value == '\n') {
                        int end = i > lineStart && bytes[i - 1] == '\r' ? i - 1 : i;
                        if (header) {
                            if (!Arrays.equals(bytes, lineStart, end, HEADER, 0, HEADER.length)) {
                                return false;
                            }
                            header = false;
                        } else if (lineStart < end) {
                            if (fields != commas.length) {
                                return false;
                            }
                            readRow(bytes, lineStart, end, commas);
                        }
                        lineStart = i + 1;
                        fields = 0;
                    } else if (value < 0 || value == '"' || value == '\r'
                            && i + 1 < limit && bytes[i + 1] != '\n') {
                        return false;
                    }
                }
                if (read < 0) {
                    return !header;
                }
                pending = limit - lineStart;
                if (pending >= bytes.length - 1) {
                    return false;
                }
                System.arraycopy(bytes, lineStart, bytes, 0, pending);
            }
        }
    }

    private void readRow(byte[] bytes, int start, int end, int[] commas) {
        int sourceStart = start, sourceEnd = commas[0];
        int destinationStart = commas[1] + 1, destinationEnd = commas[2];
        while (sourceStart < sourceEnd && space(bytes[sourceStart])) sourceStart++;
        while (sourceEnd > sourceStart && space(bytes[sourceEnd - 1])) sourceEnd--;
        while (destinationStart < destinationEnd && space(bytes[destinationStart])) destinationStart++;
        while (destinationEnd > destinationStart && space(bytes[destinationEnd - 1])) destinationEnd--;
        if (sourceStart == sourceEnd || destinationStart == destinationEnd) {
            skipped++;
            return;
        }
        int source = ips.id(bytes, sourceStart, sourceEnd);
        int destination = ips.id(bytes, destinationStart, destinationEnd);
        if (Arrays.equals(bytes, commas[4] + 1, end, lastTagFields, 0, lastTagFields.length)) {
            lastGroup.add(pack(source, destination));
            return;
        }
        lastTagFields = Arrays.copyOfRange(bytes, commas[4] + 1, end);
        add(source, destination,
                tags.id(bytes, commas[4] + 1, commas[5]), tags.id(bytes, commas[5] + 1, commas[6]),
                tags.id(bytes, commas[6] + 1, end));
    }

    private static boolean space(byte value) {
        return value == ' ' || value >= 9 && value <= 13 || value >= 28 && value <= 31;
    }

    private void add(int source, int destination, int app, int sourceZone, int destinationZone) {
        if (app != lastApp || sourceZone != lastSourceZone || destinationZone != lastDestinationZone) {
            Tag tag = new Tag(tags.text(app), tags.text(sourceZone), tags.text(destinationZone));
            lastGroup = groups.computeIfAbsent(tag, ignored -> new Pairs());
            lastApp = app;
            lastSourceZone = sourceZone;
            lastDestinationZone = destinationZone;
        }
        lastGroup.add(pack(source, destination));
    }

    private static long pack(int source, int destination) {
        return ((long) source << 32) | (destination & 0xffffffffL);
    }

    static final class Pairs {
        long[] values = new long[8];
        int size;

        private void add(long value) {
            if (size == values.length) {
                values = Arrays.copyOf(values, values.length * 2);
            }
            values[size++] = value;
        }

        private void ensureCapacity(int capacity) {
            if (capacity > values.length) {
                values = Arrays.copyOf(values, capacity);
            }
        }
    }

    static final class Tokens {
        private final ArrayList<byte[]> keys = new ArrayList<>();
        private final ArrayList<String> text = new ArrayList<>();
        private int[] table = new int[16];

        int size() {
            return text.size();
        }

        String text(int id) {
            return text.get(id);
        }

        int id(String text) {
            byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
            return id(bytes, 0, bytes.length);
        }

        int id(byte[] bytes, int from, int to) {
            int slot = slot(bytes, from, to);
            int present = table[slot];
            if (present != 0) {
                return present - 1;
            }
            int id = keys.size();
            if ((id + 1) * 3 >= table.length * 2) {
                table = new int[table.length * 2];
                for (int i = 0; i < id; i++) {
                    byte[] key = keys.get(i);
                    table[slot(key, 0, key.length)] = i + 1;
                }
                slot = slot(bytes, from, to);
            }
            keys.add(Arrays.copyOfRange(bytes, from, to));
            text.add(new String(bytes, from, to - from, StandardCharsets.UTF_8));
            table[slot] = id + 1;
            return id;
        }

        private int slot(byte[] bytes, int from, int to) {
            int hash = 0;
            for (int i = from; i < to; i++) {
                hash = 31 * hash + bytes[i];
            }
            int mask = table.length - 1;
            int index = (hash ^ (hash >>> 16)) & mask;
            while (table[index] != 0) {
                byte[] key = keys.get(table[index] - 1);
                if (Arrays.equals(bytes, from, to, key, 0, key.length)) {
                    break;
                }
                index = (index + 1) & mask;
            }
            return index;
        }
    }
}
