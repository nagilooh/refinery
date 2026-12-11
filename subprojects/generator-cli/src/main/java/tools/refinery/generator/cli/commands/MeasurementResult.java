package tools.refinery.generator.cli.commands;

import tools.refinery.measurement.MeasuredTransitionRule;

import java.util.List;

/**
 * Plain-valued result of one measured iteration. Must not reference the model, so that keeping a result does not
 * keep the model reachable.
 *
 * @param heapUsedAfterGcBeforeRun bytes of heap in use after a full GC right before the iteration, or -1 if unknown
 */
public record MeasurementResult(String timestamp,
								RunConfiguration config,
								long initializationTime,
								List<MeasuredTransitionRule.TransitionStats> transitionStats,
								long heapUsedAfterGcBeforeRun) {
	public MeasurementResult(String timestamp, RunConfiguration config, long initializationTime,
							 List<MeasuredTransitionRule.TransitionStats> transitionStats) {
		this(timestamp, config, initializationTime, transitionStats, -1);
	}
}
