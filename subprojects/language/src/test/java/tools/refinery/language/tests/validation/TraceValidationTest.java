/*
 * SPDX-FileCopyrightText: 2026 The Refinery Authors <https://refinery.tools/>
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package tools.refinery.language.tests.validation;

import com.google.inject.Inject;
import org.eclipse.emf.common.util.Diagnostic;
import org.junit.jupiter.api.Test;
import tools.refinery.language.model.problem.TraceBlock;
import tools.refinery.language.tests.InjectWithRefinery;
import tools.refinery.language.tests.utils.ProblemParseHelper;
import tools.refinery.language.tests.utils.WrappedProblem;
import tools.refinery.language.utils.ProblemUtil;
import tools.refinery.language.validation.TraceValidator;

import java.util.List;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;

@InjectWithRefinery
class TraceValidationTest {
	private static final String PREFIX = """
			import builtin::strategy.

			class Car.

			pred canSee(Car a, Car b).

			transition rule foo(Car c1, @new c2) <->
				!canSee(c1, _)
			==>
				Car(c2),
				canSee(c1, c2).

			transition rule scrap(@delete Car c) <-> Car(c) ==> !Car(c).

			propagation rule bar(Car c) <-> Car(c) ==> !canSee(c, c).

			Car(car1).
			""";

	@Inject
	private ProblemParseHelper parseHelper;

	@Test
	void validTraceTest() {
		var problem = parse("""
				trace {
					foo(car1, car2).
					foo(car2, car3).
				}
				""");
		assertThat(problem.getResourceErrors(), empty());
		assertThat(errors(problem), empty());
		var traceBlock = (TraceBlock) problem.get().getStatements().getLast();
		var steps = traceBlock.getSteps();
		assertThat(steps, hasSize(2));
		var car2 = steps.getFirst().getNewNodes().getFirst();
		assertThat(car2.getName(), is("car2"));
		assertThat(ProblemUtil.isTraceNode(car2), is(true));
		assertThat(steps.get(0).getArguments().get(1).getNode(), is(car2));
		assertThat(steps.get(1).getArguments().get(0).getNode(), is(car2));
		assertThat(steps.get(0).getArguments().get(0).getNode(), is(problem.node("car1")));
		// Trace nodes are not implicit nodes of the problem.
		assertThat(problem.nodeNames(), not(hasItem("car2")));
	}

	@Test
	void emptyTraceTest() {
		var problem = parse("trace { }");
		assertThat(problem.getResourceErrors(), empty());
		assertThat(errors(problem), empty());
	}

	@Test
	void traceAsIdentifierTest() {
		var problem = parseHelper.parse("""
				class Car.
				pred trace(Car c).
				trace(car1).
				""");
		assertThat(problem.getResourceErrors(), empty());
	}

	@Test
	void unknownNodeTest() {
		var problem = parse("""
				trace {
					foo(car9, car2).
				}
				""");
		assertThat(problem.getResourceErrors(), hasItem(hasProperty("message", containsString("car9"))));
	}

	@Test
	void nodeFromLaterStepTest() {
		var problem = parse("""
				trace {
					foo(car3, car2).
					foo(car2, car3).
				}
				""");
		assertThat(problem.getResourceErrors(), hasItem(hasProperty("message", containsString("car3"))));
	}

	@Test
	void notFreshNameTest() {
		var problem = parse("""
				trace {
					foo(car1, car1).
				}
				""");
		assertThat(errors(problem), hasItem(allOf(
				hasProperty("issueCode", is(TraceValidator.INVALID_TRACE_NODE_ISSUE)),
				hasProperty("message", containsString("already exists")))));
	}

	@Test
	void reusedTraceNameTest() {
		var problem = parse("""
				trace {
					foo(car1, car2).
					foo(car2, car2).
				}
				""");
		assertThat(errors(problem), hasItem(allOf(
				hasProperty("issueCode", is(TraceValidator.INVALID_TRACE_NODE_ISSUE)),
				hasProperty("message", containsString("already exists")))));
	}

	@Test
	void deletedNodeTest() {
		var problem = parse("""
				trace {
					scrap(car1).
					foo(car1, car2).
				}
				""");
		assertThat(errors(problem), hasItem(allOf(
				hasProperty("issueCode", is(TraceValidator.INVALID_TRACE_NODE_ISSUE)),
				hasProperty("message", containsString("deleted by step 1")))));
	}

	@Test
	void wrongArityTest() {
		var problem = parse("""
				trace {
					foo(car1).
				}
				""");
		assertThat(errors(problem), hasItem(
				hasProperty("issueCode", is(TraceValidator.INVALID_TRACE_ARITY_ISSUE))));
	}

	@Test
	void wrongRuleKindTest() {
		var problem = parse("""
				trace {
					bar(car1).
				}
				""");
		assertThat(errors(problem), hasItem(
				hasProperty("issueCode", is(TraceValidator.INVALID_TRACE_RULE_ISSUE))));
	}

	@Test
	void traceNotLastTest() {
		var problem = parse("""
				trace {
					foo(car1, car2).
				}

				Car(car5).
				""");
		assertThat(errors(problem), hasItem(allOf(
				hasProperty("issueCode", is(TraceValidator.INVALID_TRACE_ISSUE)),
				hasProperty("message", containsString("last statement")))));
	}

	@Test
	void duplicateTraceTest() {
		var problem = parse("""
				trace {
				}

				trace {
				}
				""");
		assertThat(errors(problem), hasItem(allOf(
				hasProperty("issueCode", is(TraceValidator.INVALID_TRACE_ISSUE)),
				hasProperty("message", containsString("only one")))));
	}

	private WrappedProblem parse(String trace) {
		return parseHelper.parse(PREFIX + "\n" + trace);
	}

	private static List<Diagnostic> errors(WrappedProblem problem) {
		return problem.validate().stream()
				.filter(diagnostic -> diagnostic.getSeverity() == Diagnostic.ERROR)
				.toList();
	}
}
