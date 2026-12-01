package ants;

import ants.IpAggregator.Algorithm;
import ants.HierarchicalAggregator.Thresholds;

import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class CmdParser {
    record Options(Algorithm algorithm, Path connections, Path result,
                   int ruleCost, int exceptionCost, Thresholds thresholds, boolean draw) {
    }

    private CmdParser() {
    }

    static Options parse(String[] args, PrintStream out) {
        Path connections = null;
        boolean draw = false;
        List<String> positional = new ArrayList<>();
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--draw", "-d" -> draw = true;
                case "--input", "-i" -> {
                    if (connections != null) {
                        throw new IllegalArgumentException("Input was specified more than once.");
                    }
                    if (i + 1 == args.length || args[i + 1].isBlank() || args[i + 1].startsWith("-")) {
                        throw new IllegalArgumentException(args[i] + " requires a connection CSV path.");
                    }
                    connections = Path.of(args[++i]);
                }
                case "--help", "-h" -> {
                    out.println("Usage: Main [weighted] [-i <connections.csv>] [-d] [ruleCost] [exceptionCost]");
                    out.println("       Main biclique [-i <connections.csv>] [-d]");
                    out.println("       Main hierarchical [-i <connections.csv>] [-d] [sourceThreshold] [destinationThreshold]");
                    out.println("  -i, --input   Connection CSV path (default: data/demo-connections.csv)");
                    out.println("  -d, --draw    Generate an HTML matrix next to the result file");
                    out.println("Output: results/<input basename>_<method>_results.txt");
                    return null;
                }
                default -> {
                    if (args[i].startsWith("--")) {
                        throw new IllegalArgumentException("Unknown option: " + args[i]);
                    }
                    positional.add(args[i]);
                }
            }
        }

        Algorithm algorithm = Algorithm.WEIGHTED;
        int start = 0;
        if (!positional.isEmpty()) {
            switch (positional.get(0)) {
                case "weighted" -> start = 1;
                case "biclique" -> {
                    algorithm = Algorithm.BICLIQUE;
                    start = 1;
                }
                case "hierarchical" -> {
                    algorithm = Algorithm.HIERARCHICAL;
                    start = 1;
                }
                default -> {
                    // A leading path is also accepted, using the default algorithm.
                }
            }
        }
        Path directory = projectDirectory();
        if (connections == null) {
            connections = start < positional.size() ? Path.of(positional.get(start++))
                    : directory.resolve("data/demo-connections.csv");
        }
        int optionCount = positional.size() - start;
        if (optionCount > (algorithm == Algorithm.BICLIQUE ? 0 : 2)) {
            throw new IllegalArgumentException("Too many arguments. Run with --help for usage.");
        }
        int ruleCost = 8;
        int exceptionCost = 2;
        Thresholds thresholds = null;
        if (algorithm == Algorithm.HIERARCHICAL && optionCount >= 1) {
            int source = parseNonnegative(positional.get(start), "Source threshold");
            int destination = optionCount == 2
                    ? parseNonnegative(positional.get(start + 1), "Destination threshold") : source;
            thresholds = new Thresholds(source, destination);
        } else if (algorithm == Algorithm.WEIGHTED) {
            ruleCost = optionCount >= 1 ? parseNonnegative(positional.get(start), "Rule cost") : ruleCost;
            exceptionCost = optionCount == 2 ? parseNonnegative(positional.get(start + 1), "Exception cost") : exceptionCost;
        }

        String name = connections.getFileName().toString();
        int extension = name.lastIndexOf('.');
        String basename = extension > 0 ? name.substring(0, extension) : name;
        String method = algorithm.name().toLowerCase(Locale.ROOT);
        Path result = directory.resolve("results").resolve(basename + "_" + method + "_results.txt");
        return new Options(algorithm, connections, result, ruleCost, exceptionCost, thresholds, draw);
    }

    private static int parseNonnegative(String argument, String label) {
        int value = Integer.parseInt(argument);
        if (value < 0) {
            throw new IllegalArgumentException(label + " must be nonnegative: " + argument);
        }
        return value;
    }

    private static Path projectDirectory() {
        Path current = Path.of("").toAbsolutePath();
        if (current.endsWith("core") && Files.isRegularFile(current.resolve("pom.xml"))) {
            return current.getParent();
        }
        return current;
    }
}
