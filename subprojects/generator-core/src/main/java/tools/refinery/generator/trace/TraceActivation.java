/*
 * SPDX-FileCopyrightText: 2026 The Refinery Authors <https://refinery.tools/>
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package tools.refinery.generator.trace;

import tools.refinery.language.model.problem.RuleDefinition;
import tools.refinery.language.model.problem.RuleKind;

import java.util.List;

/**
 * An activation that may fire in the state reached by the trace.
 *
 * @param ruleDefinition The rule to fire.
 * @param kind           The kind of the rule ({@link RuleKind#TRANSITION} or {@link RuleKind#DECISION}).
 * @param ruleName       The name to write in the trace step.
 * @param arguments      The arguments to write in the trace step. Arguments for {@code @new} parameters are fresh
 *                       names.
 * @param certain        {@code true} if the precondition certainly holds, {@code false} if it only may hold.
 */
public record TraceActivation(RuleDefinition ruleDefinition, RuleKind kind, String ruleName, List<String> arguments,
							  boolean certain) {
	/**
	 * Formats the activation as a line of a {@code trace} block.
	 *
	 * @return The text of the trace step, for example, {@code foo(car1, car2).}
	 */
	public String toStepText() {
		return ruleName + "(" + String.join(", ", arguments) + ").";
	}
}
