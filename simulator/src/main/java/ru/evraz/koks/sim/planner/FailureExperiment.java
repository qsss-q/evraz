package ru.evraz.koks.sim.planner;

import ru.evraz.koks.sim.SimConfig;
import ru.evraz.koks.sim.Simulator;
import java.util.ArrayList;
import java.util.List;

/** Эксперимент 1: исходные пять режимов, десять seed, 24 ч, B1 без форсирования. */
public final class FailureExperiment {
    private FailureExperiment() {}
    public static final int REPETITIONS = 10;
    public static final int WINDOW_MIN = 1440;
    public record Mode(String name, double jam, double heat) {}
    public record Row(Mode mode, double onTimePct, double overholdPer100,
                      double meanIntervalMin, double meanDischarges, double meanDelayMin,
                      double maxOverholdMin, double deltaPctPoints) {}
    public static final List<Mode> MODES = List.of(
            new Mode("Без отказов", 0, 0),
            new Mode("Штатный режим", 0.004, 0.0008),
            new Mode("Отказы выталкивания", 0.02, 0),
            new Mode("Отказы обогрева", 0, 0.005),
            new Mode("Комбинированный", 0.02, 0.005));
    public static SimConfig config(double jam, double heat, long seed) {
        return new SimConfig(69, "9-2", 840, 830, 5,
                1.26, 2.0, 1.0, 1.0, jam, 60,
                1.0, 2.0, 5.0, 40.0, heat, 30, seed);
    }
    public static List<Row> run() {
        var rows = new ArrayList<Row>();
        double baseline = Double.NaN;
        for (var mode : MODES) {
            double onTime = 0, overhold = 0, intervals = 0, discharges = 0, delay = 0, maxOver = 0;
            int intervalRuns = 0;
            for (long seed = 1; seed <= REPETITIONS; seed++) {
                var sim = new Simulator(config(mode.jam(), mode.heat(), seed * 7919L));
                sim.advance(WINDOW_MIN);
                var m = Metrics.compute(sim, 0, WINDOW_MIN, 5, sim.config().cokingMin(), sim.config().loadMin());
                int n = m.totalDischarges();
                if (n == 0) throw new IllegalStateException("Нет выдач в суточном сценарии " + mode.name());
                onTime += 100.0 * (n - m.lateCount()) / n;
                long over = sim.dischargeHistory().stream()
                        .filter(r -> r.actualMin() - r.readyAtMin() > sim.config().toleranceMin() + 1e-9).count();
                overhold += 100.0 * over / n;
                if (n > 1) {
                    var history = sim.dischargeHistory();
                    intervals += (history.get(n - 1).actualMin() - history.get(0).actualMin()) / (n - 1);
                    intervalRuns++;
                }
                discharges += n;
                delay += m.totalDelayMin();
                maxOver = Math.max(maxOver, m.maxOverholdMin());
            }
            double pct = onTime / REPETITIONS;
            if (rows.isEmpty()) baseline = pct;
            rows.add(new Row(mode, pct, overhold / REPETITIONS,
                    intervalRuns == 0 ? Double.NaN : intervals / intervalRuns,
                    discharges / REPETITIONS, delay / REPETITIONS, maxOver, pct - baseline));
        }
        return List.copyOf(rows);
    }
}
