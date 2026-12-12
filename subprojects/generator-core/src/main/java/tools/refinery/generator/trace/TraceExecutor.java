/*
 * SPDX-FileCopyrightText: 2026 The Refinery Authors <https://refinery.tools/>
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package tools.refinery.generator.trace;

import org.jetbrains.annotations.Nullable;
import tools.refinery.language.model.problem.*;
import tools.refinery.language.semantics.ProblemTrace;
import tools.refinery.language.semantics.TracedException;
import tools.refinery.language.utils.ProblemUtil;
import tools.refinery.store.dse.propagation.PropagationAdapter;
import tools.refinery.store.dse.propagation.PropagationRejectedException;
import tools.refinery.store.dse.propagation.PropagationRejectedResult;
import tools.refinery.store.dse.propagation.PropagationResult;
import tools.refinery.store.dse.transition.DesignSpaceExplorationAdapter;
import tools.refinery.store.dse.transition.Rule;
import tools.refinery.store.dse.transition.Transformation;
import tools.refinery.store.model.Model;
import tools.refinery.store.query.ModelQueryAdapter;
import tools.refinery.store.query.resultset.ResultSet;
import tools.refinery.store.reasoning.ReasoningAdapter;
import tools.refinery.store.reasoning.literal.Concreteness;
import tools.refinery.store.reasoning.representation.PartialRelation;
import tools.refinery.store.transition.system.TransitionSystemAdapter;
import tools.refinery.store.transition.system.statespace.Transition;
import tools.refinery.store.tuple.Tuple;

import java.util.*;
import java.util.function.IntFunction;

/**
 * Replays the steps of a {@code trace} block on a model.
 * <p>
 * The executor keeps no state between requests: it fires each step on the given {@link Model} in the same way as
 * {@link tools.refinery.store.transition.system.strategy.TransitionSystemExplorer} does (merge the precondition for
 * transition rules, propagate, fire the action, propagate). Steps are separated by {@link Model#commit()}, so a step
 * that does not fire is undone, and replay stops there.
 * </p>
 * <p>
 * This class must not depend on any long-lived exploration state, so that it can run in the browser-backed server
 * version and in the Electron app alike.
 * </p>
 */
public class TraceExecutor {
	private final ProblemTrace problemTrace;
	private final Model model;
	private final Concreteness concreteness;
	private final ReasoningAdapter reasoningAdapter;
	private final ModelQueryAdapter queryAdapter;
	private final @Nullable PropagationAdapter propagationAdapter;
	private final Map<String, Transition> transitionsByName;
	private final Map<Rule, Transformation> transformationsByRule;
	private final Map<RuleDefinition, Rule> rulesByDefinition;

	public TraceExecutor(ProblemTrace problemTrace, Model model, Concreteness concreteness) {
		this.problemTrace = problemTrace;
		this.model = model;
		this.concreteness = concreteness;
		reasoningAdapter = model.getAdapter(ReasoningAdapter.class);
		queryAdapter = model.getAdapter(ModelQueryAdapter.class);
		propagationAdapter = model.tryGetAdapter(PropagationAdapter.class).orElse(null);
		transitionsByName = new LinkedHashMap<>();
		model.tryGetAdapter(TransitionSystemAdapter.class).ifPresent(adapter -> {
			for (var transition : adapter.getTransitions()) {
				transitionsByName.put(transition.toString(), transition);
			}
		});
		transformationsByRule = new LinkedHashMap<>();
		model.tryGetAdapter(DesignSpaceExplorationAdapter.class).ifPresent(adapter -> {
			for (var transformation : adapter.getTransformations()) {
				transformationsByRule.put(transformation.getDefinition().rule(), transformation);
			}
		});
		rulesByDefinition = new HashMap<>();
		for (var entry : problemTrace.getInverseRuleDefinitionTrace().entrySet()) {
			rulesByDefinition.put(entry.getValue(), entry.getKey());
		}
	}

	/**
	 * Finds the {@code trace} block of a problem.
	 *
	 * @param problem The problem.
	 * @return The first {@code trace} block, if there is any.
	 */
	public static Optional<TraceBlock> findTraceBlock(Problem problem) {
		for (var statement : problem.getStatements()) {
			if (statement instanceof TraceBlock traceBlock) {
				return Optional.of(traceBlock);
			}
		}
		return Optional.empty();
	}

	/**
	 * Replays all steps of the {@code trace} block.
	 * <p>
	 * After this method returns, the model is in the state after the last step that fired. Replay stops at the
	 * first step that does not fire, and the remaining steps are marked as {@link TraceStepStatus#SKIPPED}.
	 * </p>
	 *
	 * @param traceBlock The trace to replay.
	 * @return The result of each step.
	 */
	public TraceResult execute(TraceBlock traceBlock) {
		var steps = traceBlock.getSteps();
		var results = new ArrayList<TraceStepResult>(steps.size());
		var createdNodes = new LinkedHashMap<Node, Integer>();
		boolean failed = false;
		int index = 0;
		for (var step : steps) {
			model.checkCancelled();
			TraceStepResult result;
			if (failed) {
				result = new TraceStepResult(step, index, TraceStepStatus.SKIPPED,
						"Not fired, because an earlier step of the trace did not fire.", List.of());
			} else {
				result = executeStep(step, index, createdNodes);
				failed = result.status() != TraceStepStatus.FIRED;
			}
			results.add(result);
			index++;
		}
		return new TraceResult(List.copyOf(results), Collections.unmodifiableMap(createdNodes));
	}

	private TraceStepResult executeStep(TraceStep step, int index, Map<Node, Integer> createdNodes) {
		var ruleDefinition = step.getRule();
		if (ruleDefinition == null || ruleDefinition.eIsProxy()) {
			return invalid(step, index, "Unknown rule.");
		}
		var parameters = ruleDefinition.getParameters();
		var arguments = step.getArguments();
		if (parameters.size() != arguments.size()) {
			return invalid(step, index, "Wrong number of arguments.");
		}
		var activationIds = new ArrayList<Integer>(parameters.size());
		var newNodes = new ArrayList<Node>();
		for (int i = 0; i < parameters.size(); i++) {
			var node = arguments.get(i).getNode();
			if (node == null || node.eIsProxy()) {
				return invalid(step, index, "Unknown node in argument %d.".formatted(i + 1));
			}
			if (ProblemUtil.isNewParameter(parameters.get(i))) {
				newNodes.add(node);
				continue;
			}
			int nodeId = getNodeId(node, createdNodes);
			if (nodeId < 0) {
				return invalid(step, index, "Node '%s' does not exist in this state.".formatted(node.getName()));
			}
			activationIds.add(nodeId);
		}
		var activation = toTuple(activationIds);
		var ruleName = ruleDefinition.getName();
		var kind = ruleDefinition.getKind();
		StepOutcome outcome;
		if (kind == RuleKind.TRANSITION) {
			var transition = getTransition(ruleDefinition);
			if (transition == null) {
				return invalid(step, index, "Transition rule '%s' is not available.".formatted(ruleName));
			}
			outcome = fireTransition(transition, activation, ruleName);
		} else if (kind == RuleKind.DECISION) {
			if (!newNodes.isEmpty()) {
				return invalid(step, index, "Decision rules with @new parameters cannot be fired in a trace.");
			}
			var transformation = getTransformation(ruleDefinition);
			if (transformation == null) {
				return invalid(step, index, "Decision rule '%s' is not available.".formatted(ruleName));
			}
			outcome = fireDecision(transformation, activation, ruleName);
		} else {
			return invalid(step, index, "Only transition and decision rules can be fired in a trace.");
		}
		if (outcome.status() != TraceStepStatus.FIRED) {
			return new TraceStepResult(step, index, outcome.status(), outcome.message(), List.of());
		}
		var createdIds = new ArrayList<Integer>(newNodes.size());
		for (int i = 0; i < newNodes.size(); i++) {
			int nodeId = outcome.firstNewNodeId() + i;
			createdIds.add(nodeId);
			createdNodes.put(newNodes.get(i), nodeId);
		}
		return new TraceStepResult(step, index, TraceStepStatus.FIRED, null, List.copyOf(createdIds));
	}

	private int getNodeId(Node node, Map<Node, Integer> createdNodes) {
		var createdId = createdNodes.get(node);
		if (createdId != null) {
			return createdId;
		}
		if (ProblemUtil.isTraceNode(node)) {
			// Created by a step that has not fired.
			return -1;
		}
		return problemTrace.getNodeTrace().getIfAbsent(node, -1);
	}

	private StepOutcome fireTransition(Transition transition, Tuple activation, String ruleName) {
		if (!isActive(transition.getAllActivationsAsResultSet(), activation)) {
			return StepOutcome.notEnabled("The precondition of '%s' does not hold for these arguments."
					.formatted(ruleName));
		}
		var version = model.commit();
		int firstNewNodeId = reasoningAdapter.getNodeCount();
		if (!transition.mergePreconditionTrue(activation)) {
			model.restore(version);
			return StepOutcome.rejected("Cannot assume the precondition of '%s'.".formatted(ruleName));
		}
		var preconditionResult = propagate();
		if (preconditionResult != null) {
			model.restore(version);
			return StepOutcome.rejected("Assuming the precondition of '%s' leads to a contradiction: %s"
					.formatted(ruleName, preconditionResult));
		}
		if (!transition.fireAction(activation)) {
			model.restore(version);
			return StepOutcome.rejected("The action of '%s' cannot be applied.".formatted(ruleName));
		}
		var actionResult = propagate();
		if (actionResult != null) {
			model.restore(version);
			return StepOutcome.rejected("Firing '%s' leads to a contradiction: %s".formatted(ruleName, actionResult));
		}
		return StepOutcome.fired(firstNewNodeId);
	}

	private StepOutcome fireDecision(Transformation transformation, Tuple activation, String ruleName) {
		if (!isActive(transformation.getAllActivationsAsResultSet(), activation)) {
			return StepOutcome.notEnabled("The precondition of '%s' does not hold for these arguments."
					.formatted(ruleName));
		}
		var version = model.commit();
		int firstNewNodeId = reasoningAdapter.getNodeCount();
		if (!transformation.fireActivation(activation)) {
			model.restore(version);
			return StepOutcome.rejected("The action of '%s' cannot be applied.".formatted(ruleName));
		}
		var actionResult = propagate();
		if (actionResult != null) {
			model.restore(version);
			return StepOutcome.rejected("Firing '%s' leads to a contradiction: %s".formatted(ruleName, actionResult));
		}
		return StepOutcome.fired(firstNewNodeId);
	}

	private static boolean isActive(ResultSet<Boolean> resultSet, Tuple activation) {
		return Boolean.TRUE.equals(resultSet.get(activation));
	}

	/**
	 * Propagates the model.
	 *
	 * @return {@code null} if propagation succeeded, or the reason of the rejection otherwise.
	 */
	private @Nullable String propagate() {
		queryAdapter.flushChanges();
		if (propagationAdapter == null) {
			return null;
		}
		PropagationResult result;
		try {
			result = propagationAdapter.propagate();
		} catch (PropagationRejectedException e) {
			return e.getMessage();
		}
		if (result instanceof PropagationRejectedResult rejectedResult) {
			return rejectedResult.message();
		}
		queryAdapter.flushChanges();
		return null;
	}

	private @Nullable Transition getTransition(RuleDefinition ruleDefinition) {
		var rule = rulesByDefinition.get(ruleDefinition);
		if (rule == null) {
			return null;
		}
		return transitionsByName.get(rule.getName());
	}

	private @Nullable Transformation getTransformation(RuleDefinition ruleDefinition) {
		var rule = rulesByDefinition.get(ruleDefinition);
		if (rule == null) {
			return null;
		}
		return transformationsByRule.get(rule);
	}

	/**
	 * Lists the activations that may fire in the current state of the model.
	 *
	 * @param nodeNames     Returns the name to use for a node id in a trace step, or {@code null} if the node
	 *                      cannot be referred to by name. Activations with such nodes are left out.
	 * @param usedNodeNames Names that new nodes must not take.
	 * @param limit         The maximal number of activations to return.
	 * @return The enabled activations, transition rules first.
	 */
	public List<TraceActivation> getEnabledActivations(IntFunction<String> nodeNames, Set<String> usedNodeNames,
													   int limit) {
		var result = new ArrayList<TraceActivation>();
		var freshNames = new FreshNameGenerator(usedNodeNames);
		var definitions = new ArrayList<>(rulesByDefinition.entrySet());
		definitions.sort(Comparator.comparing(entry -> entry.getKey().getName(),
				Comparator.nullsLast(Comparator.naturalOrder())));
		for (var kind : List.of(RuleKind.TRANSITION, RuleKind.DECISION)) {
			for (var entry : definitions) {
				var ruleDefinition = entry.getKey();
				if (ruleDefinition.getKind() != kind) {
					continue;
				}
				ResultSet<Boolean> resultSet;
				PartialRelation precondition = null;
				if (kind == RuleKind.TRANSITION) {
					var transition = transitionsByName.get(entry.getValue().getName());
					if (transition == null) {
						continue;
					}
					resultSet = transition.getAllActivationsAsResultSet();
					precondition = getPreconditionRelation(ruleDefinition);
				} else {
					var transformation = transformationsByRule.get(entry.getValue());
					if (transformation == null || hasNewParameter(ruleDefinition)) {
						continue;
					}
					resultSet = transformation.getAllActivationsAsResultSet();
				}
				if (!collectActivations(ruleDefinition, resultSet, precondition, nodeNames, freshNames, limit,
						result)) {
					return List.copyOf(result);
				}
			}
		}
		return List.copyOf(result);
	}

	private boolean collectActivations(RuleDefinition ruleDefinition, ResultSet<Boolean> resultSet,
									   @Nullable PartialRelation precondition, IntFunction<String> nodeNames,
									   FreshNameGenerator freshNames, int limit, List<TraceActivation> result) {
		var parameters = ruleDefinition.getParameters();
		var cursor = resultSet.getAll();
		while (cursor.move()) {
			model.checkCancelled();
			if (!Boolean.TRUE.equals(cursor.getValue())) {
				continue;
			}
			if (result.size() >= limit) {
				return false;
			}
			var tuple = cursor.getKey();
			var arguments = new ArrayList<String>(parameters.size());
			var newNames = new HashSet<String>();
			int tupleIndex = 0;
			boolean named = true;
			for (var parameter : parameters) {
				if (ProblemUtil.isNewParameter(parameter)) {
					var name = freshNames.next(getNewNodeBaseName(ruleDefinition, parameter), newNames);
					newNames.add(name);
					arguments.add(name);
					continue;
				}
				if (tupleIndex >= tuple.getSize()) {
					named = false;
					break;
				}
				var name = nodeNames.apply(tuple.get(tupleIndex));
				tupleIndex++;
				if (name == null) {
					named = false;
					break;
				}
				arguments.add(name);
			}
			if (!named) {
				continue;
			}
			boolean certain = true;
			if (precondition != null) {
				var value = reasoningAdapter.getPartialInterpretation(concreteness, precondition).get(tuple);
				certain = value != null && value.must() && !value.isError();
			}
			result.add(new TraceActivation(ruleDefinition, ruleDefinition.getKind(), ruleDefinition.getName(),
					List.copyOf(arguments), certain));
		}
		return true;
	}

	private @Nullable PartialRelation getPreconditionRelation(RuleDefinition ruleDefinition) {
		var preconditionPredicate = ruleDefinition.getPreconditionPredicate();
		if (preconditionPredicate == null) {
			return null;
		}
		try {
			return problemTrace.getPartialRelation(preconditionPredicate);
		} catch (TracedException e) {
			return null;
		}
	}

	/**
	 * Finds the class asserted for a new node in the consequent, such as {@code Car} in {@code Car(c2)}.
	 *
	 * @param ruleDefinition The rule.
	 * @param parameter      The {@code @new} parameter.
	 * @return The name of the class, or {@code null} if there is no such assertion.
	 */
	private static @Nullable String getAssertedClassName(RuleDefinition ruleDefinition, Parameter parameter) {
		for (var consequent : ruleDefinition.getConsequents()) {
			for (var action : consequent.getActions()) {
				if (!(action instanceof AssertionAction assertionAction) ||
						!(assertionAction.getRelation() instanceof ClassDeclaration classDeclaration) ||
						classDeclaration.eIsProxy()) {
					continue;
				}
				var arguments = assertionAction.getArguments();
				if (arguments.size() != 1 ||
						!(arguments.getFirst() instanceof NodeAssertionArgument nodeArgument) ||
						nodeArgument.getNode() != parameter) {
					continue;
				}
				var value = assertionAction.getValue();
				if (value instanceof LogicConstant logicConstant &&
						logicConstant.getLogicValue() != LogicValue.TRUE) {
					continue;
				}
				return classDeclaration.getName();
			}
		}
		return null;
	}

	private static boolean hasNewParameter(RuleDefinition ruleDefinition) {
		return ruleDefinition.getParameters().stream().anyMatch(ProblemUtil::isNewParameter);
	}

	private static String getNewNodeBaseName(RuleDefinition ruleDefinition, Parameter parameter) {
		var type = parameter.getParameterType();
		String name = null;
		if (type != null && !type.eIsProxy()) {
			name = type.getName();
		}
		if (name == null) {
			name = getAssertedClassName(ruleDefinition, parameter);
		}
		if (name == null) {
			name = parameter.getName();
			if (name != null) {
				// Avoid names like {@code c21} for a parameter {@code c2}.
				name = name.replaceAll("\\d+$", "");
			}
		}
		if (name == null || name.isEmpty()) {
			return "node";
		}
		var builder = new StringBuilder(name.length());
		for (int i = 0; i < name.length(); i++) {
			char c = name.charAt(i);
			if (Character.isLetterOrDigit(c) || c == '_') {
				builder.append(c);
			}
		}
		if (builder.isEmpty() || !Character.isLetter(builder.charAt(0))) {
			builder.insert(0, "node");
		}
		builder.setCharAt(0, Character.toLowerCase(builder.charAt(0)));
		return builder.toString();
	}

	private static Tuple toTuple(List<Integer> ids) {
		int[] array = new int[ids.size()];
		for (int i = 0; i < array.length; i++) {
			array[i] = ids.get(i);
		}
		return Tuple.of(array);
	}

	private static TraceStepResult invalid(TraceStep step, int index, String message) {
		return new TraceStepResult(step, index, TraceStepStatus.INVALID, message, List.of());
	}

	private record StepOutcome(TraceStepStatus status, @Nullable String message, int firstNewNodeId) {
		static StepOutcome fired(int firstNewNodeId) {
			return new StepOutcome(TraceStepStatus.FIRED, null, firstNewNodeId);
		}

		static StepOutcome notEnabled(String message) {
			return new StepOutcome(TraceStepStatus.NOT_ENABLED, message, -1);
		}

		static StepOutcome rejected(String message) {
			return new StepOutcome(TraceStepStatus.REJECTED, message, -1);
		}
	}

	private record FreshNameGenerator(Set<String> usedNames) {
		String next(String baseName, Set<String> alsoUsed) {
			// Each activation is offered on its own, so the same fresh name may appear in several activations.
			int counter = 1;
			String name;
			do {
				name = baseName + counter;
				counter++;
			} while (usedNames.contains(name) || alsoUsed.contains(name));
			return name;
		}
	}
}
