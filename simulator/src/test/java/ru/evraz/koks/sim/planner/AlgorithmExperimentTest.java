package ru.evraz.koks.sim.planner;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AlgorithmExperimentTest {
    @Test void repeatableScenarios() {
        for (int duration : new int[]{30,60,120}) {
            var result = AlgorithmExperiment.run(duration);
            assertEquals(result, AlgorithmExperiment.run(duration));
            assertEquals(3, result.rows().size());
            for (var row : result.rows()) {
                assertTrue(row.discharges() > 0);
                assertTrue(row.commonLate() <= row.discharges());
                assertTrue(row.ownLate() <= row.discharges());
            }
        }
    }
    @Test void reference60Minutes() {
        var rows = AlgorithmExperiment.run(60).rows();
        assertEquals(138, rows.get(0).discharges());
        assertEquals(138, rows.get(1).discharges());
        assertEquals(138, rows.get(2).discharges());
        assertEquals(138, rows.get(0).commonLate());
        assertEquals(52, rows.get(1).commonLate());
        assertEquals(0, rows.get(1).ownLate());
        assertEquals(4.9086564, rows.get(2).intervalStdMin(), 1e-6);
        assertEquals(0, rows.get(0).intervalStdMin(), 1e-8);
        assertTrue(rows.get(1).commonDelayMin() < rows.get(0).commonDelayMin());
        assertTrue(rows.get(1).ovenWaitMin() < rows.get(0).ovenWaitMin());
        assertTrue(rows.get(2).intervalStdMin() < rows.get(1).intervalStdMin());
    }
    @Test void invalidDuration() { assertThrows(IllegalArgumentException.class, () -> AlgorithmExperiment.run(0)); }
}
