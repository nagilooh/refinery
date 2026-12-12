/*
 * SPDX-FileCopyrightText: 2026 The Refinery Authors <https://refinery.tools/>
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package tools.refinery.generator.trace;

/**
 * The outcome of replaying one line of a {@code trace} block.
 */
public enum TraceStepStatus {
	/**
	 * The step fired and the model was propagated successfully.
	 */
	FIRED,

	/**
	 * The step names an activation that is not enabled in the current state.
	 */
	NOT_ENABLED,

	/**
	 * Firing the step or propagating its result led to a contradiction, so the step was undone.
	 */
	REJECTED,

	/**
	 * The step could not be interpreted, for example, because its rule or one of its nodes is unknown.
	 */
	INVALID,

	/**
	 * The step was not attempted, because an earlier step of the trace did not fire.
	 */
	SKIPPED;

	public boolean isFailure() {
		return this == NOT_ENABLED || this == REJECTED || this == INVALID;
	}
}
