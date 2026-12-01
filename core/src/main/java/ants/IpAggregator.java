package ants;

import ants.IpTopology.Edge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

final class IpAggregator {
    private static final int LARGE_GRAPH_EDGE_COUNT = 20_000;
    private static final int SOURCE_GROUPS_PER_BLOCK = 24;
    private static final int MAX_CANDIDATE_PAIRS = 4_096;
    private static final long MAX_EXTRA_CANDIDATE_CELLS = 60_000;

    enum Algorithm {
        WEIGHTED, BICLIQUE, HIERARCHICAL
    }

    record Rectangle(List<String> sources, List<String> destinations) {
    }

    record Candidate(Rectangle rectangle, Set<Edge> covered, Set<Edge> exceptions, long cost) {
    }

    private IpAggregator() {
    }

    static List<Candidate> aggregate(Set<Edge> edges, Algorithm algorithm, int ruleCost, int exceptionCost) {
        var sourceGroups = groupEqualNeighbors(adjacency(edges, false));
        if (edges.size() <= LARGE_GRAPH_EDGE_COUNT || sourceGroups.size() <= SOURCE_GROUPS_PER_BLOCK) {
            return aggregateBlock(edges, algorithm, ruleCost, exceptionCost);
        }

        // Source groups are disjoint, so covering each batch preserves exactly the same edges.
        List<Candidate> selected = new ArrayList<>();
        for (int start = 0; start < sourceGroups.size(); start += SOURCE_GROUPS_PER_BLOCK) {
            Set<Edge> block = new HashSet<>();
            int end = Math.min(start + SOURCE_GROUPS_PER_BLOCK, sourceGroups.size());
            for (Rectangle group : sourceGroups.subList(start, end)) {
                for (String source : group.sources()) {
                    for (String destination : group.destinations()) {
                        block.add(new Edge(source, destination));
                    }
                }
            }
            selected.addAll(aggregateBlock(block, algorithm, ruleCost, exceptionCost));
        }
        return selected;
    }

    private static List<Candidate> aggregateBlock(Set<Edge> edges, Algorithm algorithm,
                                                  int ruleCost, int exceptionCost) {
        Map<String, Set<String>> forward = adjacency(edges, false);
        Map<String, Set<String>> reverse = adjacency(edges, true);
        List<Rectangle> sourceGroups = groupEqualNeighbors(forward);
        List<Rectangle> destinationGroups = groupEqualNeighbors(reverse);
        Map<Rectangle, Candidate> candidates = new LinkedHashMap<>();
        boolean weighted = algorithm == Algorithm.WEIGHTED;
        addCandidates(candidates, edges, forward, reverse, sourceGroups, false, weighted, ruleCost, exceptionCost);
        addCandidates(candidates, edges, reverse, forward, destinationGroups, true, weighted, ruleCost, exceptionCost);

        List<Candidate> selected = greedyCover(edges, candidates.values(), weighted);
        List<Candidate> bySource = sourceGroups.stream().map(candidates::get).toList();
        List<Candidate> byDestination = destinationGroups.stream()
                .map(group -> candidates.get(orient(group, true))).toList();
        // The two exact partitions also give an upper bound on the cost.
        if (totalCost(bySource, weighted) < totalCost(selected, weighted)) {
            selected = bySource;
        }
        if (totalCost(byDestination, weighted) < totalCost(selected, weighted)) {
            selected = byDestination;
        }
        return selected;
    }

    private static Map<String, Set<String>> adjacency(Set<Edge> edges, boolean reverse) {
        Map<String, Set<String>> adjacency = new TreeMap<>();
        for (Edge edge : edges) {
            String from = reverse ? edge.destination() : edge.source();
            String to = reverse ? edge.source() : edge.destination();
            adjacency.computeIfAbsent(from, ignored -> new TreeSet<>()).add(to);
        }
        return adjacency;
    }

    private static List<Rectangle> groupEqualNeighbors(Map<String, Set<String>> adjacency) {
        Map<List<String>, List<String>> groups = new LinkedHashMap<>();
        adjacency.forEach((source, destinations) ->
                groups.computeIfAbsent(List.copyOf(destinations), ignored -> new ArrayList<>()).add(source));
        return groups.entrySet().stream()
                .map(group -> new Rectangle(List.copyOf(group.getValue()), group.getKey()))
                .toList();
    }

    private static void addCandidates(Map<Rectangle, Candidate> candidates, Set<Edge> edges,
                                      Map<String, Set<String>> adjacency, Map<String, Set<String>> opposite,
                                      List<Rectangle> groups,
                                      boolean reverse, boolean weighted, int ruleCost, int exceptionCost) {
        // Always include the exact partition, even after the optional search budget is spent.
        for (Rectangle group : groups) {
            add(candidates, edges, orient(group, reverse), ruleCost, exceptionCost);
        }
        Set<List<String>> seenIntersections = new HashSet<>();
        long budget = MAX_EXTRA_CANDIDATE_CELLS;
        int remainingPairs = MAX_CANDIDATE_PAIRS;
        for (int distance = 1; distance < groups.size(); distance++) {
            for (int i = 0; i + distance < groups.size(); i++) {
                if (budget == 0 || remainingPairs-- == 0) {
                    return;
                }
                Rectangle left = groups.get(i);
                Rectangle right = groups.get(i + distance);
                Set<String> common = new TreeSet<>(left.destinations());
                common.retainAll(right.destinations());
                if (common.isEmpty()) {
                    continue;
                }
                // Close the shared neighbors into a complete bipartite rectangle.
                List<String> destinations = List.copyOf(common);
                if (seenIntersections.add(destinations)) {
                    List<String> sources = opposite.get(destinations.get(0)).stream()
                            .filter(source -> adjacency.get(source).containsAll(common)).toList();
                    Rectangle exact = orient(new Rectangle(sources, destinations), reverse);
                    budget -= addOptional(candidates, edges, exact, budget, ruleCost, exceptionCost);
                }
                if (weighted) {
                    Rectangle merged = new Rectangle(
                            union(left.sources(), right.sources()),
                            union(left.destinations(), right.destinations()));
                    budget -= addOptional(candidates, edges, orient(merged, reverse),
                            budget, ruleCost, exceptionCost);
                }
            }
        }
    }

    private static long addOptional(Map<Rectangle, Candidate> candidates, Set<Edge> edges,
                                    Rectangle rectangle, long budget, int ruleCost, int exceptionCost) {
        long cells = (long) rectangle.sources().size() * rectangle.destinations().size();
        if (cells > budget || candidates.containsKey(rectangle)) {
            return 0;
        }
        add(candidates, edges, rectangle, ruleCost, exceptionCost);
        return cells;
    }

    private static List<String> union(List<String> left, List<String> right) {
        Set<String> result = new TreeSet<>(left);
        result.addAll(right);
        return List.copyOf(result);
    }

    private static Rectangle orient(Rectangle rectangle, boolean reverse) {
        return reverse ? new Rectangle(rectangle.destinations(), rectangle.sources()) : rectangle;
    }

    private static void add(Map<Rectangle, Candidate> candidates, Set<Edge> edges,
                            Rectangle rectangle, int ruleCost, int exceptionCost) {
        candidates.computeIfAbsent(rectangle, block -> {
            Set<Edge> covered = new HashSet<>();
            Set<Edge> exceptions = new HashSet<>();
            for (String source : block.sources()) {
                for (String destination : block.destinations()) {
                    Edge edge = new Edge(source, destination);
                    (edges.contains(edge) ? covered : exceptions).add(edge);
                }
            }
            long cost = (long) ruleCost + block.sources().size() + block.destinations().size()
                    + (long) exceptionCost * exceptions.size();
            return new Candidate(block, covered, exceptions, cost);
        });
    }

    private static List<Candidate> greedyCover(Set<Edge> edges, Iterable<Candidate> candidates, boolean weighted) {
        Set<Edge> uncovered = new HashSet<>(edges);
        List<Candidate> selected = new ArrayList<>();
        Map<Edge, Integer> coverageCounts = new HashMap<>();
        while (!uncovered.isEmpty()) {
            Candidate best = null;
            double bestScore = 0;
            int bestGain = 0;
            for (Candidate candidate : candidates) {
                int gain = 0;
                for (Edge edge : candidate.covered()) {
                    if (uncovered.contains(edge)) {
                        gain++;
                    }
                }
                double score = weighted ? (double) gain / candidate.cost() : gain;
                if (score > bestScore || (score == bestScore && gain > bestGain)) {
                    best = candidate;
                    bestScore = score;
                    bestGain = gain;
                }
            }
            if (best == null) {
                throw new IllegalStateException("No candidate covers the remaining IP pairs");
            }
            selected.add(best);
            uncovered.removeAll(best.covered());
            best.covered().forEach(edge -> coverageCounts.merge(edge, 1, Integer::sum));
        }

        for (int i = selected.size() - 1; i >= 0; i--) {
            Candidate candidate = selected.get(i);
            if (candidate.covered().stream().allMatch(edge -> coverageCounts.get(edge) > 1)) {
                selected.remove(i);
                candidate.covered().forEach(edge -> coverageCounts.merge(edge, -1, Integer::sum));
            }
        }
        return selected;
    }

    private static long totalCost(List<Candidate> candidates, boolean weighted) {
        return weighted ? candidates.stream().mapToLong(Candidate::cost).sum() : candidates.size();
    }
}
