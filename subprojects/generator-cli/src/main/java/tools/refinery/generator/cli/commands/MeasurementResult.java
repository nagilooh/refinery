package tools.refinery.generator.cli.commands;

import tools.refinery.measurement.MeasuredTransitionRule;

import java.util.List;

public record MeasurementResult(String timestamp,
								RunConfiguration config,
								int actualSteps,
								long loadingTime,
								long initializationTime,
								List<MeasuredTransitionRule.TransitionStats> transitionStats,
								long heapUsedAfterGcBeforeRun,
								long heapUsedAfterGcAfterLoad,
								long heapUsedAfterGcAfterInit,
								long heapUsedAfterGcAfterSteps) {
}
