/*
 * SPDX-FileCopyrightText: 2026 The Refinery Authors <https://refinery.tools/>
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package tools.refinery.generator.trace;

import com.google.inject.Inject;
import org.junit.jupiter.api.Test;
import tools.refinery.generator.*;
import tools.refinery.language.model.problem.Problem;
import tools.refinery.language.tests.InjectWithRefinery;
import tools.refinery.logic.term.truthvalue.TruthValue;
import tools.refinery.store.tuple.Tuple;

import java.io.IOException;
import java.util.Map;
import java.util.stream.Collectors;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;

@InjectWithRefinery
class TraceExecutorTest {
	private static final String PROBLEM = """
			import builtin::strategy.

			class Car.

			pred canSee(Car a, Car b).

			transition rule foo(Car c1, @new c2) <->
				!canSee(c1, _)
			==>
				Car(c2),
				canSee(c1, c2).

			Car(car1).
			default !canSee(*, *).

			scope Car = 1..10.
			""";

	@Inject
	private ProblemLoader loader;

	@Inject
	private ModelSemanticsFactory semanticsFactory;

	@Inject
	private ModelGeneratorFactory generatorFactory;

	@Inject
	private RefineryDiagnostics diagnostics;

	@Test
	void noTraceTest() throws IOException {
		try (var semantics = semanticsFactory.createSemantics(load(""))) {
			assertThat(semantics.getTraceResult().isEmpty(), is(true));
			var activations = semantics.getEnabledTraceActivations(10);
			assertThat(activations.stream().map(TraceActivation::toStepText).toList(),
					contains("foo(car1, car2)."));
			assertThat(activations.getFirst().certain(), is(true));
			assertThat(activations.getFirst().kind(), is(tools.refinery.language.model.problem.RuleKind.TRANSITION));
		}
	}

	@Test
	void fireTraceTest() throws IOException {
		try (var semantics = semanticsFactory.createSemantics(load("""
				trace {
					foo(car1, car2).
					foo(car2, car3).
				}
				"""))) {
			var traceResult = semantics.getTraceResult();
			assertThat(traceResult.steps().stream().map(TraceStepResult::status).toList(),
					contains(TraceStepStatus.FIRED, TraceStepStatus.FIRED));
			var ids = createdIds(traceResult);
			assertThat(ids.keySet(), containsInAnyOrder("car2", "car3"));
			var problemTrace = semantics.getProblemTrace();
			int car1 = problemTrace.getNodeId("car1");
			var canSee = semantics.getPartialInterpretation(problemTrace.getPartialRelation("canSee"));
			assertThat(canSee.get(Tuple.of(car1, ids.get("car2"))), is(TruthValue.TRUE));
			assertThat(canSee.get(Tuple.of(ids.get("car2"), ids.get("car3"))), is(TruthValue.TRUE));
			assertThat(canSee.get(Tuple.of(car1, ids.get("car3"))), is(TruthValue.FALSE));
			var nodeNames = semantics.getNodesMetadata().list().stream()
					.map(nodeMetadata -> nodeMetadata.simpleName())
					.toList();
			assertThat(nodeNames, hasItems("car1", "car2", "car3"));
			assertThat(semantics.getEnabledTraceActivations(10).stream().map(TraceActivation::toStepText).toList(),
					contains("foo(car3, car4)."));
			assertThat(diagnostics.convertTraceIssues(traceResult), empty());
		}
	}

	@Test
	void notEnabledStepTest() throws IOException {
		try (var semantics = semanticsFactory.createSemantics(load("""
				trace {
					foo(car1, car2).
					foo(car1, car3).
					foo(car2, car4).
				}
				"""))) {
			var traceResult = semantics.getTraceResult();
			assertThat(traceResult.steps().stream().map(TraceStepResult::status).toList(),
					contains(TraceStepStatus.FIRED, TraceStepStatus.NOT_ENABLED, TraceStepStatus.SKIPPED));
			assertThat(createdIds(traceResult).keySet(), contains("car2"));
			var issues = diagnostics.convertTraceIssues(traceResult);
			assertThat(issues, hasSize(2));
			assertThat(issues.getFirst().getMessage(), containsString("precondition of 'foo'"));
			// The model stays in the state after the last step that fired.
			assertThat(semantics.getEnabledTraceActivations(10).stream().map(TraceActivation::toStepText).toList(),
					contains("foo(car2, car3)."));
		}
	}

	@Test
	void concretizeTraceTest() throws IOException {
		semanticsFactory.concretize(true);
		try (var semantics = semanticsFactory.createSemantics(load("""
				trace {
					foo(car1, car2).
				}
				"""))) {
			assertThat(semantics.getTraceResult().getFiredCount(), is(1));
			assertThat(semantics.checkConsistency().isConsistent(), is(true));
		}
	}

	@Test
	void generateFromTraceTest() throws IOException {
		try (var generator = generatorFactory.createGenerator(load("""
				trace {
					foo(car1, car2).
					foo(car2, car3).
				}
				"""))) {
			assertThat(generator.getTraceResult().getFiredCount(), is(2));
			var result = generator.tryGenerate();
			assertThat(result, is(GeneratorResult.REQUEST_FULFILLED));
			var problemTrace = generator.getProblemTrace();
			var ids = createdIds(generator.getTraceResult());
			var canSee = generator.getPartialInterpretation(problemTrace.getPartialRelation("canSee"));
			assertThat(canSee.get(Tuple.of(ids.get("car2"), ids.get("car3"))), is(TruthValue.TRUE));
		}
	}

	private Problem load(String trace) throws IOException {
		return loader.loadString(PROBLEM + "\n" + trace);
	}

	private static Map<String, Integer> createdIds(TraceResult traceResult) {
		return traceResult.createdNodes().entrySet().stream()
				.collect(Collectors.toMap(entry -> entry.getKey().getName(), Map.Entry::getValue));
	}
}
