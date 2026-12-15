/*
 * SPDX-FileCopyrightText: 2021-2023 The Refinery Authors <https://refinery.tools/>
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package tools.refinery.store.reasoning;

import tools.refinery.logic.dnf.Dnf;
import tools.refinery.logic.dnf.FunctionalQuery;
import tools.refinery.logic.dnf.Query;
import tools.refinery.logic.dnf.RelationalQuery;
import tools.refinery.store.adapter.ModelAdapterBuilder;
import tools.refinery.store.dse.transition.objectives.Objective;
import tools.refinery.store.model.ModelStore;
import tools.refinery.store.reasoning.literal.Concreteness;
import tools.refinery.store.reasoning.literal.ConcretenessSpecification;
import tools.refinery.store.reasoning.literal.Modality;
import tools.refinery.store.reasoning.literal.ModalitySpecification;
import tools.refinery.store.reasoning.refinement.PartialModelInitializer;
import tools.refinery.store.reasoning.refinement.StorageRefiner;
import tools.refinery.store.reasoning.translator.AnyPartialSymbolTranslator;
import tools.refinery.store.representation.Symbol;

import java.util.Collection;
import java.util.List;

@SuppressWarnings("UnusedReturnValue")
public interface ReasoningBuilder extends ModelAdapterBuilder {
	ReasoningBuilder requiredInterpretations(Collection<Concreteness> requiredInterpretations);

	default ReasoningBuilder requiredInterpretations(Concreteness... requiredInterpretations) {
		return requiredInterpretations(List.of(requiredInterpretations));
	}

	ReasoningBuilder partialSymbol(AnyPartialSymbolTranslator translator);

	boolean isConcrete();

	/**
	 * Only support exploring a model with transition rules, not refining it into a concrete solution.
	 * <p>
	 * If enabled, only the {@link Concreteness#PARTIAL} interpretation is created, and decision rules, acceptance
	 * criteria and objectives of partial symbols are not registered with design-space exploration. Exclusion
	 * criteria are kept, because transition system exploration uses them to discard inconsistent states. This avoids
	 * building the {@code candidate} variants of queries, which only decision-based refinement (e.g., trace
	 * concretization) needs.
	 *
	 * @param transitionsOnly Whether to only support exploration with transition rules.
	 * @return This builder.
	 */
	ReasoningBuilder transitionsOnly(boolean transitionsOnly);

	/**
	 * @return {@code true} if only exploration with transition rules is supported, see
	 * {@link #transitionsOnly(boolean)}.
	 */
	boolean isTransitionsOnly();

	<T> ReasoningBuilder storageRefiner(Symbol<T> symbol, StorageRefiner.Factory<T> refiner);

	ReasoningBuilder initializer(PartialModelInitializer initializer);

	ReasoningBuilder objective(Objective objective);

	default ReasoningBuilder objectives(Objective... objectives) {
		return objectives(List.of(objectives));
	}

	default ReasoningBuilder objectives(Collection<Objective> objectives) {
		objectives.forEach(this::objective);
		return this;
	}

	<T> Query<T> lift(Modality modality, Concreteness concreteness, Query<T> query);

	<T> Query<T> lift(ModalitySpecification modality, ConcretenessSpecification concreteness, Query<T> query);

	RelationalQuery lift(Modality modality, Concreteness concreteness, RelationalQuery query);

	RelationalQuery lift(ModalitySpecification modality, ConcretenessSpecification concreteness,
						 RelationalQuery query);

	<T> FunctionalQuery<T> lift(Modality modality, Concreteness concreteness, FunctionalQuery<T> query);

	<T> FunctionalQuery<T> lift(ModalitySpecification modality, ConcretenessSpecification concreteness,
								FunctionalQuery<T> query);

	Dnf lift(Modality modality, Concreteness concreteness, Dnf dnf);

	Dnf lift(ModalitySpecification modality, ConcretenessSpecification concreteness, Dnf dnf);

	@Override
	ReasoningStoreAdapter build(ModelStore store);
}
