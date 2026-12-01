package ants;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.IntSummaryStatistics;

public class Main {
    public static void main(String[] args) throws IOException {
        Path path = args.length == 0 ? defaultCsvPath() : Path.of(args[0]);
        IntSummaryStatistics counts = new IntSummaryStatistics();

        ConnectionParser.forEachRule(path, rule ->
                counts.accept(rule.sourceIp() == null || rule.destinationIp() == null ? 1 : 0));

        System.out.printf("Parsed %,d rules. Rules with a blank IP: %,d.%n",
                counts.getCount(), counts.getSum());
    }

    private static Path defaultCsvPath() {
        Path fromRepository = Path.of("data", "connections.csv");
        return Files.isRegularFile(fromRepository)
                ? fromRepository
                : Path.of("..", "data", "connections.csv");
    }
}
