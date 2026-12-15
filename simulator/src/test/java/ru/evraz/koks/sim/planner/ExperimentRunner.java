package ru.evraz.koks.sim.planner;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import ru.evraz.koks.sim.Simulator;

import java.util.Locale;

/**
 * Эксперимент для слайдов 10–11. Ручной запуск — при обычной сборке
 * пропускается (Assumptions), чтобы 50 суточных прогонов не гонялись
 * на каждый тест:
 * {@code EXPERIMENT=1 bash gradlew test --tests "*ExperimentRunner"}
 * Пять режимов отказов × 10 повторов, окно 24 ч, базовый сценарий (сетка k·Δt,
 * как B1 без плана и без форсирования). Плюс сравнение B1/B2/B3 на одном входе — реплей с той же
 * точки, тот же seed, перепланирование на границе плана.
 */
class ExperimentRunner {

    @Test
    void run() {
        Assumptions.assumeTrue(Boolean.getBoolean("experiment") || System.getenv("EXPERIMENT") != null,
                "ручной эксперимент: запускать с EXPERIMENT=1 (env) или -Pexperiment=1");
        System.err.println("EXPERIMENT-BEGIN");
        System.err.println("| Режим | В допуске, % | Передержки / 100 | Ср. интервал | Ср. выдач | Ср. суммарная задержка | Макс. передержка | ΔP к безотказному | ");
        for (var row : FailureExperiment.run()) {
            System.err.printf(Locale.ROOT, "| %s | %.1f | %.1f | %.2f | %.1f | %.1f | %.1f | %.1f |%n",
                    row.mode().name(), row.onTimePct(), row.overholdPer100(), row.meanIntervalMin(),
                    row.meanDischarges(), row.meanDelayMin(), row.maxOverholdMin(), row.deltaPctPoints());
        }

        // Сравнение B1/B2/B3: отказ в начале окна, детерминированный реплей
        System.err.println();
        System.err.println("Сравнение алгоритмов: тугой ход на 2-й выдаче, окно 2 оборота с момента планирования");
        System.err.println("| Алгоритм | Просрочено (M1) | Суммарно, мин (M2) | Равномерность ОЕЭ % (M3) | Простой, мин (M5) | Разброс интервалов (M8) | Макс. передержка (M9) |");
        System.err.println("|---|---|---|---|---|---|---|");
        var base = new Simulator(FailureExperiment.config(0.0, 0.0, 42L));
        base.advance(13);
        base.injectFailure(Simulator.FailureType.PUSH_JAM);
        base.advance(120);
        double from = base.simMinutes();
        var snapshot = base.exportState();
        for (var algo : ScheduleAlgorithms.all()) {
            // реплей с перепланированием на границе каждого плана — как живая система
            var copy = Simulator.restore(snapshot);
            double to = from + 2 * 840;
            while (copy.simMinutes() < to - 1e-9) {
                var in = ScheduleInput.of(copy, Integer.MAX_VALUE);
                double[] plan = algo.build(in);
                copy.setPlan(plan, algo.dispatchGapMin(in));
                copy.advance(Math.max(1, (long) Math.min(Math.ceil(plan[plan.length - 1]), Math.ceil(to)) - copy.simMinutes()));
            }
            var m = Metrics.compute(copy, from, to, 5, 830, 5);
            System.err.printf(Locale.ROOT, "| %s | %d | %.0f | %.1f | %.0f | %.2f | %.0f |%n",
                    algo.code(), m.lateCount(), m.totalDelayMin(),
                    Double.isFinite(m.oeeUniformityPct()) ? m.oeeUniformityPct() : Double.NaN,
                    m.machineIdleMin() + m.ovenWaitMin(), m.intervalStdMin(), m.maxOverholdMin());
        }
        System.err.println("EXPERIMENT-END");
    }

}
