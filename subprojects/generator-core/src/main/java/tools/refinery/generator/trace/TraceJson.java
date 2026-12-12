/*
 * SPDX-FileCopyrightText: 2026 The Refinery Authors <https://refinery.tools/>
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package tools.refinery.generator.trace;

import org.jetbrains.annotations.Nullable;
import tools.refinery.generator.ModelFacade;

import java.util.List;
import java.util.Locale;

/**
 * JSON-friendly summary of the {@code trace} of a model, sent to clients along with the model semantics.
 *
 * @param steps       The result of each trace step, in the order of the trace.
 * @param activations The steps that may be appended to the trace in the current state.
 * @param truncated   {@code true} if there are more enabled activations than listed.
 */
public record TraceJson(List<Step> steps, List<Activation> activations, boolean truncated) {
	public static final int DEFAULT_ACTIVATION_LIMIT = 100;

	/**
	 * @param index   The 0-based index of the step.
	 * @param status  One of {@code fired}, {@code not_enabled}, {@code rejected}, {@code invalid}, {@code skipped}.
	 * @param message Explanation if the step did not fire.
	 */
	public record Step(int index, String status, @Nullable String message) {
	}

	/**
	 * @param rule      The name of the rule.
	 * @param kind      Either {@code transition} or {@code decision}.
	 * @param arguments The arguments of the step, with fresh names for new nodes.
	 * @param text      The text of the step to insert into the {@code trace} block.
	 * @param certain   {@code true} if the precondition must hold, {@code false} if it only may hold.
	 */
	public record Activation(String rule, String kind, List<String> arguments, String text, boolean certain) {
	}

	public static TraceJson of(ModelFacade facade) {
		return of(facade, DEFAULT_ACTIVATION_LIMIT);
	}

	public static TraceJson of(ModelFacade facade, int activationLimit) {
		var steps = facade.getTraceResult().steps().stream()
				.map(step -> new Step(step.index(), step.status().name().toLowerCase(Locale.ROOT),
						step.message()))
				.toList();
		// Ask for one more activation than the limit to find out whether the list is truncated.
		var allActivations = facade.getEnabledTraceActivations(activationLimit + 1);
		boolean truncated = allActivations.size() > activationLimit;
		var activations = allActivations.stream()
				.limit(activationLimit)
				.map(activation -> new Activation(activation.ruleName(),
						activation.kind().getName().toLowerCase(Locale.ROOT), activation.arguments(),
						activation.toStepText(), activation.certain()))
				.toList();
		return new TraceJson(steps, activations, truncated);
	}
}
