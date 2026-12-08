package tools.refinery.generator.cli.commands;

import tools.refinery.logic.dnf.RelationalQuery;
import tools.refinery.measurement.MeasuredTransitionRule;
import tools.refinery.store.transition.system.statespace.Transition;

import java.util.List;
import java.util.Map;

public record MeasurementResult(String timestamp,
								RunConfiguration config,
								long initializationTime,
								List<MeasuredTransitionRule.TransitionStats> transitionStats) {
}
