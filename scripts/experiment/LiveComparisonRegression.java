import java.util.List;
import ru.evraz.koks.sim.*;
import ru.evraz.koks.sim.planner.*;

/** Standalone regression for the current-state forecast. */
public final class LiveComparisonRegression {
    private static int checks;
    private static final List<String> CODES = List.of("b1_fifo", "b2_idle", "b3_smooth");
    private static void check(boolean ok, String message) {
        checks++;
        if (!ok) throw new AssertionError(message);
    }
    private static LiveComparison.Result run(Simulator sim, double step) {
        var snapshot = sim.exportState();
        var result = LiveComparison.run(snapshot, CODES, step, 1680);
        check(result.equals(LiveComparison.run(snapshot, CODES, step, 1680)), "repeatability");
        check(sim.simMinutes() == snapshot.simMin() && sim.dischargeHistory().equals(snapshot.dischargeHistory())
                && sim.nextIssue() == snapshot.nextIssue() && sim.skipped() == snapshot.skipped(), "live untouched");
        for (var row : result.rows()) {
            check(row.metrics().machineIdleMin() >= 0 && row.metrics().machineIdleMin() <= 6720 + 1e-6, "idle bound");
            check(row.commonLate() <= row.metrics().totalDischarges(), "late count bound");
            check(row.commonDelayMin() >= 0, "delay bound");
        }
        return result;
    }
    public static void main(String[] args) {
        var cfg = FailureExperiment.config(0,0,42);
        var clean = new Simulator(cfg);
        run(clean, Double.NaN);
        var failed = new Simulator(cfg);
        failed.advance(13); failed.injectFailure(Simulator.FailureType.PUSH_JAM); failed.advance(120);
        var result = run(failed, Double.NaN);
        var lab = AlgorithmExperiment.run(60);
        for (int i=0;i<3;i++) {
            var row=result.rows().get(i); var expected=lab.rows().get(i);
            check(row.metrics().totalDischarges()==expected.discharges(), "lab count");
            check(row.commonLate()==expected.commonLate(), "lab common late");
            check(Math.abs(row.commonDelayMin()-expected.commonDelayMin())<1e-6, "lab delay");
        }
        failed.setOvenAvailable(failed.order()[failed.nextIssue()%failed.ovenCount()], false, "test");
        var skipped=run(failed, 15);
        check(skipped.rows().stream().allMatch(r->r.skipped()>0), "skips preserved");
        failed.setMachineDown(MachineKind.PUSHING,0);
        var stopped=run(failed, Double.NaN);
        check(stopped.rows().stream().allMatch(r->r.metrics().totalDischarges()==0), "down until operator returns machine");
        // An already sampled future heating failure must not fire in a conditional forecast.
        var hot = new Simulator(FailureExperiment.config(0,0.005,42));
        var source=hot.exportState();
        var silent=Simulator.restore(source.withConfig(cfg));
        silent.advance(1680);
        check(silent.exportState().ovenFaults()==source.ovenFaults(), "future heating disabled on restore");
        run(hot, Double.NaN);
        hot.injectOvenHeatingFault(hot.order()[hot.nextIssue()%hot.ovenCount()]);
        run(hot, Double.NaN);
        System.out.println("LIVE COMPARISON REGRESSION OK: "+checks+" assertions");
    }
}
