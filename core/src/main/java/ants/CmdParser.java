package ants;

import ants.IpAggregator.Algorithm;

import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;

final class CmdParser {
    record Options(Algorithm algorithm, Path connections, Path result,
                   int ruleCost, int exceptionCost) {
    }

    private CmdParser() {
    }

    static Options parse(String[] args, PrintStream out) {
        Algorithm algorithm = Algorithm.WEIGHTED;
        int start = 0;
        if (args.length > 0) {
            switch (args[0]) {
                case "weighted" -> start = 1;
                case "biclique" -> {
                    algorithm = Algorithm.BICLIQUE;
                    start = 1;
                }
                case "--help", "-h" -> {
                    out.println("Usage: Main [weighted|biclique] [connections.csv]"
                            + " [ruleCost] [exceptionCost]");
                    out.println("Output: results/<input basename>result.txt");
                    return null;
                }
                default -> {
                    // A leading path is also accepted, using the default algorithm.
                }
            }
        }
        int optionCount = args.length - start;
        if (optionCount > (algorithm == Algorithm.WEIGHTED ? 3 : 1)) {
            throw new IllegalArgumentException("Too many arguments. Run with --help for usage.");
        }
        Path directory = projectDirectory();
        Path connections = optionCount >= 1 ? Path.of(args[start]) : directory.resolve("data/demo-connections.csv");
        int ruleCost = optionCount >= 2 ? parseCost(args[start + 1]) : 8;
        int exceptionCost = optionCount >= 3 ? parseCost(args[start + 2]) : 2;

        String name = connections.getFileName().toString();
        int extension = name.lastIndexOf('.');
        String basename = extension > 0 ? name.substring(0, extension) : name;
        Path result = directory.resolve("results").resolve(basename + "result.txt");
        return new Options(algorithm, connections, result, ruleCost, exceptionCost);
    }

    private static int parseCost(String argument) {
        int cost = Integer.parseInt(argument);
        if (cost < 0) {
            throw new IllegalArgumentException("Costs must be nonnegative: " + argument);
        }
        return cost;
    }

    private static Path projectDirectory() {
        Path current = Path.of("").toAbsolutePath();
        if (current.endsWith("core") && Files.isRegularFile(current.resolve("pom.xml"))) {
            return current.getParent();
        }
        return current;
    }
}
