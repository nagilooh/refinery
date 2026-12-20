/*
 * SPDX-FileCopyrightText: 2026 The Refinery Authors <https://refinery.tools/>
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package tools.refinery.store.reasoning;

import tools.refinery.store.reasoning.literal.Concreteness;

/**
 * Selects how much of partial model reasoning a {@link ReasoningBuilder} sets up.
 * <p>
 * Each level drops more of the machinery, and builds fewer queries, than the one before it.
 *
 * @see ReasoningAdapter#builder(ReasoningMode)
 */
public enum ReasoningMode {
	/**
	 * Full partial model reasoning.
	 * <p>
	 * Both the {@link Concreteness#PARTIAL} and the {@link Concreteness#CANDIDATE} interpretations are created, and
	 * decision rules, acceptance and exclusion criteria, and objectives of partial symbols are registered with
	 * design-space exploration, so the model can be refined into a concrete solution.
	 */
	FULL,

	/**
	 * Partial model reasoning without refinement into a concrete solution.
	 * <p>
	 * Only the {@link Concreteness#PARTIAL} interpretation is created, so the {@code candidate} variants of queries
	 * are not built. Decision rules (including the {@code NOT_CONTAINED} focusing rule), acceptance criteria and
	 * objectives are not registered, because only refinement into a concrete solution (e.g., trace concretization)
	 * needs them. Exclusion criteria are kept, because transition system exploration uses them to discard
	 * inconsistent states. Use this mode to explore a partial model with transition rules.
	 */
	PARTIAL,

	/**
	 * Reasoning over models where every value is concrete.
	 * <p>
	 * All queries are lifted with {@code (Modality.MUST, Concreteness.CANDIDATE)} only, no {@code may} or
	 * {@code partial} variants of queries are created, and the {@link Concreteness#PARTIAL} interpretation of every
	 * symbol is the same as its {@link Concreteness#CANDIDATE} interpretation. Like {@link #PARTIAL}, no decision
	 * rules, acceptance criteria or objectives are registered. Exclusion criteria are dropped too, because they cannot
	 * detect inconsistencies when {@code may} and {@code must} coincide.
	 * <p>
	 * Results are only meaningful if the model contains no {@code UNKNOWN} or {@code ERROR} values and no
	 * multi-objects. Facts that {@link #FULL} reasoning would derive by propagation from {@code may} but not
	 * {@code must} values (e.g., containment links forced by multiplicities) are not derived, and must be present in
	 * the model.
	 */
	CONCRETE
}
