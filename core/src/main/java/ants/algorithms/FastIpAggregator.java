package ants.algorithms;

import ants.IpTopology.Tag;
import ants.algorithms.AggregationPlan.Rectangle;
import ants.algorithms.CompactConnections.Pairs;
import ants.algorithms.CompactConnections.Tokens;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/** Groups similar neighborhoods in either direction without an all-pairs distance matrix. */
public final class FastIpAggregator {
    private record Plan(AggregationPlan rules, long cost) {
    }

    private FastIpAggregator() {
    }

    public static long aggregate(Path path, BiConsumer<Tag, AggregationPlan> output,
                                 int ruleCost, int exceptionCost) throws IOException {
        var connections = CompactConnections.read(path);
        var graph = new Graph(connections.ips.size());
        for (var entry : connections.groups.entrySet()) {
            Pairs pairs = entry.getValue();
            graph.load(pairs, false);
            Plan selected = plan(graph, connections.ips, false, ruleCost, exceptionCost);
            if (selected.rules().includes().size() != 1 || !selected.rules().excludes().isEmpty()) {
                graph.load(pairs, true);
                Plan reverse = plan(graph, connections.ips, true, ruleCost, exceptionCost);
                if (reverse.cost() < selected.cost()) {
                    selected = reverse;
                }
            }
            output.accept(entry.getKey(), selected.rules());
        }
        return connections.skipped;
    }

    private static Plan plan(Graph graph, Tokens ips, boolean reverse, int ruleCost, int exceptionCost) {
        Map<Long, IntList> buckets = new LinkedHashMap<>();
        for (int i = 0; i < graph.activeCount; i++) {
            int node = graph.active[i];
            int row = graph.offsets[node];
            int first = graph.neighbors[row];
            int second = graph.lengths[node] == 1 ? -1 : graph.neighbors[row + 1];
            long key = (long) first << 32 | (second & 0xffffffffL);
            buckets.computeIfAbsent(key, ignored -> new IntList()).add(node);
        }

        List<Rectangle> includes = new ArrayList<>(), excludes = new ArrayList<>();
        long cost = 0;
        for (IntList members : buckets.values()) {
            int first = members.values[0];
            if (members.size == 1) {
                List<String> targets = names(ips, graph.neighbors, graph.offsets[first], graph.lengths[first]);
                includes.add(rectangle(List.of(ips.text(first)), targets, reverse));
                cost += (long) ruleCost + 1 + targets.size();
                continue;
            }

            var union = new IntList();
            long observed = graph.collectTargets(members, union);
            long holes = (long) members.size * union.size - observed;
            long mergeCost = (long) ruleCost + members.size + union.size + holes * exceptionCost;
            if (holes != 0) {
                // When a broad group is expensive, use exact neighbor sets for this bucket.
                Map<Profile, IntList> exact = graph.exactGroups(members);
                long exactCost = 0;
                for (var entry : exact.entrySet()) {
                    exactCost += (long) ruleCost + entry.getValue().size + graph.lengths[entry.getKey().node()];
                }
                if (exactCost <= mergeCost) {
                    for (var entry : exact.entrySet()) {
                        int node = entry.getKey().node();
                        var sources = entry.getValue();
                        includes.add(rectangle(names(ips, sources.values, 0, sources.size),
                                names(ips, graph.neighbors, graph.offsets[node], graph.lengths[node]), reverse));
                    }
                    cost += exactCost;
                    continue;
                }
            }
            Arrays.sort(union.values, 0, union.size);
            includes.add(rectangle(names(ips, members.values, 0, members.size),
                    names(ips, union.values, 0, union.size), reverse));
            if (holes != 0) {
                addExceptions(graph, ips, members, union, reverse, excludes);
            }
            cost += mergeCost;
        }
        return new Plan(new AggregationPlan(includes, excludes), cost);
    }

    private static void addExceptions(Graph graph, Tokens ips, IntList members, IntList union,
                                      boolean reverse, List<Rectangle> excludes) {
        for (int i = 0; i < members.size; i++) {
            int node = members.values[i];
            int next = graph.offsets[node];
            int end = next + graph.lengths[node];
            if (graph.lengths[node] == union.size) {
                continue;
            }
            List<String> missing = new ArrayList<>(union.size - graph.lengths[node]);
            for (int j = 0; j < union.size; j++) {
                int target = union.values[j];
                if (next < end && graph.neighbors[next] == target) {
                    next++;
                } else {
                    missing.add(ips.text(target));
                }
            }
            excludes.add(rectangle(List.of(ips.text(node)), List.copyOf(missing), reverse));
        }
    }

    private static Rectangle rectangle(List<String> sources, List<String> targets, boolean reverse) {
        return reverse ? new Rectangle(targets, sources) : new Rectangle(sources, targets);
    }

    private static List<String> names(Tokens ips, int[] values, int start, int length) {
        if (length == 1) {
            return List.of(ips.text(values[start]));
        }
        String[] names = new String[length];
        for (int i = 0; i < length; i++) {
            names[i] = ips.text(values[start + i]);
        }
        return List.of(names);
    }

    private record Profile(Graph graph, int node, int hash) {
        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof Profile profile) || graph != profile.graph || hash != profile.hash) {
                return false;
            }
            int offset = graph.offsets[node], otherOffset = graph.offsets[profile.node];
            return Arrays.equals(graph.neighbors, offset, offset + graph.lengths[node],
                    graph.neighbors, otherOffset, otherOffset + graph.lengths[profile.node]);
        }
    }

    private static final class Graph {
        private final int[] offsets, lengths, active, marks;
        private final long[] rowBits;
        private int activeCount, stamp;
        private int[] neighbors = new int[0];

        Graph(int ips) {
            offsets = new int[ips];
            lengths = new int[ips];
            active = new int[ips];
            marks = new int[ips];
            rowBits = new long[(int) ((ips + 63L) >>> 6)];
        }

        void load(Pairs pairs, boolean reverse) {
            for (int i = 0; i < activeCount; i++) {
                lengths[active[i]] = 0;
            }
            activeCount = 0;
            int fromShift = reverse ? 0 : 32, toShift = 32 - fromShift;
            for (int i = 0; i < pairs.size; i++) {
                int source = (int) (pairs.values[i] >>> fromShift);
                if (lengths[source]++ == 0) {
                    active[activeCount++] = source;
                }
            }
            Arrays.sort(active, 0, activeCount);
            int offset = 0;
            for (int i = 0; i < activeCount; i++) {
                int node = active[i];
                offsets[node] = offset;
                offset += lengths[node];
                lengths[node] = 0;
            }
            if (pairs.size > neighbors.length) {
                neighbors = new int[pairs.size];
            }
            for (int i = 0; i < pairs.size; i++) {
                long pair = pairs.values[i];
                int source = (int) (pair >>> fromShift);
                neighbors[offsets[source] + lengths[source]++] = (int) (pair >>> toShift);
            }
            for (int i = 0; i < activeCount; i++) {
                int node = active[i], start = offsets[node], end = start + lengths[node];
                lengths[node] = sortAndDeduplicate(start, end) - start;
            }
        }

        private int sortAndDeduplicate(int start, int end) {
            if (end - start < Math.max(32, rowBits.length / 2)) {
                Arrays.sort(neighbors, start, end);
                int uniqueEnd = start + 1;
                for (int i = start + 1; i < end; i++) {
                    if (neighbors[i] != neighbors[uniqueEnd - 1]) {
                        neighbors[uniqueEnd++] = neighbors[i];
                    }
                }
                return uniqueEnd;
            }
            // Dense rows can be sorted and deduplicated with one reusable bitmap.
            for (int i = start; i < end; i++) {
                int ip = neighbors[i];
                rowBits[ip >>> 6] |= 1L << (ip & 63);
            }
            int uniqueEnd = start;
            for (int word = 0; word < rowBits.length; word++) {
                long bits = rowBits[word];
                rowBits[word] = 0;
                while (bits != 0) {
                    neighbors[uniqueEnd++] = (word << 6) + Long.numberOfTrailingZeros(bits);
                    bits &= bits - 1;
                }
            }
            return uniqueEnd;
        }

        long collectTargets(IntList members, IntList union) {
            if (++stamp == 0) {
                Arrays.fill(marks, 0);
                stamp = 1;
            }
            long observed = 0;
            for (int i = 0; i < members.size; i++) {
                int node = members.values[i], start = offsets[node], length = lengths[node];
                observed += length;
                for (int at = start; at < start + length; at++) {
                    int target = neighbors[at];
                    if (marks[target] != stamp) {
                        marks[target] = stamp;
                        union.add(target);
                    }
                }
            }
            return observed;
        }

        Map<Profile, IntList> exactGroups(IntList members) {
            Map<Profile, IntList> groups = new LinkedHashMap<>();
            for (int i = 0; i < members.size; i++) {
                int node = members.values[i];
                int hash = 1;
                for (int at = offsets[node], end = at + lengths[node]; at < end; at++) {
                    hash = 31 * hash + neighbors[at];
                }
                groups.computeIfAbsent(new Profile(this, node, hash), ignored -> new IntList()).add(node);
            }
            return groups;
        }
    }

    private static final class IntList {
        private int[] values = new int[4];
        private int size;

        void add(int value) {
            if (size == values.length) {
                values = Arrays.copyOf(values, size * 2);
            }
            values[size++] = value;
        }
    }
}
