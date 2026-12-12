/*
 * SPDX-FileCopyrightText: 2026 The Refinery Authors <https://refinery.tools/>
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package tools.refinery.language.validation;

import com.google.inject.Inject;
import org.eclipse.xtext.EcoreUtil2;
import org.eclipse.xtext.naming.QualifiedName;
import org.eclipse.xtext.scoping.IScope;
import org.eclipse.xtext.scoping.IScopeProvider;
import org.eclipse.xtext.validation.Check;
import org.eclipse.xtext.validation.EValidatorRegistrar;
import tools.refinery.language.model.problem.*;
import tools.refinery.language.utils.ProblemUtil;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Validation rules for {@code trace} blocks.
 * <p>
 * These checks only look at the text of the trace. Whether a step can actually fire is decided when the trace is
 * replayed on the model, and is reported by the model semantics.
 * </p>
 */
public class TraceValidator extends AbstractProblemValidator {
	private static final String ISSUE_PREFIX = "tools.refinery.language.validation.TraceValidator.";
	public static final String INVALID_TRACE_ISSUE = ISSUE_PREFIX + "INVALID_TRACE";
	public static final String INVALID_TRACE_RULE_ISSUE = ISSUE_PREFIX + "INVALID_TRACE_RULE";
	public static final String INVALID_TRACE_ARITY_ISSUE = ISSUE_PREFIX + "INVALID_TRACE_ARITY";
	public static final String INVALID_TRACE_NODE_ISSUE = ISSUE_PREFIX + "INVALID_TRACE_NODE";

	@Inject
	private IScopeProvider scopeProvider;

	@Override
	public void register(EValidatorRegistrar registrar) {
		// Do not register this validator, because it is used as a {@code ComposedChecks} validator.
		// See https://www.eclipse.org/forums/index.php/t/491253/
	}

	@Check
	public void checkTraceBlockPosition(TraceBlock traceBlock) {
		var problem = EcoreUtil2.getContainerOfType(traceBlock, Problem.class);
		if (problem == null) {
			return;
		}
		var statements = problem.getStatements();
		boolean isFirstTraceBlock = true;
		for (var statement : statements) {
			if (statement instanceof TraceBlock) {
				isFirstTraceBlock = statement == traceBlock;
				break;
			}
		}
		if (!isFirstTraceBlock) {
			error("A problem may contain only one 'trace' block.", traceBlock, null, INSIGNIFICANT_INDEX,
					INVALID_TRACE_ISSUE);
		} else if (statements.getLast() != traceBlock) {
			error("The 'trace' block must be the last statement of the problem.", traceBlock, null,
					INSIGNIFICANT_INDEX, INVALID_TRACE_ISSUE);
		}
	}

	@Check
	public void checkTraceSteps(TraceBlock traceBlock) {
		var problem = EcoreUtil2.getContainerOfType(traceBlock, Problem.class);
		var problemNodeScope = problem == null ? null :
				scopeProvider.getScope(problem, ProblemPackage.Literals.NODE_ASSERTION_ARGUMENT__NODE);
		var createdNames = new HashSet<String>();
		var deletedNodes = new HashMap<Node, Integer>();
		int stepIndex = 0;
		for (var step : traceBlock.getSteps()) {
			stepIndex++;
			var ruleDefinition = step.getRule();
			if (ruleDefinition == null || ruleDefinition.eIsProxy()) {
				continue;
			}
			if (!checkStepRule(step, ruleDefinition)) {
				continue;
			}
			var parameters = ruleDefinition.getParameters();
			var arguments = step.getArguments();
			if (parameters.size() != arguments.size()) {
				var message = "Rule '%s' expects %d argument(s), got %d instead.".formatted(
						ruleDefinition.getName(), parameters.size(), arguments.size());
				error(message, step, ProblemPackage.Literals.TRACE_STEP__RULE, INSIGNIFICANT_INDEX,
						INVALID_TRACE_ARITY_ISSUE);
				continue;
			}
			var newNodes = Set.copyOf(step.getNewNodes());
			var stepCreatedNames = new HashSet<String>();
			for (int i = 0; i < arguments.size(); i++) {
				var parameter = parameters.get(i);
				var argument = arguments.get(i);
				var node = argument.getNode();
				if (node == null || node.eIsProxy()) {
					continue;
				}
				if (ProblemUtil.isNewParameter(parameter)) {
					checkNewNode(argument, node, newNodes, problemNodeScope, createdNames, stepCreatedNames);
				} else {
					checkExistingNode(argument, node, newNodes, deletedNodes);
					if (ProblemUtil.isDeleteParameter(parameter)) {
						deletedNodes.putIfAbsent(node, stepIndex);
					}
				}
			}
			createdNames.addAll(stepCreatedNames);
		}
	}

	private boolean checkStepRule(TraceStep step, RuleDefinition ruleDefinition) {
		var kind = ruleDefinition.getKind();
		if (kind == RuleKind.TRANSITION || kind == RuleKind.DECISION) {
			return true;
		}
		var message = "Only transition and decision rules can be fired in a trace, but '%s' is a %s rule.".formatted(
				ruleDefinition.getName(), kind.getLiteral().toLowerCase());
		error(message, step, ProblemPackage.Literals.TRACE_STEP__RULE, INSIGNIFICANT_INDEX,
				INVALID_TRACE_RULE_ISSUE);
		return false;
	}

	private void checkNewNode(TraceArgument argument, Node node, Set<Node> newNodes,
							  IScope problemNodeScope, Set<String> createdNames,
							  Set<String> stepCreatedNames) {
		if (!newNodes.contains(node)) {
			error("Expected a new node name.", argument, ProblemPackage.Literals.TRACE_ARGUMENT__NODE,
					INSIGNIFICANT_INDEX, INVALID_TRACE_NODE_ISSUE);
			return;
		}
		var name = node.getName();
		boolean declared = problemNodeScope != null &&
				problemNodeScope.getSingleElement(QualifiedName.create(name)) != null;
		if (declared || createdNames.contains(name) || !stepCreatedNames.add(name)) {
			var message = "Node '%s' already exists. Choose a fresh name for the new node.".formatted(name);
			error(message, argument, ProblemPackage.Literals.TRACE_ARGUMENT__NODE, INSIGNIFICANT_INDEX,
					INVALID_TRACE_NODE_ISSUE);
		}
	}

	private void checkExistingNode(TraceArgument argument, Node node, Set<Node> newNodes,
								   Map<Node, Integer> deletedNodes) {
		if (newNodes.contains(node)) {
			var message = "Node '%s' is created by this step and cannot be used as an existing node.".formatted(
					node.getName());
			error(message, argument, ProblemPackage.Literals.TRACE_ARGUMENT__NODE, INSIGNIFICANT_INDEX,
					INVALID_TRACE_NODE_ISSUE);
			return;
		}
		var deletedAt = deletedNodes.get(node);
		if (deletedAt != null) {
			var message = "Node '%s' was deleted by step %d of the trace.".formatted(node.getName(), deletedAt);
			error(message, argument, ProblemPackage.Literals.TRACE_ARGUMENT__NODE, INSIGNIFICANT_INDEX,
					INVALID_TRACE_NODE_ISSUE);
		}
	}
}
