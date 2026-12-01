package ants.algorithms;

import ants.IpTopology.Edge;
import ants.algorithms.AggregationPlan.Rectangle;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.ToLongBiFunction;

final class CoverSearch {
    private static final int LARGE_GRAPH_EDGE_COUNT = 20_000;
    private static final int SOURCE_GROUPS_PER_BLOCK = 24;
    private static final int MAX_CANDIDATE_PAIRS = 4_096;
    private static final long MAX_EXTRA_CANDIDATE_CELLS = 60_000;

    private record Candidate(Rectangle rectangle, Set<Edge> covered, Set<Edge> exceptions, long cost) {
    }

    private CoverSearch() {
    }

    static AggregationPlan aggregate(Set<Edge> edges, boolean allowExceptions,
                                     ToLongBiFunction<Rectangle, Set<Edge>> cost) {
        var sourceGroups = groupEqualNeighbors(adjacency(edges, false));
        if (edges.size() <= LARGE_GRAPH_EDGE_COUNT || sourceGroups.size() <= SOURCE_GROUPS_PER_BLOCK) {
            return toPlan(aggregateBlock(edges, allowExceptions, cost));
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
            selected.addAll(aggregateBlock(block, allowExceptions, cost));
        }
        return toPlan(selected);
    }

    private static List<Candidate> aggregateBlock(Set<Edge> edges, boolean allowExceptions,
                                                  ToLongBiFunction<Rectangle, Set<Edge>> cost) {
        Map<String, Set<String>> forward = adjacency(edges, false);
        Map<String, Set<String>> reverse = adjacency(edges, true);
        List<Rectangle> sourceGroups = groupEqualNeighbors(forward);
        List<Rectangle> destinationGroups = groupEqualNeighbors(reverse);
        Map<Rectangle, Candidate> candidates = new LinkedHashMap<>();
        addCandidates(candidates, edges, forward, reverse, sourceGroups, false, allowExceptions, cost);
        addCandidates(candidates, edges, reverse, forward, destinationGroups, true, allowExceptions, cost);

        List<Candidate> selected = greedyCover(edges, candidates.values());
        List<Candidate> bySource = sourceGroups.stream().map(candidates::get).toList();
        List<Candidate> byDestination = destinationGroups.stream()
                .map(group -> candidates.get(orient(group, true))).toList();
        // The two exact partitions also give an upper bound on the cost.
        if (totalCost(bySource) < totalCost(selected)) {
            selected = bySource;
        }
        if (totalCost(byDestination) < totalCost(selected)) {
            selected = byDestination;
        }
        return selected;
    }

    private static AggregationPlan toPlan(List<Candidate> candidates) {
        Map<String, Set<String>> missingBySource = new TreeMap<>();
        for (Candidate candidate : candidates) {
            candidate.exceptions().forEach(edge -> missingBySource
                    .computeIfAbsent(edge.source(), ignored -> new TreeSet<>()).add(edge.destination()));
        }
        // Sources with the same excluded destinations can share one negative relation.
        Map<List<String>, List<String>> sourcesByMissing = new LinkedHashMap<>();
        missingBySource.forEach((source, destinations) -> sourcesByMissing
                .computeIfAbsent(List.copyOf(destinations), ignored -> new ArrayList<>()).add(source));
        List<Rectangle> excludes = sourcesByMissing.entrySet().stream()
                .map(entry -> new Rectangle(entry.getValue(), entry.getKey())).toList();
        return new AggregationPlan(candidates.stream().map(Candidate::rectangle).toList(), excludes);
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
                                      boolean reverse, boolean allowExceptions,
                                      ToLongBiFunction<Rectangle, Set<Edge>> cost) {
        // Always include the exact partition, even after the optional search budget is spent.
        for (Rectangle group : groups) {
            add(candidates, edges, orient(group, reverse), cost);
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
                    budget -= addOptional(candidates, edges, exact, budget, cost);
                }
                if (allowExceptions) {
                    Rectangle merged = new Rectangle(
                            union(left.sources(), right.sources()),
                            union(left.destinations(), right.destinations()));
                    budget -= addOptional(candidates, edges, orient(merged, reverse),
                            budget, cost);
                }
            }
        }
    }

    private static long addOptional(Map<Rectangle, Candidate> candidates, Set<Edge> edges,
                                    Rectangle rectangle, long budget, ToLongBiFunction<Rectangle, Set<Edge>> cost) {
        long cells = (long) rectangle.sources().size() * rectangle.destinations().size();
        if (cells > budget || candidates.containsKey(rectangle)) {
            return 0;
        }
        add(candidates, edges, rectangle, cost);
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
                            Rectangle rectangle, ToLongBiFunction<Rectangle, Set<Edge>> cost) {
        candidates.computeIfAbsent(rectangle, block -> {
            Set<Edge> covered = new HashSet<>();
            Set<Edge> exceptions = new HashSet<>();
            for (String source : block.sources()) {
                for (String destination : block.destinations()) {
                    Edge edge = new Edge(source, destination);
                    (edges.contains(edge) ? covered : exceptions).add(edge);
                }
            }
            return new Candidate(block, covered, exceptions, cost.applyAsLong(block, exceptions));
        });
    }

    private static List<Candidate> greedyCover(Set<Edge> edges, Iterable<Candidate> candidates) {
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
                double score = (double) gain / candidate.cost();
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

    private static long totalCost(List<Candidate> candidates) {
        return candidates.stream().mapToLong(Candidate::cost).sum();
    }
}
