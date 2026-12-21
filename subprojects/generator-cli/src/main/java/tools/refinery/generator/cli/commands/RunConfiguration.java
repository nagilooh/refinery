package tools.refinery.generator.cli.commands;

import tools.refinery.measurement.Abstraction;
import tools.refinery.measurement.MeasurementDomain;
import tools.refinery.measurement.MeasurementScenario;
import tools.refinery.store.reasoning.ReasoningMode;

public record RunConfiguration(
		MeasurementDomain domain,
		MeasurementScenario scenario,
		Abstraction abstraction,
		ReasoningMode reasoningMode,
		int size,
		int steps,
		long seed,
		int runs) {
	public RunConfiguration withSeed(long seed) {
		return new RunConfiguration(domain, scenario, abstraction, reasoningMode, size, steps, seed, runs);
	}
}
