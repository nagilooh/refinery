/*
 * SPDX-FileCopyrightText: 2021-2024 The Refinery Authors <https://refinery.tools/>
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package tools.refinery.language.utils;

import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.EObject;
import org.eclipse.emf.ecore.util.EcoreUtil;
import org.eclipse.xtext.EcoreUtil2;
import tools.refinery.language.library.BuiltinLibrary;
import tools.refinery.language.model.problem.*;
import tools.refinery.language.model.problem.ProblemPackage.Literals;

public final class ProblemUtil {
	public static final String MODULE_EXTENSION = "refinery";
	public static final int REFERENCE_OR_ATTRIBUTE = -1;

	private ProblemUtil() {
		throw new IllegalStateException("This is a static utility class and should not be instantiated directly");
	}

	public static boolean isBuiltIn(EObject eObject) {
		if (eObject != null) {
			var eResource = eObject.eResource();
			if (eResource != null) {
				return BuiltinLibrary.BUILTIN_LIBRARY_URI.equals(eResource.getURI());
			}
		}
		return false;
	}

	public static boolean isSingletonVariable(Variable variable) {
		return variable.eContainingFeature() == ProblemPackage.Literals.VARIABLE_OR_NODE_EXPR__SINGLETON_VARIABLE;
	}

	public static boolean isImplicitVariable(Variable variable) {
		return variable instanceof ImplicitVariable;
	}

	public static boolean isImplicitNode(Node node) {
		return node.eContainingFeature() == ProblemPackage.Literals.PROBLEM__NODES;
	}

	public static boolean isTraceNode(Node node) {
		return node.eContainingFeature() == ProblemPackage.Literals.TRACE_STEP__NEW_NODES;
	}

	/**
	 * Checks whether a rule parameter is marked with {@code @new}.
	 * <p>
	 * This only looks at the name of the annotation, so it can be used while installing derived state.
	 * </p>
	 *
	 * @param parameter The parameter to check.
	 * @return {@code true} if the parameter is marked with {@code @new}.
	 */
	public static boolean isNewParameter(Parameter parameter) {
		return hasAnnotationNamed(parameter, "new");
	}

	/**
	 * Checks whether a rule parameter is marked with {@code @delete}.
	 *
	 * @param parameter The parameter to check.
	 * @return {@code true} if the parameter is marked with {@code @delete}.
	 */
	public static boolean isDeleteParameter(Parameter parameter) {
		return hasAnnotationNamed(parameter, "delete");
	}

	private static boolean hasAnnotationNamed(Parameter parameter, String name) {
		var annotationContainer = parameter.getAnnotations();
		if (annotationContainer == null) {
			return false;
		}
		for (var annotation : annotationContainer.getAnnotations()) {
			var declaration = annotation.getDeclaration();
			if (declaration != null && name.equals(declaration.getName())) {
				return true;
			}
		}
		return false;
	}

	public static boolean isImplicit(EObject eObject) {
		return switch (eObject) {
			case Node node -> isImplicitNode(node);
			case Variable variable -> isImplicitVariable(variable);
			default -> false;
		};
	}

	public static boolean isError(EObject eObject) {
		return eObject instanceof PredicateDefinition predicateDefinition &&
				predicateDefinition.getKind() == PredicateKind.ERROR;
	}

	public static boolean isShadow(EObject eObject) {
		return switch (eObject) {
			case PredicateDefinition predicateDefinition -> predicateDefinition.getKind() == PredicateKind.SHADOW;
			case FunctionDefinition functionDefinition -> functionDefinition.isShadow();
			case OverloadedDeclaration overloadedDeclaration -> overloadedDeclaration.isShadow();
			case null, default -> false;
		};
	}

	public static boolean mayReferToShadow(EObject context) {
		var definitionContext = EcoreUtil2.getContainerOfType(context, ParametricDefinition.class);
		if (!isShadow(definitionContext) && !(definitionContext instanceof RuleDefinition ruleDefinition && ruleDefinition.getKind() != RuleKind.TRANSITION)) {
			return false;
		}
		var theoryAction = EcoreUtil2.getContainerOfType(context, TheoryAction.class);
		// Theory assertions must be abstract interpretable.
		return theoryAction == null;
	}

	public static boolean supportsTheoryActions(EObject context) {
		var rule = EcoreUtil2.getContainerOfType(context, RuleDefinition.class);
		if (rule == null) {
			return false;
		}
		var kind = rule.getKind();
		return kind == RuleKind.PROPAGATION || kind == RuleKind.CONCRETIZATION;
	}

	public static boolean isAtomNode(Node node) {
		var containingFeature = node.eContainingFeature();
		if (containingFeature == ProblemPackage.Literals.NODE_DECLARATION__NODES) {
			return ((NodeDeclaration) node.eContainer()).getKind() == NodeKind.ATOM;
		}
		return containingFeature == ProblemPackage.Literals.ENUM_DECLARATION__LITERALS;
	}

	public static boolean isMultiNode(Node node) {
		var containingFeature = node.eContainingFeature();
		if (containingFeature == ProblemPackage.Literals.NODE_DECLARATION__NODES) {
			return ((NodeDeclaration) node.eContainer()).getKind() == NodeKind.MULTI;
		}
		return containingFeature == ProblemPackage.Literals.CLASS_DECLARATION__NEW_NODE;
	}

	public static boolean isDeclaredNode(Node node) {
		return node.eContainingFeature() == ProblemPackage.Literals.NODE_DECLARATION__NODES;
	}

	// This method only makes sense written positively even if we always invert it in conditions.
	@SuppressWarnings("BooleanMethodIsAlwaysInverted")
	public static boolean isInvalidMultiplicityConstraint(Relation relation) {
		return relation.eContainingFeature() == ProblemPackage.Literals.REFERENCE_DECLARATION__INVALID_MULTIPLICITY;
	}

	public static boolean isComputedValuePredicate(Relation relation) {
		return relation.eContainingFeature() == ProblemPackage.Literals.PREDICATE_DEFINITION__COMPUTED_VALUE;
	}

	public static boolean isComputedValueFunction(Relation relation) {
		return relation.eContainingFeature() == ProblemPackage.Literals.FUNCTION_DEFINITION__COMPUTED_VALUE;
	}


	public static boolean hasMultiplicityConstraint(ReferenceDeclaration referenceDeclaration) {
		if (referenceDeclaration.getReferenceType() instanceof DatatypeDeclaration) {
			return false;
		}
		var opposite = referenceDeclaration.getOpposite();
		if (opposite != null && opposite.getKind() == ReferenceKind.CONTAINMENT) {
			return false;
		}
		var multiplicity = referenceDeclaration.getMultiplicity();
		if (multiplicity instanceof UnboundedMultiplicity) {
			return false;
		}
		if (multiplicity instanceof RangeMultiplicity rangeMultiplicity) {
			return rangeMultiplicity.getLowerBound() > 0 || rangeMultiplicity.getUpperBound() >= 0;
		}
		return true;
	}

	public static boolean isDerivedStatePredicate(EObject definition) {
		var containingFeature = definition.eContainingFeature();
		return containingFeature == ProblemPackage.Literals.REFERENCE_DECLARATION__INVALID_MULTIPLICITY ||
				containingFeature == ProblemPackage.Literals.PREDICATE_DEFINITION__COMPUTED_VALUE ||
				containingFeature == ProblemPackage.Literals.FUNCTION_DEFINITION__COMPUTED_VALUE ||
				containingFeature == Literals.RULE_DEFINITION__PRECONDITION_PREDICATE ||
				isDomainPredicate(definition);
	}

	public static boolean isDomainPredicate(EObject predicateDefinition) {
		var containingFeature = predicateDefinition.eContainingFeature();
		return containingFeature == ProblemPackage.Literals.FUNCTION_DEFINITION__DOMAIN_PREDICATE;
	}

	public static boolean isPreconditionPredicate(EObject predicateDefinition) {
		var containingFeature = predicateDefinition.eContainingFeature();
		return containingFeature == Literals.RULE_DEFINITION__PRECONDITION_PREDICATE;
	}

	public static boolean isBasePredicate(PredicateDefinition predicateDefinition) {
		if (predicateDefinition == null || isBuiltIn(predicateDefinition) || isDomainPredicate(predicateDefinition)
				|| isPreconditionPredicate(predicateDefinition)) {
			// Built-in predicates have no clauses, but are not base.
			return false;
		}
		return predicateDefinition.getKind() == PredicateKind.DEFAULT && predicateDefinition.getBodies().isEmpty();
	}

	public static boolean isBaseFunction(FunctionDefinition functionDefinition) {
		if (isBuiltIn(functionDefinition) || functionDefinition == null) {
			// Built-in predicates have no clauses, but are not base.
			return false;
		}
		return !isShadow(functionDefinition) && functionDefinition.getCases().isEmpty();
	}

	public static boolean hasComputedValue(PredicateDefinition predicateDefinition) {
		if (predicateDefinition.getKind() == PredicateKind.SHADOW || isBuiltIn(predicateDefinition)) {
			return false;
		}
		if (!isBasePredicate(predicateDefinition)) {
			return true;
		}
		if (isDomainPredicate(predicateDefinition)) {
			return hasComputedValue((FunctionDefinition) predicateDefinition.eContainer());
		}
		return false;
	}

	public static boolean hasDomainPredicate(FunctionDefinition functionDefinition) {
		return !isBuiltIn(functionDefinition);
	}

	public static boolean hasComputedValue(FunctionDefinition functionDefinition) {
		return hasDomainPredicate(functionDefinition) && !functionDefinition.isShadow() &&
				!isBaseFunction(functionDefinition);
	}

	public static boolean hasPreconditionPredicate(RuleDefinition ruleDefinition) {
		return ruleDefinition.getKind() == RuleKind.DECISION
				|| ruleDefinition.getKind() == RuleKind.REFINEMENT
				|| ruleDefinition.getKind() == RuleKind.TRANSITION;
	}

	public static boolean isContainmentReference(ReferenceDeclaration referenceDeclaration) {
		return referenceDeclaration.getKind() == ReferenceKind.CONTAINMENT;
	}

	public static boolean isContainerReference(ReferenceDeclaration referenceDeclaration) {
		var kind = referenceDeclaration.getKind();
		if (kind == null) {
			return false;
		}
		return switch (kind) {
			case CONTAINMENT -> false;
			case CONTAINER -> true;
			case DEFAULT, REFERENCE -> {
				var opposite = referenceDeclaration.getOpposite();
				if (opposite == null) {
					yield false;
				}
				opposite = (ReferenceDeclaration) EcoreUtil.resolve(opposite, referenceDeclaration);

				yield opposite.getKind() == ReferenceKind.CONTAINMENT;
			}
		};
	}

	public static ModuleKind getDefaultModuleKind(Problem problem) {
		var resource = problem.eResource();
		if (resource == null) {
			return ModuleKind.PROBLEM;
		}
		return getDefaultModuleKind(resource.getURI());
	}

	public static ModuleKind getDefaultModuleKind(URI uri) {
		return MODULE_EXTENSION.equals(uri.fileExtension()) ? ModuleKind.MODULE : ModuleKind.PROBLEM;
	}

	public static boolean isModule(Problem problem) {
		return problem.getKind() == ModuleKind.MODULE;
	}

	public static boolean isInModule(EObject eObject) {
		var problem = EcoreUtil2.getContainerOfType(eObject, Problem.class);
		return problem != null && isModule(problem);
	}

	public static boolean parameterBindingAnnotationsAreForbidden(RuleDefinition ruleDefinition) {
		var kind = ruleDefinition.getKind();
		return kind != RuleKind.DECISION && kind != RuleKind.CONCRETIZATION;
	}

	public static boolean isParameterBindingAnnotationForbidden(RuleDefinition ruleDefinition,
															    ParameterBinding binding) {
		if (binding == ParameterBinding.SINGLE) {
			return false;
		}

		var kind = ruleDefinition.getKind();
		var allowed = switch (kind) {
			case DECISION, CONCRETIZATION ->
					binding == ParameterBinding.LONE || binding == ParameterBinding.MULTI || binding == ParameterBinding.FOCUS;
			case TRANSITION ->
					binding == ParameterBinding.NEW || binding == ParameterBinding.DELETE;
			default -> false;
		};
		return !allowed;
	}

	public static int getArityWithoutProxyResolution(Relation relation) {
		return switch (relation) {
			case ClassDeclaration ignoredClassDeclaration -> 1;
			case EnumDeclaration ignoredEnumDeclaration -> 1;
			case DatatypeDeclaration ignoredDatatypeDeclaration -> 1;
			case ReferenceDeclaration ignoredReferenceDeclaration -> REFERENCE_OR_ATTRIBUTE;
			case ParametricDefinition parametricDefinition -> parametricDefinition.getParameters().size();
			default -> throw new IllegalArgumentException("Unknown Relation: " + relation);
		};
	}

	public static boolean isConcretizeByDefault(Relation relation) {
		return switch (relation) {
			case ClassDeclaration ignored -> true;
			case ReferenceDeclaration ignored -> true;
			case PredicateDefinition predicateDefinition -> isBasePredicate(predicateDefinition);
			default -> false;
		};
	}

	public static boolean canEnableConcretization(Relation relation) {
		return isConcretizeByDefault(relation);
	}

	public static boolean canDisableConcretization(Relation relation) {
		if (relation instanceof ReferenceDeclaration referenceDeclaration &&
				(isContainmentReference(referenceDeclaration) || isContainerReference(referenceDeclaration))) {
			return false;
		}
		if (relation instanceof ClassDeclaration) {
			return false;
		}
		return isConcretizeByDefault(relation);
	}

	public static boolean isDecideByDefault(Relation relation) {
		return isConcretizeByDefault(relation);
	}

	public static boolean canEnableDecision(Relation relation) {
		return isDecideByDefault(relation);
	}

	public static boolean canDisableDecision(Relation relation) {
		return isDecideByDefault(relation);
	}

	public static boolean isAttribute(ReferenceDeclaration referenceDeclaration) {
		return referenceDeclaration.getReferenceType() instanceof DatatypeDeclaration;
	}

	public static boolean isSingleExpression(FunctionDefinition functionDefinition) {
		var cases = functionDefinition.getCases();
		if (cases.size() != 1) {
			return false;
		}
		var match = cases.getFirst();
		var condition = match.getCondition();
		return condition != null && condition.getLiterals().size() == 1 && match.getValue() == null;
	}
}
