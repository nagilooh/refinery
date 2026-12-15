/*
 * SPDX-FileCopyrightText: 2021-2026 The Refinery Authors <https://refinery.tools/>
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package tools.refinery.store.reasoning;

import org.jetbrains.annotations.Nullable;
import tools.refinery.logic.AbstractValue;
import tools.refinery.logic.term.intinterval.IntInterval;
import tools.refinery.logic.term.intinterval.IntIntervalDomain;
import tools.refinery.store.adapter.ModelAdapter;
import tools.refinery.store.reasoning.internal.ReasoningBuilderImpl;
import tools.refinery.store.reasoning.interpretation.AnyPartialInterpretation;
import tools.refinery.store.reasoning.interpretation.PartialInterpretation;
import tools.refinery.store.reasoning.literal.Concreteness;
import tools.refinery.store.reasoning.refinement.AnyPartialInterpretationRefiner;
import tools.refinery.store.reasoning.refinement.PartialInterpretationRefiner;
import tools.refinery.store.reasoning.representation.AnyPartialSymbol;
import tools.refinery.store.reasoning.representation.PartialFunction;
import tools.refinery.store.reasoning.representation.PartialRelation;
import tools.refinery.store.reasoning.representation.PartialSymbol;
import tools.refinery.store.reasoning.seed.ModelSeed;
import tools.refinery.store.tuple.Tuple1;

import java.math.BigInteger;
import java.util.Map;
import java.util.Set;

public interface ReasoningAdapter extends ModelAdapter {
	PartialRelation EXISTS_SYMBOL = PartialSymbol.of("exists", 1);
	PartialRelation EQUALS_SYMBOL = PartialSymbol.of("equals", 2);
	PartialFunction<IntInterval, BigInteger> COUNT_SYMBOL = PartialSymbol.of("count", 1, IntIntervalDomain.INSTANCE);

	@Override
	ReasoningStoreAdapter getStoreAdapter();

	default AnyPartialInterpretation getPartialInterpretation(Concreteness concreteness,
															  AnyPartialSymbol partialSymbol) {
		var typedPartialSymbol = (PartialSymbol<?, ?>) partialSymbol;
		return getPartialInterpretation(concreteness, typedPartialSymbol);
	}

	<A extends AbstractValue<A, C>, C> PartialInterpretation<A, C> getPartialInterpretation(
			Concreteness concreteness, PartialSymbol<A, C> partialSymbol);

	Set<AnyPartialSymbol> getPartialSymbols();

	Map<AnyPartialSymbol, AnyPartialInterpretation> getPartialInterpretations(
			Concreteness concreteness);

	default AnyPartialInterpretationRefiner getRefiner(AnyPartialSymbol partialSymbol) {
		var typedPartialSymbol = (PartialSymbol<?, ?>) partialSymbol;
		return getRefiner(typedPartialSymbol);
	}

	<A extends AbstractValue<A, C>, C> PartialInterpretationRefiner<A, C> getRefiner(PartialSymbol<A, C> partialSymbol);

	@Nullable
	Tuple1 split(int parentMultiObject);

	@Nullable
	Tuple1 focus(int parentObject);

	@Nullable
	Tuple1 createNew();

	default boolean cleanup(int nodeToDelete) {
		return cleanup(nodeToDelete, false);
	}

	boolean cleanup(int nodeToDelete, boolean force);

	int getNodeCount();

	void resetInitialModel(ModelSeed modelSeed);

	static ReasoningBuilder builder() {
		return new ReasoningBuilderImpl();
	}

	/**
	 * Creates a builder for reasoning over models where every value is concrete.
	 * <p>
	 * All queries are lifted with {@code (Modality.MUST, Concreteness.CANDIDATE)} only, no {@code may} or
	 * {@code partial} variants of queries are created, and the {@code PARTIAL} interpretation of every symbol is the
	 * same as its {@code CANDIDATE} interpretation. Decision rules, acceptance and exclusion criteria, and objectives
	 * of partial symbols are not registered, because a concrete model has nothing left to refine.
	 * <p>
	 * Results are only meaningful if the model contains no {@code UNKNOWN} or {@code ERROR} values and no
	 * multi-objects.
	 *
	 * @return The reasoning builder.
	 */
	static ReasoningBuilder concreteBuilder() {
		return new ReasoningBuilderImpl(true);
	}
}
