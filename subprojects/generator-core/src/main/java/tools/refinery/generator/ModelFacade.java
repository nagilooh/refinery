/*
 * SPDX-FileCopyrightText: 2023-2024 The Refinery Authors <https://refinery.tools/>
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package tools.refinery.generator;

import tools.refinery.generator.trace.TraceActivation;
import tools.refinery.generator.trace.TraceResult;
import tools.refinery.language.model.problem.Problem;
import tools.refinery.language.semantics.ProblemTrace;
import tools.refinery.language.semantics.metadata.NodesMetadata;
import tools.refinery.language.semantics.metadata.RelationMetadata;
import tools.refinery.logic.AbstractValue;
import tools.refinery.store.model.Model;
import tools.refinery.store.model.ModelStore;
import tools.refinery.store.reasoning.interpretation.AnyPartialInterpretation;
import tools.refinery.store.reasoning.interpretation.PartialInterpretation;
import tools.refinery.store.reasoning.literal.Concreteness;
import tools.refinery.store.reasoning.representation.AnyPartialSymbol;
import tools.refinery.store.reasoning.representation.PartialSymbol;

import java.util.List;
import java.util.Optional;

public interface ModelFacade extends AutoCloseable {
	ProblemTrace getProblemTrace();

	ModelStore getModelStore();

	Model getModel();

	ModelFacadeResult getInitializationResult();

	/**
	 * Gets the result of replaying the {@code trace} block of the problem on the initial model.
	 *
	 * @return The result of each trace step, or {@link TraceResult#EMPTY} if the problem has no trace.
	 */
	TraceResult getTraceResult();

	/**
	 * Lists the transition and decision rule activations that may fire in the current state of the model.
	 * <p>
	 * Each activation can be appended to the {@code trace} block of the problem as a new step.
	 * </p>
	 *
	 * @param limit The maximal number of activations to return.
	 * @return The enabled activations.
	 */
	List<TraceActivation> getEnabledTraceActivations(int limit);

	void throwIfInitializationFailed();

	Concreteness getConcreteness();

	default AnyPartialInterpretation getPartialInterpretation(AnyPartialSymbol partialSymbol) {
		var typedPartialSymbol = (PartialSymbol<?, ?>) partialSymbol;
		return getPartialInterpretation(typedPartialSymbol);
	}

	<A extends AbstractValue<A, C>, C> PartialInterpretation<A, C> getPartialInterpretation(
			PartialSymbol<A, C> partialSymbol);

	NodesMetadata getNodesMetadata();

	List<RelationMetadata> getRelationsMetadata();

	ConsistencyCheckResult checkConsistency();

	Problem serialize();

	Optional<Problem> trySerialize();

	@Override
	void close();
}
