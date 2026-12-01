package ants.algorithms;

import ants.IpTopology.Edge;

import java.util.Set;

/** Selects rectangles by new coverage per unit cost, allowing explicit exceptions. */
public final class WeightedSetCover {
    private WeightedSetCover() {
    }

    public static AggregationPlan aggregate(Set<Edge> edges, int ruleCost, int exceptionCost) {
        return CoverSearch.aggregate(edges, true, (rectangle, exceptions) ->
                (long) ruleCost + rectangle.sources().size() + rectangle.destinations().size()
                        + (long) exceptionCost * exceptions.size());
    }
}
