/*
 * SPDX-FileCopyrightText: 2026 The Refinery Authors <https://refinery.tools/>
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package tools.refinery.language.resource.state;

import com.google.inject.Inject;
import com.google.inject.name.Named;
import org.eclipse.emf.ecore.util.EcoreUtil;
import org.eclipse.xtext.linking.impl.LinkingHelper;
import org.eclipse.xtext.naming.IQualifiedNameConverter;
import org.eclipse.xtext.nodemodel.util.NodeModelUtils;
import org.eclipse.xtext.scoping.IScopeProvider;
import org.eclipse.xtext.scoping.impl.AbstractDeclarativeScopeProvider;
import tools.refinery.language.model.problem.*;
import tools.refinery.language.naming.NamingUtil;
import tools.refinery.language.utils.ProblemUtil;

/**
 * Creates the nodes named by the {@code @new} arguments of {@code trace} steps.
 * <p>
 * For a rule {@code transition rule foo(Car c1, @new c2)}, the trace step {@code foo(car1, car2).} creates a node
 * named {@code car2} in {@link TraceStep#getNewNodes()}, so that the argument (and later trace steps) can refer to
 * it.
 * </p>
 */
public class TraceNodeInstaller {
	@Inject
	private LinkingHelper linkingHelper;

	@Inject
	private IQualifiedNameConverter qualifiedNameConverter;

	@Inject
	@Named(AbstractDeclarativeScopeProvider.NAMED_DELEGATE)
	private IScopeProvider scopeProvider;

	public void installTraceNodes(Problem problem) {
		for (var statement : problem.getStatements()) {
			if (statement instanceof TraceBlock traceBlock) {
				for (var step : traceBlock.getSteps()) {
					installTraceNodes(step);
				}
			}
		}
	}

	public void discardTraceNodes(Problem problem) {
		for (var statement : problem.getStatements()) {
			if (statement instanceof TraceBlock traceBlock) {
				for (var step : traceBlock.getSteps()) {
					step.getNewNodes().clear();
				}
			}
		}
	}

	private void installTraceNodes(TraceStep step) {
		var ruleDefinition = resolveRule(step);
		if (ruleDefinition == null) {
			return;
		}
		var parameters = ruleDefinition.getParameters();
		var arguments = step.getArguments();
		int count = Math.min(parameters.size(), arguments.size());
		for (int i = 0; i < count; i++) {
			if (!ProblemUtil.isNewParameter(parameters.get(i))) {
				continue;
			}
			var name = getCrossRefText(arguments.get(i));
			if (name == null) {
				continue;
			}
			var node = ProblemFactory.eINSTANCE.createNode();
			node.setName(name);
			step.getNewNodes().add(node);
		}
	}

	private RuleDefinition resolveRule(TraceStep step) {
		var nodes = NodeModelUtils.findNodesForFeature(step, ProblemPackage.Literals.TRACE_STEP__RULE);
		if (nodes.isEmpty()) {
			return null;
		}
		var crossRefString = linkingHelper.getCrossRefNodeAsString(nodes.getFirst(), true);
		if (crossRefString == null || crossRefString.isEmpty()) {
			return null;
		}
		var qualifiedName = qualifiedNameConverter.toQualifiedName(crossRefString);
		var scope = scopeProvider.getScope(step, ProblemPackage.Literals.TRACE_STEP__RULE);
		var description = scope.getSingleElement(qualifiedName);
		if (description == null) {
			return null;
		}
		var eObject = description.getEObjectOrProxy();
		if (eObject.eIsProxy()) {
			eObject = EcoreUtil.resolve(eObject, step);
		}
		if (eObject instanceof RuleDefinition ruleDefinition && !ruleDefinition.eIsProxy()) {
			return ruleDefinition;
		}
		return null;
	}

	private String getCrossRefText(TraceArgument argument) {
		var nodes = NodeModelUtils.findNodesForFeature(argument, ProblemPackage.Literals.TRACE_ARGUMENT__NODE);
		if (nodes.isEmpty()) {
			return null;
		}
		var crossRefString = linkingHelper.getCrossRefNodeAsString(nodes.getFirst(), true);
		if (!NamingUtil.isValidId(crossRefString)) {
			return null;
		}
		var qualifiedName = qualifiedNameConverter.toQualifiedName(crossRefString);
		if (qualifiedName.getSegmentCount() != 1) {
			return null;
		}
		return qualifiedName.getFirstSegment();
	}
}
