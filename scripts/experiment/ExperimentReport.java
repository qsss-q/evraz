import ru.evraz.koks.sim.planner.*;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Generates the tables for slides 10, 12, 20 using the actual simulator. */
public final class ExperimentReport {
    public static void main(String[] args) {
        var out = new PrintWriter(System.out, true, StandardCharsets.UTF_8);
        out.println("COKE PLAN — пересчёт после разделения политик диспетчеризации (v2)");
        out.println("Java 21. B1 = без форсирования; B2/B3 = с разрешённым пределом форсирования.");
        out.println("Эксперимент 1: 5 режимов × 10 повторов, 1440 мин, seed = 7919 × 1..10.");
        out.println("Сценарий;Вероятность тугого хода на выдачу;Отказы обогрева на печь·час;В допуске %;Передержки на 100;Средний интервал мин;Среднее число выдач;Средняя сумма задержек мин;Максимальная передержка мин;ΔP к безотказному режиму п.п.");
        var first = FailureExperiment.run();
        for (var r : first) out.printf(Locale.ROOT, "%s;%.4f;%.4f;%.6f;%.6f;%.6f;%.1f;%.6f;%.6f;%.6f%n",r.mode().name(),r.mode().jam(),r.mode().heat(),r.onTimePct(),r.overholdPer100(),r.meanIntervalMin(),r.meanDischarges(),r.meanDelayMin(),r.maxOverholdMin(),r.deltaPctPoints());
        out.printf(Locale.ROOT, "Комбинированный относительно штатного: ΔP = %.6f п.п.; частота передержек ×%.6f.%n",first.get(4).onTimePct()-first.get(1).onTimePct(),first.get(4).overholdPer100()/first.get(1).overholdPer100());
        out.println();
        out.println("Эксперимент 2: seed 42, 69 печей, 9–2, общий снимок t=133, окно 1680 мин.");
        out.println("Отказ мин;Алгоритм;Выдачи;Просрочки свой план;Задержка свой план мин;Просрочки общая сетка;Задержка общая сетка мин;Простой машин мин;Ожидание печей мин;СКО интервалов мин;Макс. передержка мин;Нарушения H1/H4");
        for (int duration : new int[]{30,60,120}) {
            var rows = AlgorithmExperiment.run(duration).rows();
            for (var r : rows) out.printf(Locale.ROOT,"%d;%s;%d;%d;%.6f;%d;%.6f;%.6f;%.6f;%.6f;%.6f;%d%n",duration,r.code(),r.discharges(),r.ownLate(),r.ownDelayMin(),r.commonLate(),r.commonDelayMin(),r.machineIdleMin(),r.ovenWaitMin(),r.intervalStdMin(),r.maxOverholdMin(),r.violations());
        }
        var rows = AlgorithmExperiment.run(60).rows();
        var b1=rows.get(0); var b2=rows.get(1); var b3=rows.get(2);
        out.printf(Locale.ROOT,"60 мин: B2 против B1, снижение суммарной задержки от исходной сетки %.6f%%, ожидания готовых печей %.6f%%.%n",100*(1-b2.commonDelayMin()/b1.commonDelayMin()),100*(1-b2.ovenWaitMin()/b1.ovenWaitMin()));
        out.printf(Locale.ROOT,"60 мин: B3 против B2, снижение СКО %.6f%%; ожидание печей ×%.6f.%n",100*(1-b3.intervalStdMin()/b2.intervalStdMin()),b3.ovenWaitMin()/b2.ovenWaitMin());
        out.println("СКО B1 близко к нулю из-за постоянного интервала после отказа; это НЕ возврат к графику. Все выводы относятся к заданной модели, не к фактическому предприятию.");
        out.flush();
    }
}
