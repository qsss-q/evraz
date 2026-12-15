package ru.evraz.koks.sim.planner;

/**
 * B1 FIFO — равномерный эталон (docs/05 §5). Выдачи строго по базовой сетке
 * k·Δt, готовность печей и занятость машин не учитываются: все срывы
 * «съезжают» на следующие печи цикла. Политика исполнения не разрешает
 * форсирование: соседние фактические выдачи разделяет не менее Δt.
 * Это явно заданная контрольная стратегия, не универсальное правило завода.
 */
public final class B1Fifo implements ScheduleAlgorithm {

    @Override
    public String code() { return "b1_fifo"; }

    @Override
    public String title() { return "B1 FIFO"; }

    @Override
    public double dispatchGapMin(ScheduleInput input) { return input.deltaMin(); }

    @Override
    public double[] build(ScheduleInput input) {
        double[] plan = new double[input.horizon()];
        for (int k = 0; k < plan.length; k++)
            plan[k] = input.slot(k);
        return ScheduleAlgorithm.monotone(plan);
    }
}
