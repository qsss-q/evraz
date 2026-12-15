package ru.evraz.koks.sim.planner;

import ru.evraz.koks.sim.SimConfig;
import ru.evraz.koks.sim.Simulator;
import java.util.ArrayList;
import java.util.List;

/** Conditional forecast from a frozen live snapshot; never modifies the live simulator. */
public final class LiveComparison {
    private LiveComparison() {}
    public record Row(String code, String name, Metrics.Result metrics,
                      int commonLate, double commonDelayMin, int skipped) {}
    public record Result(double fromMin, double windowMin, double stepMin,
                         double toleranceMin, String seriality, List<Row> rows) {}

    public static Result run(Simulator.BatteryState source, List<String> codes,
                             double stepOverride, double window) {
        if (!Double.isFinite(window) || window < 60 || window > 10080)
            throw new IllegalArgumentException("Горизонт сравнения: от 60 до 10080 мин");
        var c = source.config();
        var silent = new SimConfig(c.ovenCount(), c.seriality(), c.cycleMin(), c.cokingMin(),
                c.toleranceMin(), c.pitchM(), c.pushMin(), c.doorRemoveMin(), c.doorInstallMin(),
                0, c.pushJamRepairMin(), c.takeMin(), c.unloadMin(), c.loadMin(),
                c.towerDistanceM(), 0, c.ovenFaultRepairMin(), c.seed());
        // Remove already sampled future heating faults, not existing recoveries or a forced jam.
        var snapshot = source.withConfig(silent);
        double from = snapshot.simMin(), to = from + window;
        double step = Double.isFinite(stepOverride) && stepOverride > 0
                ? stepOverride : c.cycleMin() / c.ovenCount();
        var rows = new ArrayList<Row>();
        for (String code : codes) {
            var algo = ScheduleAlgorithms.byCode(code);
            var copy = Simulator.restore(snapshot);
            while (copy.simMinutes() < to - 1e-9) {
                var input = ScheduleInput.of(copy, Integer.MAX_VALUE, step);
                var plan = algo.build(input);
                copy.setPlan(plan, algo.dispatchGapMin(input));
                long target = (long)Math.min(Math.ceil(plan[plan.length - 1]), Math.ceil(to));
                copy.advance(Math.max(1, target - (long)copy.simMinutes()));
            }
            var m = Metrics.compute(copy, from, to, c.toleranceMin(), c.cokingMin(), c.loadMin(), snapshot.dischargeHistory().size());
            // Only new records, starting at the snapshot's next slot. Unavailable ovens
            // consume slots too; do not shift all subsequent nominal times after a skip.
            int slot = snapshot.nextIssue();
            int[] order = copy.order();
            int late = 0;
            double delay = 0;
            var history = copy.dischargeHistory();
            for (int i = snapshot.dischargeHistory().size(); i < history.size(); i++) {
                var r = history.get(i);
                int walked = 0;
                while (order[slot % order.length] != r.ovenNo() && walked < order.length) {
                    if (copy.ovenAvailable(order[slot % order.length]))
                        throw new IllegalStateException("Нарушено соответствие общей сетке");
                    slot++; walked++;
                }
                if (walked == order.length) throw new IllegalStateException("Печь отсутствует в общей сетке");
                double d = r.actualMin() - (++slot) * step;
                if (r.actualMin() > to + 1e-9) continue;
                if (d > c.toleranceMin() + 1e-9) late++;
                delay += Math.max(0, d);
            }
            rows.add(new Row(code, algo.title(), m, late, delay, copy.skipped() - snapshot.skipped()));
        }
        return new Result(from, window, step, c.toleranceMin(), c.seriality(), List.copyOf(rows));
    }
}
