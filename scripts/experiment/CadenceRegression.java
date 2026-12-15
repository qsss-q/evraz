import java.util.*;
import ru.evraz.koks.sim.*;
import ru.evraz.koks.sim.planner.*;

/** Independent executable check; no Gradle/JUnit dependencies. */
public final class CadenceRegression {
    private static final double EPS = 1e-7;
    private static int checks;
    private static void check(boolean ok, String message) {
        checks++;
        if (!ok) throw new AssertionError(message);
    }
    private static void verifyHistory(Simulator sim, double gap, int from) {
        var history = sim.dischargeHistory();
        int[] order = sim.order();
        for (int i = 0; i < history.size(); i++) {
            var r = history.get(i);
            check(r.ovenNo() == order[i % order.length], "seriality");
            check(r.actualMin() + EPS >= r.readyAtMin(), "readiness");
            check(r.actualMin() + EPS >= r.plannedMin(), "plan lower bound");
            if (i > 0 && i >= from) check(r.actualMin() - history.get(i-1).actualMin() + EPS >= gap, "cadence");
        }
        long late = history.stream().filter(r -> r.actualMin() - r.plannedMin() > sim.config().toleranceMin() + 1e-9).count();
        check(late == sim.lateCount(), "live counter vs measured late count");
    }
    public static void main(String[] args) {
        var cfg = FailureExperiment.config(0,0,42);
        var nominal = new Simulator(cfg);
        nominal.advance(1440);
        check(nominal.discharges()==118 && nominal.lateCount()==0, "nominal baseline");
        verifyHistory(nominal, nominal.deltaMin(), 0);
        var clean = new Simulator(cfg);
        clean.advance(60);
        var in = ScheduleInput.of(clean, 69);
        var grid = new B1Fifo().build(in);
        for (var a : ScheduleAlgorithms.all()) {
            var plan = a.build(in);
            for (int i=0; i<grid.length; i++) check(Math.abs(plan[i]-grid[i]) < EPS, "no-fault plans agree");
        }
        for (int duration : new int[]{30,60,120}) {
            var base = new Simulator(new SimConfig(69,"9-2",840,830,5,1.26,2,1,1,0,duration,1,2,5,40,0,30,42));
            base.advance(13);
            base.injectFailure(Simulator.FailureType.PUSH_JAM);
            base.advance(120);
            var snap = base.exportState();
            for (var a : ScheduleAlgorithms.all()) {
                var sim = Simulator.restore(snap);
                var input = ScheduleInput.of(sim, Integer.MAX_VALUE);
                double[] plan = a.build(input);
                double gap = a.dispatchGapMin(input);
                sim.setPlan(plan,gap);
                var forecast = sim.forecast(10);
                var restored = Simulator.restore(sim.exportState());
                check(restored.dispatchGapMin() == gap, "snapshot keeps strategy");
                int first = sim.discharges();
                sim.advance(360);
                restored.advance(360);
                check(sim.dischargeHistory().equals(restored.dischargeHistory()), "restore replay identical");
                verifyHistory(sim,gap,first);
                for(int i=0; i<forecast.size() && first+i<sim.discharges(); i++) {
                    var fact=sim.dischargeHistory().get(first+i);
                    check(fact.ovenNo()==forecast.get(i).ovenNo(), "forecast order");
                    check(Math.abs(fact.actualMin()-forecast.get(i).predictedStartMin())<EPS, "forecast vs deterministic execution");
                }
            }
            var r=AlgorithmExperiment.run(duration);
            check(r.equals(AlgorithmExperiment.run(duration)), "repeatable lab");
            var rows=r.rows();
            check(rows.get(1).commonDelayMin() < rows.get(0).commonDelayMin(), "B2 improves actual baseline delay");
            check(rows.get(1).ovenWaitMin() < rows.get(0).ovenWaitMin(), "B2 improves waiting");
            check(rows.get(2).intervalStdMin() < rows.get(1).intervalStdMin(), "B3 smoother than B2");
        }
        var continuous=new Simulator(SimConfig.defaults()); continuous.advance(2000);
        var split=new Simulator(SimConfig.defaults()); split.advance(700); split=Simulator.restore(split.exportState()); split.advance(1300);
        check(continuous.dischargeHistory().equals(split.dischargeHistory()), "split run matches continuous");
        var minute=new Simulator(SimConfig.defaults()); for (int i=0;i<2000;i++) minute.advance(1);
        check(continuous.dischargeHistory().equals(minute.dischargeHistory()), "minute-by-minute equals continuous");
        check(FailureExperiment.run().equals(FailureExperiment.run()), "all 50 scenarios reproduce");
        System.out.println("CADENCE REGRESSION OK: " + checks + " assertions");
    }
}
