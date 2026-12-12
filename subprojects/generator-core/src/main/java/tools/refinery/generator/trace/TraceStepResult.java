/*
 * SPDX-FileCopyrightText: 2026 The Refinery Authors <https://refinery.tools/>
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package tools.refinery.generator.trace;

import org.jetbrains.annotations.Nullable;
import tools.refinery.language.model.problem.TraceStep;

import java.util.List;

/**
 * The result of replaying one line of a {@code trace} block.
 *
 * @param step           The trace step in the problem.
 * @param index          The 0-based index of the step in the trace.
 * @param status         Whether the step fired.
 * @param message        A human-readable explanation if the step did not fire.
 * @param createdNodeIds The ids of the nodes created by the step, in the order of the {@code @new} arguments.
 */
public record TraceStepResult(TraceStep step, int index, TraceStepStatus status, @Nullable String message,
							  List<Integer> createdNodeIds) {
}
