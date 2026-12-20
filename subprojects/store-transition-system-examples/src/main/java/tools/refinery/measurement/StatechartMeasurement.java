package tools.refinery.measurement;


import tools.refinery.logic.term.Variable;
import tools.refinery.logic.term.cardinalityinterval.CardinalityIntervals;
import tools.refinery.logic.term.truthvalue.TruthValue;
import tools.refinery.store.dse.transition.Rule;
import tools.refinery.store.reasoning.actions.CleanupActionLiteral;
import tools.refinery.store.reasoning.actions.CreateNewActionLiteral;
import tools.refinery.store.reasoning.actions.PartialActionLiterals;
import tools.refinery.store.reasoning.representation.PartialRelation;
import tools.refinery.store.reasoning.seed.ModelSeed;
import tools.refinery.store.reasoning.translator.ConcretizationSettings;
import tools.refinery.store.reasoning.translator.metamodel.Metamodel;
import tools.refinery.store.reasoning.translator.metamodel.MetamodelBuilder;
import tools.refinery.store.reasoning.translator.predicate.BasePredicateTranslator;
import tools.refinery.store.transition.system.statespace.TransitionRule;
import tools.refinery.store.tuple.Tuple;

import java.io.File;
import java.util.*;

import static tools.refinery.logic.literal.Literals.not;
import static tools.refinery.logic.term.truthvalue.TruthValue.*;

public class StatechartMeasurement extends MeasurementBase {


	Map<Tuple, TruthValue> stateClassSet = new HashMap<>();
	Map<Tuple, TruthValue> transitionClassSet = new HashMap<>();

	Map<Tuple, TruthValue> outgoingTransitionSet = new HashMap<>();
	Map<Tuple, TruthValue> incomingTransitionSet = new HashMap<>();
	Map<Tuple, TruthValue> sourceSet = new HashMap<>();
	Map<Tuple, TruthValue> targetSet = new HashMap<>();
	Map<Tuple, TruthValue> existsSet = new HashMap<>();

	Map<Tuple, TruthValue> activeSet = new HashMap<>();




	static final String StateClassName = "State";
	static final String TransitionClassName = "Transition";

	static final String outgoingTransitionRelationName = "outgoing";
	static final String incomingTransitionRelationName = "incoming";
	static final String sourceRelationName = "source";
	static final String targetRelationName = "target";
	static final String existsName = "exists";

	static final String activeAttributeName = "active";


	PartialRelation stateClass = new PartialRelation(StateClassName, 1);
	PartialRelation transitionClass = new PartialRelation(TransitionClassName, 1);
	PartialRelation outgoingTransition = new PartialRelation(outgoingTransitionRelationName, 2);
	PartialRelation incomingTransition = new PartialRelation(incomingTransitionRelationName, 2);
	PartialRelation source = new PartialRelation(sourceRelationName, 2);
	PartialRelation sourceInvalidMultiplicity = new PartialRelation("source::invalidMultiplicity", 1);
	PartialRelation target = new PartialRelation(targetRelationName, 2);
	PartialRelation targetInvalidMultiplicity = new PartialRelation("target::invalidMultiplicity", 1);

	PartialRelation active = new PartialRelation(activeAttributeName, 1);


	MetamodelBuilder builder = Metamodel.builder()
			.type(stateClass)
			.type(transitionClass)
			.reference(outgoingTransition, referenceBuilder -> referenceBuilder
					.source(stateClass)
					.target(transitionClass)
					.opposite(source)
					.defaultValue(TruthValue.FALSE))
			.reference(incomingTransition, referenceBuilder -> referenceBuilder
					.source(stateClass)
					.target(transitionClass)
					.opposite(target)
					.defaultValue(TruthValue.FALSE))
			.reference(source, referenceBuilder -> referenceBuilder
					.source(transitionClass)
					.target(stateClass)
					.opposite(outgoingTransition)
					.multiplicity(CardinalityIntervals.ONE, sourceInvalidMultiplicity)
					.defaultValue(TruthValue.FALSE))
			.reference(target, referenceBuilder -> referenceBuilder
					.source(transitionClass)
					.target(stateClass)
					.opposite(incomingTransition)
					.multiplicity(CardinalityIntervals.ONE, targetInvalidMultiplicity)
					.defaultValue(TruthValue.FALSE))
			;

	Metamodel metamodel = builder.build();

	PartialRelation stateTransitionPreconditionPartialRelation = new PartialRelation("stateTransition_precondition", 3);
	TransitionRule stateTransition = new TransitionRule(stateTransitionPreconditionPartialRelation,
			Rule.of("stateTransition", (builder, t, from, to) -> builder
					.clause(
							transitionClass.call(t),
							stateClass.call(from),
							stateClass.call(to),
							outgoingTransition.call(from, t),
							incomingTransition.call(to, t),
							active.call(from)
					)
					.action(
							PartialActionLiterals.modify(active, FALSE, from),
							PartialActionLiterals.modify(active, TRUE, to)
					)));

	PartialRelation injectLoopPreconditionPartialRelation = new PartialRelation("injectLoop_precondition", 1);
	TransitionRule injectLoop = new TransitionRule(injectLoopPreconditionPartialRelation,
			Rule.of("injectLoop", (builder, s) -> builder
					.clause(
							stateClass.call(s)
					)
					.action(t -> List.of(
									new CreateNewActionLiteral(t),
									PartialActionLiterals.modify(transitionClass, TRUE, t),
									PartialActionLiterals.modify(outgoingTransition, TRUE, s, t),
									PartialActionLiterals.modify(incomingTransition, TRUE, s, t)
							)
					)));

	PartialRelation repairLoopPreconditionPartialRelation = new PartialRelation("repairLoop_precondition", 2);
	TransitionRule repairLoop = new TransitionRule(repairLoopPreconditionPartialRelation,
			Rule.of("repairLoop", (builder, s, t) -> builder
					.clause(
							stateClass.call(s),
							transitionClass.call(t),
							outgoingTransition.call(s, t),
							incomingTransition.call(s, t)
					)
					.action(
							new CleanupActionLiteral(t, true)
					)));

	PartialRelation injectNoOutgoingPreconditionPartialRelation = new PartialRelation(
			"injectNoOutgoing_precondition", 2);
	TransitionRule injectNoOutgoing = new TransitionRule(injectNoOutgoingPreconditionPartialRelation,
			Rule.of("injectNoOutgoing", (builder, s, t) -> builder
					.clause(
							stateClass.call(s),
							transitionClass.call(t),
							outgoingTransition.call(s, t)
					)
					.action(

							new CleanupActionLiteral(t, true)
					)));

	PartialRelation repairNoOutgoingPreconditionPartialRelation = new PartialRelation(
			"repairNoOutgoing_precondition", 1);
	TransitionRule repairNoOutgoing = new TransitionRule(repairNoOutgoingPreconditionPartialRelation,
			Rule.of("repairNoOutgoing", (builder, s1) -> builder
					.clause(
							stateClass.call(s1),
							not(outgoingTransition.call(s1, Variable.of()))
					)
					.action((s2, t1, t2) -> List.of(
							new CreateNewActionLiteral(s2),
							PartialActionLiterals.modify(stateClass, TRUE, s2),
							new CreateNewActionLiteral(t1),
							PartialActionLiterals.modify(transitionClass, TRUE, t1),
							PartialActionLiterals.modify(outgoingTransition, TRUE, s1, t1),
							PartialActionLiterals.modify(incomingTransition, TRUE, s2, t1),
							new CreateNewActionLiteral(t2),
							PartialActionLiterals.modify(transitionClass, TRUE, t2),
							PartialActionLiterals.modify(outgoingTransition, TRUE, s2, t2),
							PartialActionLiterals.modify(incomingTransition, TRUE, s1, t2)
					))));



	@Override
	protected String getModelFilePrefix() {
		return "statechart";
	}

	@Override
	protected String getDefaultInputFolder() {
		return "input/models/statechart";
	}

	@Override
	protected String getVisualizationOutputPath() {
		return "output_visualization/statechart_abstraction_test" + size;
	}

	@Override
	protected Metamodel getMetamodel() {
		return metamodel;
	}

	@Override
	protected void configureDomain() {
		classMaps.put(StateClassName, stateClassSet);
		classMaps.put(TransitionClassName, transitionClassSet);
		relationMaps.put(outgoingTransitionRelationName, outgoingTransitionSet);
		relationMaps.put(incomingTransitionRelationName, incomingTransitionSet);
		relationMaps.put(sourceRelationName, sourceSet);
		relationMaps.put(targetRelationName, targetSet);

		storeBuilder = storeBuilder.with(new BasePredicateTranslator(active, List.of(stateClass), Set.of(), UNKNOWN,
				new ConcretizationSettings(true, true)));
	}

	@Override
	protected List<ScenarioRule> getScenarioRules(MeasurementScenario scenario) {
		return switch (scenario) {
			case QUERY -> List.of();
			case SIMULATE -> List.of(
					ScenarioRule.fireOne(stateTransition, transitionClass, stateClass, stateClass));
			case INJECT -> List.of(
					ScenarioRule.fireOne(injectLoop, stateClass),
					ScenarioRule.fireAll(injectNoOutgoing, stateClass, transitionClass));
			case REPAIR -> List.of(
					ScenarioRule.fireOne(repairLoop, stateClass, transitionClass),
					ScenarioRule.fireOne(repairNoOutgoing, stateClass));
		};
	}

	@Override
	protected void loadInput(String folder) {
		super.loadInput(folder);
		var existsFile = new File(folder, fileNamePrefix + existsName + ".csv");
		System.out.println("Loading relation: exists from file: " + existsFile.getName());
		readCsv(existsFile, row -> existsSet.put(Tuple.of(nodeId(row[0])), truthValue(row[1])));
		activeSet.put(Tuple.of(0), TRUE); // set the initial state as active
	}

	@Override
	protected Map<Tuple, TruthValue> getExistsSeed() {
		return existsSet;
	}

	@Override
	protected void seedModel(ModelSeed.Builder seedBuilder) {
		seedFromMaps(seedBuilder, classMaps, UNKNOWN, stateClass, transitionClass);
		seedFromMaps(seedBuilder, relationMaps, UNKNOWN, source, target);
		seedFromMaps(seedBuilder, relationMaps, FALSE, outgoingTransition, incomingTransition);
		seed(seedBuilder, active, activeSet, FALSE);
	}
}
