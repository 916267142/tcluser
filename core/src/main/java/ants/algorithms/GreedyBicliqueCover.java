package ants.algorithms;

import ants.IpTopology.Edge;

import java.util.Set;

/** Selects complete rectangles by the number of newly covered edges. */
public final class GreedyBicliqueCover {
    private GreedyBicliqueCover() {
    }

    public static AggregationPlan aggregate(Set<Edge> edges) {
        return CoverSearch.aggregate(edges, false, (rectangle, exceptions) -> 1);
    }
}
