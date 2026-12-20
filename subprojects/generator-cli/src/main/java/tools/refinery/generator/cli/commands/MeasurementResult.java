package tools.refinery.generator.cli.commands;

import tools.refinery.measurement.MeasuredTransitionRule;

import java.util.List;

public record MeasurementResult(String timestamp,
								RunConfiguration config,
								int actualSteps,
								long initializationTime,
								List<MeasuredTransitionRule.TransitionStats> transitionStats,
								long heapUsedAfterGcBeforeRun) {
	public MeasurementResult(String timestamp, RunConfiguration config, int actualSteps, long initializationTime,
							 List<MeasuredTransitionRule.TransitionStats> transitionStats) {
		this(timestamp, config, actualSteps, initializationTime, transitionStats, -1);
	}
}
