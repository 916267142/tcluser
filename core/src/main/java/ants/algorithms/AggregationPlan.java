package ants.algorithms;

import java.util.List;

public record AggregationPlan(List<Rectangle> includes, List<Rectangle> excludes) {
    public record Rectangle(List<String> sources, List<String> destinations) {
    }
}
