import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Random;
import java.util.Scanner;
import java.util.Set;
import java.util.TreeSet;

// One household with 12 months of readings (index 11 = latest month)
class Household {
    static final int MONTHS = 12;
    static final double HIGH_USAGE = 600;    // kWh in the latest month
    static final double BIG_INCREASE = 30;   // percent
    static final double MIN_INCREASE = 100;  // kWh

    final String id;
    final double[] months = new double[MONTHS];
    double total;        // 12-month consumption
    double maxIncrease;  // largest month-to-month increase
    int spikes;          // number of sudden jumps

    Household(String id, double[] readings) {
        this.id = id;
        System.arraycopy(readings, 0, months, 0, MONTHS);
        calculate();
    }

    // Drops the oldest month and adds the newest one
    void addReading(double kwh) {
        System.arraycopy(months, 1, months, 0, MONTHS - 1);
        months[MONTHS - 1] = kwh;
        calculate();
    }

    // Computed once per change, so sorting does not repeat the work
    private void calculate() {
        total = months[0];
        maxIncrease = months[1] - months[0];
        spikes = 0;
        for (int i = 1; i < MONTHS; i++) {
            total += months[i];
            double increase = months[i] - months[i - 1];
            maxIncrease = Math.max(maxIncrease, increase);
            boolean bigPercent = months[i - 1] == 0
                    || increase / months[i - 1] * 100 >= BIG_INCREASE;
            if (increase >= MIN_INCREASE && bigPercent) spikes++;
        }
    }

    double latest() {
        return months[MONTHS - 1];
    }

    // Higher number = more urgent
    int priority() {
        int score = latest() >= HIGH_USAGE ? 1 : 0;
        if (spikes >= 1) score++;
        if (spikes >= 2) score++;   // repeated spikes
        return score;
    }

    String status() {
        List<String> reasons = new ArrayList<>();
        if (latest() >= HIGH_USAGE) reasons.add("High usage");
        if (spikes == 1) reasons.add("Spike");
        if (spikes >= 2) reasons.add("Repeated spikes");
        return reasons.isEmpty() ? "Normal" : String.join(" + ", reasons);
    }
}

// Holds the data structures and the algorithms
class AuditSystem {
    static final Comparator<Household> BY_ID = Comparator.comparing((Household h) -> h.id);

    static final Comparator<Household> BY_TOTAL =
            Comparator.comparingDouble((Household h) -> h.total).reversed().thenComparing(BY_ID);

    static final Comparator<Household> BY_INCREASE =
            Comparator.comparingDouble((Household h) -> h.maxIncrease).reversed().thenComparing(BY_ID);

    // ID is the final tie-breaker, so the TreeSet never drops equal households
    static final Comparator<Household> BY_URGENCY =
            Comparator.comparingInt((Household h) -> h.priority()).reversed()
                    .thenComparing(BY_INCREASE);

    private final Map<String, Household> records = new HashMap<>();
    private final TreeSet<Household> auditList = new TreeSet<>(BY_URGENCY);
    private final Set<String> audited = new HashSet<>();

    int size() { return records.size(); }
    int waiting() { return auditList.size(); }
    Household find(String id) { return records.get(id); }
    boolean isAudited(String id) { return audited.contains(id); }
    Iterable<Household> auditList() { return auditList; }

    void add(Household h, boolean alreadyAudited) {
        records.put(h.id, h);
        if (alreadyAudited) audited.add(h.id);
        else if (h.priority() > 0) auditList.add(h);
    }

    // O(log n): remove BEFORE changing the values, then insert again
    void newReading(Household h, double kwh) {
        auditList.remove(h);
        audited.remove(h.id);
        h.addReading(kwh);
        if (h.priority() > 0) auditList.add(h);
    }

    Household auditNext() {
        Household h = auditList.pollFirst();
        if (h != null) audited.add(h.id);
        return h;
    }

    // Min-heap of size n: O(records log n)
    List<Household> top(int n, Comparator<Household> order) {
        PriorityQueue<Household> heap = new PriorityQueue<>(order.reversed());
        for (Household h : records.values()) {
            heap.add(h);
            if (heap.size() > n) heap.poll();   // remove the weakest
        }
        List<Household> result = new ArrayList<>();
        while (!heap.isEmpty()) result.add(heap.poll());
        Collections.reverse(result);
        return result;
    }

    // Merge sort of all records: O(n log n)
    Household[] sortAll(Comparator<Household> order) {
        Household[] data = records.values().toArray(new Household[0]);
        mergeSort(data, new Household[data.length], 0, data.length, order);
        return data;
    }

    private void mergeSort(Household[] data, Household[] temp, int from, int to,
                           Comparator<Household> order) {
        if (to - from <= 1) return;
        int middle = (from + to) / 2;
        mergeSort(data, temp, from, middle, order);
        mergeSort(data, temp, middle, to, order);

        System.arraycopy(data, from, temp, from, to - from);
        int i = from, j = middle;
        for (int k = from; k < to; k++) {
            if (j >= to || (i < middle && order.compare(temp[i], temp[j]) <= 0)) {
                data[k] = temp[i++];
            } else {
                data[k] = temp[j++];
            }
        }
    }
}

// Reads and writes CSV files: ID,M1..M12,Audited
class CsvFile {
    static boolean validId(String id) {
        return id.matches("[A-Z0-9_-]+");
    }

    // Rejects the whole file if any line is wrong, so no record is silently lost
    static AuditSystem load(File file) throws IOException {
        AuditSystem system = new AuditSystem();
        try (BufferedReader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
            String line;
            int number = 0;
            while ((line = reader.readLine()) != null) {
                number++;
                line = line.replace("\uFEFF", "").trim().toUpperCase();
                if (line.isEmpty() || (number == 1 && line.startsWith("ID,"))) continue;

                String[] parts = line.split(",");
                String problem = "Line " + number + " is invalid: " + line;
                if (parts.length < 13 || parts.length > 14) throw new IOException(problem);

                String id = parts[0].trim();
                if (!validId(id) || system.find(id) != null) throw new IOException(problem);

                double[] readings = new double[Household.MONTHS];
                for (int i = 0; i < readings.length; i++) {
                    try {
                        readings[i] = Double.parseDouble(parts[i + 1].trim());
                    } catch (NumberFormatException e) {
                        throw new IOException(problem);
                    }
                    if (!Double.isFinite(readings[i]) || readings[i] < 0) {
                        throw new IOException(problem);
                    }
                }
                boolean done = parts.length == 14 && parts[13].trim().equals("YES");
                system.add(new Household(id, readings), done);
            }
        }
        if (system.size() == 0) throw new IOException("The file has no records.");
        return system;
    }

    static boolean save(AuditSystem system, File file) {
        try (PrintWriter out = new PrintWriter(file, "UTF-8")) {
            out.println("ID,M1,M2,M3,M4,M5,M6,M7,M8,M9,M10,M11,M12,Audited");
            for (Household h : system.sortAll(AuditSystem.BY_TOTAL)) {
                StringBuilder row = new StringBuilder(h.id);
                for (double kwh : h.months) row.append(',').append(kwh);
                row.append(',').append(system.isAudited(h.id) ? "YES" : "NO");
                out.println(row);
            }
            if (out.checkError()) throw new IOException("write failed");
            System.out.println("Saved to " + file.getAbsolutePath());
            return true;
        } catch (IOException e) {
            System.out.println("Could not save (is the file open in Excel?): " + e.getMessage());
            return false;
        }
    }
}

// The menu
public class EnergyAuditSystem {
    static final File DATA_FILE = new File("households.csv");
    static final Scanner input = new Scanner(System.in);
    static AuditSystem system;

    public static void main(String[] args) {
        if (DATA_FILE.exists()) {
            try {
                system = CsvFile.load(DATA_FILE);
            } catch (IOException e) {
                System.out.println("Cannot load households.csv. " + e.getMessage());
                System.out.println("Fix or move the file, then run again.");
                return;
            }
        } else {
            system = sampleData(5000);
            System.out.println("No households.csv found, so sample data was created.");
        }
        System.out.println("Loaded " + system.size() + " households.");

        boolean running = true;
        while (running) {
            System.out.println("\n===== ELECTRICITY MONITORING SYSTEM =====");
            System.out.println("1. Highest consumption (12-month total)");
            System.out.println("2. Largest monthly increases");
            System.out.println("3. View energy audit list");
            System.out.println("4. Audit next household");
            System.out.println("5. Search household");
            System.out.println("6. Add household / new monthly reading");
            System.out.println("7. Save full sorted report");
            System.out.println("8. Load another CSV file");
            System.out.println("0. Save and exit");

            switch (readInt("Choose: ")) {
                case 1: showTop(AuditSystem.BY_TOTAL); break;
                case 2: showTop(AuditSystem.BY_INCREASE); break;
                case 3: showAuditList(); break;
                case 4: auditNext(); break;
                case 5: search(); break;
                case 6: addOrUpdate(); break;
                case 7: CsvFile.save(system, new File("report.csv")); break;
                case 8: loadOther(); break;
                case 0: running = !CsvFile.save(system, DATA_FILE); break;
                default: System.out.println("Invalid choice.");
            }
        }
    }

    static AuditSystem sampleData(int count) {
        AuditSystem data = new AuditSystem();
        Random random = new Random(42);
        for (int i = 1; i <= count; i++) {
            double base = 80 + random.nextInt(521);
            double[] readings = new double[Household.MONTHS];
            for (int m = 0; m < readings.length; m++) {
                readings[m] = base + random.nextInt(71) - 35;
            }
            if (random.nextInt(100) < 5) {   // 5% get one or two spikes
                int times = 1 + random.nextInt(2);
                for (int s = 0; s < times; s++) {
                    readings[1 + random.nextInt(11)] += 150 + random.nextInt(151);
                }
            }
            data.add(new Household(String.format("H%05d", i), readings), false);
        }
        return data;
    }

    static void showTop(Comparator<Household> order) {
        int n = readInt("How many to show? ");
        if (n <= 0) {
            System.out.println("Enter a number above 0.");
            return;
        }
        printHeader();
        for (Household h : system.top(n, order)) print(h);
    }

    static void showAuditList() {
        System.out.println("Households waiting for audit: " + system.waiting());
        printHeader();
        int shown = 0;
        for (Household h : system.auditList()) {
            if (shown++ == 20) break;
            print(h);
        }
    }

    static void auditNext() {
        Household h = system.auditNext();
        if (h == null) {
            System.out.println("No households waiting for audit.");
            return;
        }
        System.out.println("Now auditing:");
        printHeader();
        print(h);
    }

    static void search() {
        Household h = system.find(readText("Household ID (e.g. H00001): "));
        if (h == null) {
            System.out.println("Household not found.");
            return;
        }
        printHeader();
        print(h);
        System.out.print("Monthly kWh (oldest to latest):");
        for (double kwh : h.months) System.out.printf(" %.0f", kwh);
        System.out.println(system.isAudited(h.id) ? "\n(Already audited)" : "");
    }

    static void addOrUpdate() {
        String id = readText("Household ID: ");
        if (!CsvFile.validId(id)) {
            System.out.println("Use only letters, numbers, - or _");
            return;
        }
        Household h = system.find(id);
        if (h != null) {
            system.newReading(h, readKwh("New month kWh: "));
        } else {
            System.out.println("New household. Enter 12 months, oldest first.");
            double[] readings = new double[Household.MONTHS];
            for (int m = 0; m < readings.length; m++) {
                readings[m] = readKwh("Month " + (m + 1) + " kWh: ");
            }
            h = new Household(id, readings);
            system.add(h, false);
        }
        System.out.println("Updated. Status: " + h.status());
    }

    static void loadOther() {
        System.out.print("CSV file name: ");
        File file = new File(input.nextLine().trim());
        try {
            AuditSystem loaded = CsvFile.load(file);
            String answer = readText("Replace current data with " + loaded.size() + " records? (Y/N): ");
            if (answer.equals("Y")) system = loaded;
        } catch (IOException e) {
            System.out.println("Could not load: " + e.getMessage());
        }
    }

    static void printHeader() {
        System.out.printf("%-10s %10s %11s %12s %7s  %s%n",
                "ID", "Latest", "12-mo total", "Max increase", "Spikes", "Status");
    }

    static void print(Household h) {
        System.out.printf("%-10s %10.1f %11.1f %12.1f %7d  %s%n",
                h.id, h.latest(), h.total, h.maxIncrease, h.spikes, h.status());
    }

    static String readText(String message) {
        System.out.print(message);
        return input.nextLine().trim().toUpperCase();
    }

    // Whole numbers only, so 0.5 is rejected instead of becoming 0
    static int readInt(String message) {
        while (true) {
            try {
                return Integer.parseInt(readText(message));
            } catch (NumberFormatException e) {
                System.out.println("Please enter a whole number.");
            }
        }
    }

    static double readKwh(String message) {
        while (true) {
            try {
                double value = Double.parseDouble(readText(message));
                if (Double.isFinite(value) && value >= 0) return value;
            } catch (NumberFormatException e) {
                // fall through to the message below
            }
            System.out.println("Please enter 0 or a positive number.");
        }
    }
}
