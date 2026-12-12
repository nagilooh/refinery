/*
 * SPDX-FileCopyrightText: 2026 The Refinery Authors <https://refinery.tools/>
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package tools.refinery.generator.trace;

import tools.refinery.language.model.problem.Node;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The result of replaying a {@code trace} block.
 *
 * @param steps        The result of each step, in the order of the trace.
 * @param createdNodes The node ids of the nodes named by the {@code @new} arguments of the steps that fired.
 */
public record TraceResult(List<TraceStepResult> steps, Map<Node, Integer> createdNodes) {
	public static final TraceResult EMPTY = new TraceResult(List.of(), Map.of());

	public boolean isEmpty() {
		return steps.isEmpty();
	}

	public Optional<TraceStepResult> getFirstFailure() {
		return steps.stream()
				.filter(step -> step.status().isFailure())
				.findFirst();
	}

	public int getFiredCount() {
		return (int) steps.stream()
				.filter(step -> step.status() == TraceStepStatus.FIRED)
				.count();
	}
}
