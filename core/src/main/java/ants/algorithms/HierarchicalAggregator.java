package ants.algorithms;

import ants.IpTopology.Edge;
import ants.algorithms.AggregationPlan.Rectangle;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

public final class HierarchicalAggregator {
    private static final int MAX_AUTO_THRESHOLD = 499;

    public record Thresholds(int source, int destination) {
    }

    private record Partition(int[][] groups, int[] groupOfIp) {
    }

    private record Matrix(List<String> sources, List<String> destinations, int[][] outgoing, int[][] incoming) {
        static Matrix from(Set<Edge> edges) {
            Set<String> sources = new TreeSet<>();
            Set<String> destinations = new TreeSet<>();
            edges.forEach(edge -> {
                sources.add(edge.source());
                destinations.add(edge.destination());
            });
            List<String> sourceIps = List.copyOf(sources);
            List<String> destinationIps = List.copyOf(destinations);
            Map<String, Integer> sourceIds = index(sourceIps);
            Map<String, Integer> destinationIds = index(destinationIps);
            int[] outgoingCounts = new int[sourceIps.size()];
            int[] incomingCounts = new int[destinationIps.size()];
            for (Edge edge : edges) {
                outgoingCounts[sourceIds.get(edge.source())]++;
                incomingCounts[destinationIds.get(edge.destination())]++;
            }
            int[][] outgoing = rows(outgoingCounts);
            int[][] incoming = rows(incomingCounts);
            for (Edge edge : edges) {
                int source = sourceIds.get(edge.source());
                int destination = destinationIds.get(edge.destination());
                outgoing[source][--outgoingCounts[source]] = destination;
                incoming[destination][--incomingCounts[destination]] = source;
            }
            for (int[] row : outgoing) {
                Arrays.sort(row);
            }
            for (int[] row : incoming) {
                Arrays.sort(row);
            }
            return new Matrix(sourceIps, destinationIps, outgoing, incoming);
        }
    }

    private record Hierarchy(int leaves, int[] left, int[] right, int[] heights) {
        Partition cut(int threshold) {
            int[] owners = new int[leaves + heights.length];
            Arrays.fill(owners, -1);
            for (int i = heights.length - 1; i >= 0; i--) {
                int node = leaves + i;
                int owner = owners[node];
                if (owner == -1 && heights[i] <= threshold) {
                    owner = node;
                }
                owners[left[i]] = owner;
                owners[right[i]] = owner;
            }
            int[] ownerToGroup = new int[owners.length];
            Arrays.fill(ownerToGroup, -1);
            int[] groupOfIp = new int[leaves];
            int[] counts = new int[leaves];
            int groupCount = 0;
            for (int ip = 0; ip < leaves; ip++) {
                int owner = owners[ip] == -1 ? ip : owners[ip];
                if (ownerToGroup[owner] == -1) {
                    ownerToGroup[owner] = groupCount++;
                }
                int group = ownerToGroup[owner];
                groupOfIp[ip] = group;
                counts[group]++;
            }
            int[][] groups = rows(Arrays.copyOf(counts, groupCount));
            Arrays.fill(counts, 0);
            for (int ip = 0; ip < leaves; ip++) {
                int group = groupOfIp[ip];
                groups[group][counts[group]++] = ip;
            }
            return new Partition(groups, groupOfIp);
        }
    }

    @FunctionalInterface
    private interface BlockVisitor {
        void accept(int sourceGroup, int destinationGroup);
    }

    private HierarchicalAggregator() {
    }

    public static AggregationPlan aggregate(Set<Edge> edges, Thresholds thresholds) {
        Matrix matrix = Matrix.from(edges);
        Hierarchy sources = cluster(matrix.outgoing(), matrix.incoming());
        Hierarchy destinations = cluster(matrix.incoming(), matrix.outgoing());
        if (thresholds == null) {
            thresholds = chooseThresholds(matrix, sources, destinations);
        }
        return buildRules(matrix, sources.cut(thresholds.source()), destinations.cut(thresholds.destination()));
    }

    private static Map<String, Integer> index(List<String> ips) {
        Map<String, Integer> ids = new HashMap<>();
        for (int i = 0; i < ips.size(); i++) {
            ids.put(ips.get(i), i);
        }
        return ids;
    }

    private static int[][] rows(int[] counts) {
        int[][] rows = new int[counts.length][];
        for (int i = 0; i < counts.length; i++) {
            rows[i] = new int[counts[i]];
        }
        return rows;
    }

    private static int[][] distances(int[][] neighbors, int[][] reverse) {
        int[][] distances = new int[neighbors.length][];
        int[] shared = new int[neighbors.length];
        for (int i = 0; i < neighbors.length; i++) {
            Arrays.fill(shared, 0, i, 0);
            for (int link : neighbors[i]) {
                for (int other : reverse[link]) {
                    if (other >= i) {
                        break;
                    }
                    shared[other]++;
                }
            }
            distances[i] = new int[i];
            for (int j = 0; j < i; j++) {
                // City-block distance between binary adjacency rows.
                distances[i][j] = neighbors[i].length + neighbors[j].length - 2 * shared[j];
            }
        }
        return distances;
    }

    private static Hierarchy cluster(int[][] neighbors, int[][] reverse) {
        int size = neighbors.length;
        int merges = Math.max(0, size - 1);
        int[] left = new int[merges], right = new int[merges], heights = new int[merges];
        int[][] distances = distances(neighbors, reverse);
        int[] nodes = new int[size], chain = new int[size];
        for (int i = 0; i < size; i++) {
            nodes[i] = i;
        }
        int chainLength = 0;
        for (int merge = 0; merge < merges; merge++) {
            if (chainLength == 0) {
                int first = 0;
                while (nodes[first] == -1) {
                    first++;
                }
                chain[chainLength++] = first;
            }
            int a, b, nearest;
            // Mutual nearest neighbors can be merged directly for complete linkage.
            while (true) {
                a = chain[chainLength - 1];
                int previous = chainLength > 1 ? chain[chainLength - 2] : -1;
                b = previous;
                nearest = previous == -1 ? Integer.MAX_VALUE : distance(distances, a, previous);
                for (int i = 0; i < size; i++) {
                    if (i == a || nodes[i] == -1) {
                        continue;
                    }
                    int current = distance(distances, a, i);
                    if (current < nearest) {
                        b = i;
                        nearest = current;
                    }
                }
                if (b == previous) {
                    break;
                }
                chain[chainLength++] = b;
            }
            chainLength -= 2;
            int removed = Math.min(a, b), retained = Math.max(a, b);
            left[merge] = nodes[removed];
            right[merge] = nodes[retained];
            heights[merge] = nearest;
            nodes[removed] = -1;
            nodes[retained] = size + merge;
            for (int i = 0; i < size; i++) {
                if (i != retained && nodes[i] != -1) {
                    distances[Math.max(i, retained)][Math.min(i, retained)] =
                            Math.max(distance(distances, i, removed), distance(distances, i, retained));
                }
            }
        }
        return new Hierarchy(size, left, right, heights);
    }

    private static int distance(int[][] distances, int a, int b) {
        return distances[Math.max(a, b)][Math.min(a, b)];
    }

    private static Thresholds chooseThresholds(Matrix matrix, Hierarchy sources, Hierarchy destinations) {
        Set<Integer> heights = new TreeSet<>();
        heights.add(0);
        for (int height : sources.heights()) {
            if (height <= MAX_AUTO_THRESHOLD) {
                heights.add(height);
            }
        }
        for (int height : destinations.heights()) {
            if (height <= MAX_AUTO_THRESHOLD) {
                heights.add(height);
            }
        }
        int best = 0;
        long bestCost = Long.MAX_VALUE;
        // Match the reference sweep: a shared threshold, with positives plus exception pairs as cost.
        for (int threshold : heights) {
            long cost = visitOccupiedBlocks(matrix, sources.cut(threshold), destinations.cut(threshold), null);
            if (cost < bestCost) {
                best = threshold;
                bestCost = cost;
            }
        }
        return new Thresholds(best, best);
    }

    private static long visitOccupiedBlocks(Matrix matrix, Partition sources, Partition destinations,
                                            BlockVisitor visitor) {
        int[] counts = new int[destinations.groups().length];
        int[] touched = new int[counts.length];
        long cost = 0;
        for (int group = 0; group < sources.groups().length; group++) {
            int[] members = sources.groups()[group];
            int touchedCount = 0;
            for (int ip : members) {
                for (int dst : matrix.outgoing()[ip]) {
                    int dstGroup = destinations.groupOfIp()[dst];
                    if (counts[dstGroup]++ == 0) {
                        touched[touchedCount++] = dstGroup;
                    }
                }
            }
            for (int i = 0; i < touchedCount; i++) {
                int dstGroup = touched[i];
                long cells = (long) members.length * destinations.groups()[dstGroup].length;
                cost += 1 + cells - counts[dstGroup];
                counts[dstGroup] = 0;
                if (visitor != null) {
                    visitor.accept(group, dstGroup);
                }
            }
        }
        return cost;
    }

    private static AggregationPlan buildRules(Matrix matrix, Partition sources, Partition destinations) {
        List<List<String>> srcGroups = members(matrix.sources(), sources);
        List<List<String>> dstGroups = members(matrix.destinations(), destinations);
        List<Rectangle> includes = new ArrayList<>();
        BitSet[] coveredDestinations = new BitSet[srcGroups.size()];
        Arrays.setAll(coveredDestinations, ignored -> new BitSet());
        visitOccupiedBlocks(matrix, sources, destinations, (source, destination) -> {
            includes.add(new Rectangle(srcGroups.get(source), dstGroups.get(destination)));
            for (int ip : destinations.groups()[destination]) {
                coveredDestinations[source].set(ip);
            }
        });

        Map<BitSet, List<String>> sourceByMissing = new LinkedHashMap<>();
        for (int source = 0; source < matrix.sources().size(); source++) {
            BitSet missing = (BitSet) coveredDestinations[sources.groupOfIp()[source]].clone();
            for (int ip : matrix.outgoing()[source]) {
                missing.clear(ip);
            }
            if (!missing.isEmpty()) {
                sourceByMissing.computeIfAbsent(missing, ignored -> new ArrayList<>())
                        .add(matrix.sources().get(source));
            }
        }
        List<Rectangle> excludes = sourceByMissing.entrySet().stream()
                .map(missing -> new Rectangle(List.copyOf(missing.getValue()),
                        missing.getKey().stream().mapToObj(matrix.destinations()::get).toList()))
                .toList();
        return new AggregationPlan(includes, excludes);
    }

    private static List<List<String>> members(List<String> ips, Partition partition) {
        return Arrays.stream(partition.groups())
                .map(group -> Arrays.stream(group).mapToObj(ips::get).toList())
                .toList();
    }
}
