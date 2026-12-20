package tools.refinery.measurement;

import tools.refinery.logic.dnf.Query;
import tools.refinery.logic.dnf.QueryBuilder;
import tools.refinery.logic.dnf.RelationalQuery;
import tools.refinery.logic.term.NodeVariable;
import tools.refinery.logic.term.Variable;
import tools.refinery.logic.term.abstractdomain.AbstractDomainTerms;
import tools.refinery.logic.term.cardinalityinterval.CardinalityIntervals;
import tools.refinery.logic.term.intinterval.IntInterval;
import tools.refinery.logic.term.intinterval.IntIntervalDomain;
import tools.refinery.logic.term.intinterval.IntIntervalTerms;
import tools.refinery.logic.term.truthvalue.TruthValue;
import tools.refinery.store.dse.modification.ModificationAdapter;
import tools.refinery.store.dse.propagation.PropagationAdapter;
import tools.refinery.store.dse.transition.DesignSpaceExplorationAdapter;
import tools.refinery.store.dse.transition.Rule;
import tools.refinery.store.dse.transition.RuleBuilder;
import tools.refinery.store.dse.transition.objectives.Criterion;
import tools.refinery.store.query.ModelQueryAdapter;
import tools.refinery.store.query.interpreter.QueryInterpreterAdapter;
import tools.refinery.store.reasoning.ReasoningAdapter;
import tools.refinery.store.reasoning.ReasoningBuilder;
import tools.refinery.store.reasoning.actions.*;
import tools.refinery.store.reasoning.interpretation.PartialNeighborhoodCalculator;
import tools.refinery.store.reasoning.literal.Concreteness;
import tools.refinery.store.reasoning.literal.Modality;
import tools.refinery.store.reasoning.representation.PartialFunction;
import tools.refinery.store.reasoning.representation.PartialRelation;
import tools.refinery.store.reasoning.representation.PartialSymbol;
import tools.refinery.store.reasoning.seed.ModelSeed;
import tools.refinery.store.reasoning.translator.ConcretizationSettings;
import tools.refinery.store.reasoning.translator.attribute.AttributeInfo;
import tools.refinery.store.reasoning.translator.containment.ContainmentHierarchyTranslator;
import tools.refinery.store.reasoning.translator.metamodel.Metamodel;
import tools.refinery.store.reasoning.translator.metamodel.MetamodelBuilder;
import tools.refinery.store.reasoning.translator.metamodel.MetamodelTranslator;
import tools.refinery.store.reasoning.translator.multiobject.MultiObjectTranslator;
import tools.refinery.store.reasoning.translator.predicate.BasePredicateTranslator;
import tools.refinery.store.reasoning.translator.predicate.PredicateTranslator;
import tools.refinery.store.statecoding.StateCoderAdapter;
import tools.refinery.store.transition.system.TransitionSystemAdapter;
import tools.refinery.store.transition.system.statespace.TransitionRule;
import tools.refinery.store.tuple.Tuple;

import java.io.File;
import java.math.BigInteger;
import java.util.*;
import java.util.stream.IntStream;

import static tools.refinery.logic.literal.Literals.not;
import static tools.refinery.logic.term.truthvalue.TruthValue.*;
import static tools.refinery.store.reasoning.literal.PartialLiterals.*;

public class TrainBenchmarkMeasurement extends MeasurementBase {

	String fileNamePrefix = "railway-";

	int firstFreeId = 0;
	int POSITION_FAILURE = firstFreeId++;
	int POSITION_STRAIGHT = firstFreeId++;
	int POSITION_DIVERGING = firstFreeId++;
	int SIGNAL_FAILURE = firstFreeId++;
	int SIGNAL_STOP = firstFreeId++;
	int SIGNAL_GO = firstFreeId++;

	Map<Tuple, TruthValue> regionClassSet = new HashMap<>();
	Map<Tuple, TruthValue> semaphoreClassSet = new HashMap<>();
	Map<Tuple, TruthValue> routeClassSet = new HashMap<>();
	Map<Tuple, TruthValue> switchPositionClassSet = new HashMap<>();
	Map<Tuple, TruthValue> sensorClassSet = new HashMap<>();
	Map<Tuple, TruthValue> segmentClassSet = new HashMap<>();
	Map<Tuple, TruthValue> switchClassSet = new HashMap<>();
	Map<Tuple, TruthValue> railwayContainerClassSet = new HashMap<>();
	Map<Tuple, TruthValue> trackElementClassSet = new HashMap<>();
	Map<Tuple, TruthValue> trainClassSet = new HashMap<>();

	Map<Tuple, TruthValue> sensorsMap = new HashMap<>();
	Map<Tuple, TruthValue> elementsMap = new HashMap<>();
	Map<Tuple, TruthValue> followsMap = new HashMap<>();
	Map<Tuple, TruthValue> requiresMap = new HashMap<>();
	Map<Tuple, TruthValue> entryMap = new HashMap<>();
	Map<Tuple, TruthValue> exitMap = new HashMap<>();
	Map<Tuple, TruthValue> routeMap = new HashMap<>();
	Map<Tuple, TruthValue> targetMap = new HashMap<>();
	Map<Tuple, TruthValue> monitoredByMap = new HashMap<>();
	Map<Tuple, TruthValue> connectsToMap = new HashMap<>();
	Map<Tuple, TruthValue> semaphoresMap = new HashMap<>();
	Map<Tuple, TruthValue> straightMap = new HashMap<>();
	Map<Tuple, TruthValue> divergingMap = new HashMap<>();
	Map<Tuple, TruthValue> monitorsMap = new HashMap<>();
	Map<Tuple, TruthValue> positionsMap = new HashMap<>();
	Map<Tuple, TruthValue> regionsMap = new HashMap<>();
	Map<Tuple, TruthValue> routesMap = new HashMap<>();
	Map<Tuple, TruthValue> locationMap = new HashMap<>();
	Map<Tuple, IntInterval> lengthMap = new HashMap<>();

	Map<Tuple, TruthValue> signalMap = new HashMap<>();
	Map<Tuple, TruthValue> positionMap = new HashMap<>();
	Map<Tuple, TruthValue> currentPositionMap = new HashMap<>();

	Map<Tuple, TruthValue> activeMap = new HashMap<>();

	Map<String, Tuple> positionEnumMap = new HashMap<>();
	Map<String, Tuple> signalEnumMap = new HashMap<>();

	Map<String, Map<Tuple, TruthValue>> classMaps = new HashMap<>();
	Map<String, Map<Tuple, TruthValue>> relationMaps = new HashMap<>();
	Map<String, Map<String, Tuple>> enumMaps = new HashMap<>();
	Map<String, Map<Tuple, TruthValue>> enumAttributeMaps = new HashMap<>();
	Map<String, Map<Tuple, TruthValue>> booleanAttributeMaps = new HashMap<>();
	Map<String, Map<Tuple, IntInterval>> intAttributeMaps = new HashMap<>();

	static final String RailwayContainerClassName = "RailwayContainer";
	static final String RegionClassName = "Region";
	static final String SemaphoreClassName = "Semaphore";
	static final String RouteClassName = "Route";
	static final String SwitchPositionClassName = "SwitchPosition";
	static final String TrackElementClassName = "TrackElement";
	static final String SensorClassName = "Sensor";
	static final String SegmentClassName = "Segment";
	static final String SwitchClassName = "Switch";
	static final String PositionEnumName = "Position";
	static final String SignalEnumName = "Signal";
	static final String TrainClassName = "Train";

	static final String routesRelationName = "routes";
	static final String regionsRelationName = "regions";
	static final String sensorsRelationName = "sensors";
	static final String elementsRelationName = "elements";
	static final String signalRelationName = "signal";
	static final String followsRelationName = "follows";
	static final String requiresRelationName = "requires";
	static final String entryRelationName = "entry";
	static final String exitRelationName = "exit";
	static final String routeRelationName = "route";
	static final String targetRelationName = "target";
	static final String positionRelationName = "position";
	static final String monitoredByRelationName = "monitoredBy";
	static final String connectsToRelationName = "connectsTo";
	static final String monitorsRelationName = "monitors";
	static final String semaphoresRelationName = "semaphores";
	static final String positionsRelationName = "positions";
	static final String currentPositionRelationName = "currentPosition";
	static final String straightRelationName = "straight";
	static final String divergingRelationName = "diverging";
	static final String locationRelationName = "location";

	static final String lengthAttributeName = "length";
	static final String activeAttributeName = "active";

	//	Classes
	PartialRelation railwayContainerClass = new PartialRelation(RailwayContainerClassName, 1);
	PartialRelation regionClass = new PartialRelation(RegionClassName, 1);
	PartialRelation semaphoreClass = new PartialRelation(SemaphoreClassName, 1);
	PartialRelation routeClass = new PartialRelation(RouteClassName, 1);
	PartialRelation switchPositionClass = new PartialRelation(SwitchPositionClassName, 1);
	PartialRelation trackElementClass = new PartialRelation(TrackElementClassName, 1);
	PartialRelation sensorClass = new PartialRelation(SensorClassName, 1);
	PartialRelation segmentClass = new PartialRelation(SegmentClassName, 1);
	PartialRelation switchClass = new PartialRelation(SwitchClassName, 1);
	PartialRelation trainClass = new PartialRelation(TrainClassName, 1);

	//	Enums
	PartialRelation positionEnum = new PartialRelation(PositionEnumName, 1);
	PartialRelation signalEnum = new PartialRelation(SignalEnumName, 1);

	//	References
	PartialRelation routes = new PartialRelation(routesRelationName, 2);
	PartialRelation regions = new PartialRelation(regionsRelationName, 2);
	PartialRelation sensors = new PartialRelation(sensorsRelationName, 2);
	PartialRelation elements = new PartialRelation(elementsRelationName, 2);
	PartialRelation signal = new PartialRelation(signalRelationName, 2);
	PartialRelation follows = new PartialRelation(followsRelationName, 2);
	PartialRelation requires = new PartialRelation(requiresRelationName, 2);
	PartialRelation entry = new PartialRelation(entryRelationName, 2);
	PartialRelation exit = new PartialRelation(exitRelationName, 2);
	PartialRelation route = new PartialRelation(routeRelationName, 2);
	PartialRelation target = new PartialRelation(targetRelationName, 2);
	PartialRelation position = new PartialRelation(positionRelationName, 2);
	PartialRelation monitoredBy = new PartialRelation(monitoredByRelationName, 2);
	PartialRelation connectsTo = new PartialRelation(connectsToRelationName, 2);
	PartialRelation monitors = new PartialRelation(monitorsRelationName, 2);
	PartialRelation semaphores = new PartialRelation(semaphoresRelationName, 2);
	PartialRelation positions = new PartialRelation(positionsRelationName, 2);
	PartialRelation currentPosition = new PartialRelation(currentPositionRelationName, 2);
	PartialRelation straight = new PartialRelation(straightRelationName, 2);
	PartialRelation diverging = new PartialRelation(divergingRelationName, 2);
	PartialRelation location = new PartialRelation(locationRelationName, 2);


	PartialRelation signalInvalidMultiplicity = new PartialRelation("signal::invalidMultiplicity", 1);
	PartialRelation entryInvalidMultiplicity = new PartialRelation("entry::invalidMultiplicity", 1);
	PartialRelation exitInvalidMultiplicity = new PartialRelation("exit::invalidMultiplicity", 1);
	PartialRelation targetInvalidMultiplicity = new PartialRelation("target::invalidMultiplicity", 1);
	PartialRelation positionInvalidMultiplicity = new PartialRelation("position::invalidMultiplicity", 1);
	PartialRelation currentPositionInvalidMultiplicity = new PartialRelation("currentPosition::invalidMultiplicity", 1);
	PartialRelation straightInvalidMultiplicity = new PartialRelation("straight::invalidMultiplicity", 1);
	PartialRelation divergingInvalidMultiplicity = new PartialRelation("diverging::invalidMultiplicity", 1);
	PartialRelation locationInvalidMultiplicity = new PartialRelation("location::invalidMultiplicity", 1);


	PartialFunction<IntInterval, BigInteger> length = PartialSymbol.of(lengthAttributeName, 1, IntIntervalDomain.INSTANCE);

	PartialRelation active = new PartialRelation(activeAttributeName, 1);


	MetamodelBuilder metamodelBuilder = Metamodel.builder()
			.type(railwayContainerClass)
			.type(regionClass)
			.type(semaphoreClass)
			.type(routeClass)
			.type(switchPositionClass)
			.type(trackElementClass, true, Set.of())
			.type(sensorClass)
			.type(segmentClass, trackElementClass)
			.type(switchClass, trackElementClass)
			.type(trainClass)

			.type(positionEnum)
			.type(signalEnum)

			.attribute(length, new AttributeInfo(segmentClass, IntInterval.UNKNOWN))

			.reference(routes, referenceBuilder -> referenceBuilder
					.source(railwayContainerClass)
					.target(routeClass)
					.containment(true)
					.defaultValue(FALSE))
			.reference(regions, referenceBuilder -> referenceBuilder
					.source(railwayContainerClass)
					.target(regionClass)
					.containment(true)
					.defaultValue(FALSE))
			.reference(sensors, referenceBuilder -> referenceBuilder
					.source(regionClass)
					.target(sensorClass)
					.containment(true)
					.defaultValue(FALSE))
			.reference(elements, referenceBuilder -> referenceBuilder
					.source(regionClass)
					.target(trackElementClass)
					.containment(true)
					.defaultValue(FALSE))
			.reference(signal, referenceBuilder -> referenceBuilder
					.source(semaphoreClass)
					.target(signalEnum)
					.multiplicity(CardinalityIntervals.LONE, signalInvalidMultiplicity)
					.defaultValue(FALSE))
			.reference(follows, referenceBuilder -> referenceBuilder
					.source(routeClass)
					.target(switchPositionClass)
					.containment(true)
					.opposite(route)
					.defaultValue(FALSE))
			.reference(requires, referenceBuilder -> referenceBuilder
					.source(routeClass)
					.target(sensorClass)
					.defaultValue(FALSE))
			.reference(entry, referenceBuilder -> referenceBuilder
					.source(routeClass)
					.target(semaphoreClass)
					.multiplicity(CardinalityIntervals.LONE, entryInvalidMultiplicity)
					.defaultValue(FALSE))
			.reference(exit, referenceBuilder -> referenceBuilder
					.source(routeClass)
					.target(semaphoreClass)
					.multiplicity(CardinalityIntervals.LONE, exitInvalidMultiplicity)
					.defaultValue(FALSE))
			.reference(route, referenceBuilder -> referenceBuilder
					.source(switchPositionClass)
					.target(routeClass)
					.opposite(follows)
					.defaultValue(FALSE))
			.reference(target, referenceBuilder -> referenceBuilder
					.source(switchPositionClass)
					.target(switchClass)
					.opposite(positions)
					.multiplicity(CardinalityIntervals.ONE, targetInvalidMultiplicity)
					.defaultValue(FALSE))
			.reference(position, referenceBuilder -> referenceBuilder
					.source(switchPositionClass)
					.target(positionEnum)
					.multiplicity(CardinalityIntervals.LONE, positionInvalidMultiplicity)
					.defaultValue(FALSE))
			.reference(monitoredBy, referenceBuilder -> referenceBuilder
					.source(trackElementClass)
					.target(sensorClass)
					.opposite(monitors)
					.defaultValue(FALSE))
			.reference(connectsTo, referenceBuilder -> referenceBuilder
					.source(trackElementClass)
					.target(trackElementClass)
					.defaultValue(FALSE))
			.reference(monitors, referenceBuilder -> referenceBuilder
					.source(sensorClass)
					.target(trackElementClass)
					.opposite(monitoredBy)
					.defaultValue(FALSE))
			.reference(semaphores, referenceBuilder -> referenceBuilder
					.source(segmentClass)
					.target(semaphoreClass)
					.containment(true)
					.defaultValue(FALSE))
			.reference(positions, referenceBuilder -> referenceBuilder
					.source(switchClass)
					.target(switchPositionClass)
					.opposite(target)
					.defaultValue(FALSE))
			.reference(currentPosition, referenceBuilder -> referenceBuilder
					.source(switchClass)
					.target(positionEnum)
					.multiplicity(CardinalityIntervals.LONE, currentPositionInvalidMultiplicity)
					.defaultValue(FALSE))
			.reference(straight, referenceBuilder -> referenceBuilder
					.source(switchClass)
					.target(trackElementClass)
					.multiplicity(CardinalityIntervals.LONE, straightInvalidMultiplicity)
					.defaultValue(FALSE))
			.reference(diverging, referenceBuilder -> referenceBuilder
					.source(switchClass)
					.target(trackElementClass)
					.multiplicity(CardinalityIntervals.LONE, divergingInvalidMultiplicity)
					.defaultValue(FALSE))
			.reference(location, referenceBuilder -> referenceBuilder
					.source(trainClass)
					.target(trackElementClass)
					.multiplicity(CardinalityIntervals.LONE, locationInvalidMultiplicity)
					.defaultValue(FALSE));

	Metamodel metamodel = metamodelBuilder.build();

	RelationalQuery posLength;
	RelationalQuery posLengthLifted;
	RelationalQuery switchMonitored;
	RelationalQuery switchMonitoredLifted;
	RelationalQuery routeSensor;
	RelationalQuery routeSensorLifted;
	RelationalQuery switchSet;
	RelationalQuery switchSetLifted;
	RelationalQuery connectedSegments;
	RelationalQuery connectedSegmentsLifted;
	RelationalQuery semaphoreNeighbor;
	RelationalQuery semaphoreNeighborLifted;

	PartialRelation injectConnectedSegmentsPreconditionPartialRelation = new PartialRelation(
			"injectConnectedSegments_precondition", 4);
	TransitionRule injectConnectedSegments = new TransitionRule(injectConnectedSegmentsPreconditionPartialRelation,
			Rule.of("injectConnectedSegments", (builder, sensor, segment1,  segment3, region) -> builder
					.clause(
							sensorClass.call(sensor),
							segmentClass.call(segment1),
							segmentClass.call(segment3),
							elements.call(region, segment1),
							monitoredBy.call(segment1, sensor),
							monitoredBy.call(segment3, sensor),
							connectsTo.call(segment1, segment3),
							segment1.notEquivalent(segment3)
					)
					.action(segment2 -> List.of(
							new CreateNewActionLiteral(segment2),
							PartialActionLiterals.modify(elements, TRUE, region, segment2),
							PartialActionLiterals.modify(length, IntInterval.of(500), segment2),
							PartialActionLiterals.modify(segmentClass, TRUE, segment2),
							PartialActionLiterals.modify(connectsTo, FALSE, segment1, segment3),
							PartialActionLiterals.modify(connectsTo, TRUE, segment1, segment2),
							PartialActionLiterals.modify(connectsTo, TRUE, segment2, segment3),
							PartialActionLiterals.modify(monitoredBy, TRUE, segment2, sensor))
					)));

	PartialRelation repairConnectedSegmentsPreconditionPartialRelation = new PartialRelation(
			"repairConnectedSegments_precondition", 3);
	TransitionRule repairConnectedSegments = new TransitionRule(repairConnectedSegmentsPreconditionPartialRelation,
			Rule.of("repairConnectedSegments", (builder, segment1, segment2, segment3) -> builder
					.clause( (segment4, segment5, segment6, sensor) -> List.of(
									segmentClass.call(segment1),
									segmentClass.call(segment2),
									segmentClass.call(segment3),
									segmentClass.call(segment4),
									segmentClass.call(segment5),
									segmentClass.call(segment6),
									connectsTo.call(segment1, segment2),
									connectsTo.call(segment2, segment3),
									connectsTo.call(segment3, segment4),
									connectsTo.call(segment4, segment5),
									connectsTo.call(segment5, segment6),
									monitoredBy.call(segment1, sensor),
									monitoredBy.call(segment2, sensor),
									monitoredBy.call(segment3, sensor),
									monitoredBy.call(segment4, sensor),
									monitoredBy.call(segment5, sensor),
									monitoredBy.call(segment6, sensor),
									segment1.notEquivalent(segment2),
									segment1.notEquivalent(segment3),
									segment1.notEquivalent(segment4),
									segment1.notEquivalent(segment5),
									segment1.notEquivalent(segment6),
									segment2.notEquivalent(segment3),
									segment2.notEquivalent(segment4),
									segment2.notEquivalent(segment5),
									segment2.notEquivalent(segment6),
									segment3.notEquivalent(segment4),
									segment3.notEquivalent(segment5),
									segment3.notEquivalent(segment6),
									segment4.notEquivalent(segment5),
									segment4.notEquivalent(segment6),
									segment5.notEquivalent(segment6)
							)
					)
					.action(
							new CleanupActionLiteral(segment2, true),
							PartialActionLiterals.modify(connectsTo, TRUE, segment1, segment3)
					)));

	PartialRelation injectPosLengthPreconditionPartialRelation = new PartialRelation("injectPosLength_precondition", 1);
	TransitionRule injectPosLength = new TransitionRule(injectPosLengthPreconditionPartialRelation,
			Rule.of("injectPosLength", (builder, segment) -> builder
					.clause(
							segmentClass.call(segment)
					)
					.action(
							PartialActionLiterals.modify(length, IntInterval.of(0), segment)
					)));

	PartialRelation repairPosLengthPreconditionPartialRelation = new PartialRelation("repairPosLength_precondition", 1);
	TransitionRule repairPosLength = new TransitionRule(repairPosLengthPreconditionPartialRelation,
			Rule.of("repairPosLength", (builder, segment) -> builder
					.clause(
							segmentClass.call(segment),
							partialCheck(AbstractDomainTerms.lessEq(
									IntIntervalDomain.INSTANCE,
									length.call(segment),
									IntIntervalTerms.constant(IntInterval.ZERO)
							))
					)
					.action(
							PartialActionLiterals.modifyComputed(
									length,
									List.of(segment),
									Query.of(IntInterval.class, (builder2, segment2, output) -> builder2.clause(
											must(segmentClass.call(segment2)),
											output.assign(IntIntervalTerms.add(
													IntIntervalTerms.mul(
															IntIntervalTerms.constant(IntInterval.of(-1)),
															length.call(Concreteness.PARTIAL, segment2)
													),
													IntIntervalTerms.constant(IntInterval.ONE)
											)))),
									List.of(segment)
							)
					)));

	PartialRelation injectRouteSensorPreconditionPartialRelation = new PartialRelation(
			"injectRouteSensor_precondition", 2);
	TransitionRule injectRouteSensor = new TransitionRule(injectRouteSensorPreconditionPartialRelation,
			Rule.of("injectRouteSensor", (builder, route, sensor) -> builder
					.clause(
							routeClass.call(route),
							sensorClass.call(sensor),
							requires.call(route, sensor)
					)
					.action(
							PartialActionLiterals.modify(requires, FALSE, route, sensor)
					)));

	PartialRelation repairRouteSensorPreconditionPartialRelation = new PartialRelation(
			"repairRouteSensor_precondition", 2);
	TransitionRule repairRouteSensor = new TransitionRule(repairRouteSensorPreconditionPartialRelation,
			Rule.of("repairRouteSensor", (builder, route, sensor) -> builder
					.clause((sw, swP) -> List.of(
									routeClass.call(route),
									sensorClass.call(sensor),
									monitoredBy.call(sw, sensor),
									target.call(swP, sw),
									follows.call(route, swP),
									not(requires.call(route, sensor))
							)
					)
					.action(
							PartialActionLiterals.modify(requires, TRUE, route, sensor)
					)));

	PartialRelation injectSemaphoreNeighborPreconditionPartialRelation = new PartialRelation(
			"injectSemaphoreNeighbor_precondition", 2);
	TransitionRule injectSemaphoreNeighbor = new TransitionRule(injectSemaphoreNeighborPreconditionPartialRelation,
			Rule.of("injectSemaphoreNeighbor", (builder, semaphore, route) -> builder
					.clause(
							semaphoreClass.call(semaphore),
							routeClass.call(route),
							entry.call(route, semaphore)
					)
					.action(
							PartialActionLiterals.modify(entry, FALSE, route, semaphore)
					)));

	PartialRelation repairSemaphoreNeighborPreconditionPartialRelation = new PartialRelation(
			"repairSemaphoreNeighbor_precondition", 2);
	TransitionRule repairSemaphoreNeighbor = new TransitionRule(repairSemaphoreNeighborPreconditionPartialRelation,
			Rule.of("repairSemaphoreNeighbor", (builder, semaphore, route2) -> builder
					.clause((route1, sensor1, sensor2, te1, te2) -> List.of(
									exit.call(route1, semaphore),
									requires.call(route1, sensor1),
									monitoredBy.call(te1, sensor1),
									connectsTo.call(te1, te2),
									monitoredBy.call(te2, sensor2),
									requires.call(route2, sensor2),
									not(entry.call(route2, semaphore)),
									route1.notEquivalent(route2)
							)
					)
					.action(
							PartialActionLiterals.modify(entry, TRUE, route2, semaphore)
					)));

	PartialRelation injectSwitchMonitoredPreconditionPartialRelation = new PartialRelation(
			"injectSwitchMonitored_precondition", 2);
	TransitionRule injectSwitchMonitored = new TransitionRule(injectSwitchMonitoredPreconditionPartialRelation,
			Rule.of("injectSwitchMonitored", (builder, sw, sensor) -> builder
					.clause(
							switchClass.call(sw),
							sensorClass.call(sensor),
							monitoredBy.call(sw, sensor)
					)
					.action(
							PartialActionLiterals.modify(monitoredBy, FALSE, sw, sensor)
					)));

	PartialRelation repairSwitchMonitoredPreconditionPartialRelation = new PartialRelation(
			"repairSwitchMonitored_precondition", 2);
	TransitionRule repairSwitchMonitored = new TransitionRule(repairSwitchMonitoredPreconditionPartialRelation,
			Rule.of("repairSwitchMonitored", (builder, sw, region) -> builder
					.clause(
							switchClass.call(sw),
							elements.call(region, sw),
							not(monitoredBy.call(sw, Variable.of()))
					)
					.action(sensor -> List.of(
									new CreateNewActionLiteral(sensor),
									PartialActionLiterals.modify(sensors, TRUE, region, sensor),
									PartialActionLiterals.modify(sensorClass, TRUE, sensor),
									PartialActionLiterals.modify(monitoredBy, TRUE, sw, sensor)
							)
					)));

	PartialRelation injectSwitchSetPreconditionPartialRelation = new PartialRelation(
			"injectSwitchSet_precondition", 3);
	TransitionRule injectSwitchSet = new TransitionRule(injectSwitchSetPreconditionPartialRelation,
			Rule.of("injectSwitchSet", (builder, sw, currentPos, pos) -> builder
					.clause(
							switchClass.call(sw),
							positionEnum.call(currentPos),
							positionEnum.call(pos),
							currentPosition.call(sw, currentPos),
							currentPos.notEquivalent(pos)
					)
					.action(
							PartialActionLiterals.modify(currentPosition, FALSE, sw, currentPos),
							PartialActionLiterals.modify(currentPosition, TRUE, sw, pos)
					)));

	// The swP is a parameter rather than a clause variable, so that we can fully merge the precondition
	PartialRelation repairSwitchSetPreconditionPartialRelation = new PartialRelation(
			"repairSwitchSet_precondition", 4);
	TransitionRule repairSwitchSet = new TransitionRule(repairSwitchSetPreconditionPartialRelation,
			Rule.of("repairSwitchSet", (builder, sw, swP, swCurrentPosition, swpPosition) -> builder
					.clause((route, semaphore, GO) -> List.of(
									switchPositionClass.call(swP),
									switchClass.call(sw),
									positionEnum.call(swCurrentPosition),
									positionEnum.call(swpPosition),
									GO.isConstant(this.SIGNAL_GO),

									active.call(route),
									entry.call(route, semaphore),
									follows.call(route, swP),
									target.call(swP, sw),

									signal.call(semaphore, GO),
									position.call(swP, swpPosition),
									currentPosition.call(sw, swCurrentPosition),
									swCurrentPosition.notEquivalent(swpPosition)
							)
					)
					.action(
							PartialActionLiterals.modify(currentPosition, FALSE, sw, swCurrentPosition),
							PartialActionLiterals.modify(currentPosition, TRUE, sw, swpPosition)
					)));

	RelationalQuery routeExit = Query.of("routeExit", (builder, route, segment) -> builder
			.clause(semaphore -> List.of(
					routeClass.call(route),
					segmentClass.call(segment),
					exit.call(route, semaphore),
					semaphores.call(segment, semaphore)
			)));

	RelationalQuery activeRouteExit = Query.of("activeRouteExit", (builder, route, segment) -> builder
			.clause(
					active.call(route),
					routeExit.call(route, segment)
			));

	RelationalQuery routeEntry = Query.of("routeEntry", (builder, route, segment) -> builder
			.clause(semaphore -> List.of(
					routeClass.call(route),
					segmentClass.call(segment),
					entry.call(route, semaphore),
					semaphores.call(segment, semaphore)
			)));

	RelationalQuery activeRouteEntry = Query.of("activeRouteEntry", (builder, route, segment) -> builder
			.clause(
					active.call(route),
					routeEntry.call(route, segment)
			));

	RelationalQuery activeRouteSwitch = Query.of("activeRouteSwitch", (builder, route, sw) -> builder
			.clause(swP -> List.of(
					routeClass.call(route),
					switchClass.call(sw),
					active.call(route),
					follows.call(route, swP),
					target.call(swP, sw)
			)));

	PartialRelation activateRoutePreconditionPartialRelation = new PartialRelation("activateRoute_precondition", 1);
	TransitionRule activateRoute = new TransitionRule(activateRoutePreconditionPartialRelation,
			Rule.of("activateRoute", (builder, route) -> builder
					.clause(segment -> List.of(
							routeClass.call(route),
							not(active.call(route)),
							routeEntry.call(route, segment),
							not(activeRouteEntry.call(Variable.of(), segment))
					))
					.action(
							PartialActionLiterals.modify(active, TRUE, route)
					)));

	PartialRelation placeTrainOnRoutePreconditionPartialRelation = new PartialRelation(
			"placeTrainOnRoute_precondition", 5);
	TransitionRule placeTrainOnRoute = new TransitionRule(placeTrainOnRoutePreconditionPartialRelation,
			createPlaceTrainOnRouteRule());

	private Rule createPlaceTrainOnRouteRule() {
		var builder = Rule.builder("placeTrainOnRoute");
		var route = builder.parameter("route");
		var segment = builder.parameter("segment");
		var entrySemaphore = builder.parameter("entrySemaphore");
		var GO = builder.parameter("GO");
		var STOP = builder.parameter("STOP");
		return builder
				.clause((exitSemaphore, exitSegment, beforeExit) -> List.of(
						GO.isConstant(this.SIGNAL_GO),
						STOP.isConstant(this.SIGNAL_STOP),
						routeClass.call(route),
						trackElementClass.call(segment),
						semaphoreClass.call(entrySemaphore),
						active.call(route),
						entry.call(route, entrySemaphore),
						signal.call(entrySemaphore, GO),
						exit.call(route, exitSemaphore),
						semaphores.call(exitSegment, exitSemaphore),
						trackElementClass.call(beforeExit),
						connectsTo.call(segment, beforeExit),
						connectsTo.call(beforeExit, exitSegment)
				))
				.action((train) -> List.of(
						new CreateNewActionLiteral(train),
						PartialActionLiterals.modify(location, TRUE, train, segment),
						PartialActionLiterals.modify(signal, FALSE, entrySemaphore, GO),
						PartialActionLiterals.modify(signal, TRUE, entrySemaphore, STOP)
				))
				.build();
	}

	PartialRelation changeSwitchPreconditionPartialRelation = new PartialRelation("changeSwitch_precondition", 3);
	TransitionRule changeSwitch = new TransitionRule(changeSwitchPreconditionPartialRelation,
			Rule.of("changeSwitch", (builder, sw, currentPos, pos) -> builder
					.clause(
							switchClass.call(sw),
							positionEnum.call(currentPos),
							positionEnum.call(pos),
							not(activeRouteSwitch.call(Variable.of(), sw)),
							currentPosition.call(sw, currentPos),
							currentPos.notEquivalent(pos)
					)
					.action(
							PartialActionLiterals.modify(currentPosition, FALSE, sw, currentPos),
							PartialActionLiterals.modify(currentPosition, TRUE, sw, pos)
					)));

	PartialRelation moveTrainOnRoutePreconditionPartialRelation = new PartialRelation("moveTrainOnRoute_precondition"
			, 3);
	TransitionRule moveTrainOnRoute = new TransitionRule(moveTrainOnRoutePreconditionPartialRelation,
			Rule.of("moveTrainOnRoute", (builder, train, from, to) -> builder
					.clause(
							trainClass.call(train),
							trackElementClass.call(from),
							trackElementClass.call(to),
							location.call(train, from),
							connectsTo.call(from, to),
							not(activeRouteExit.call(Variable.of(), to))
					)
					.action(
							PartialActionLiterals.modify(location, FALSE, train, from),
							PartialActionLiterals.modify(location, TRUE, train, to)
					)));

	PartialRelation activateNextRoutePreconditionPartialRelation = new PartialRelation("activateNextRoute_precondition", 1);
	TransitionRule activateNextRoute = new TransitionRule(activateNextRoutePreconditionPartialRelation,
			Rule.of("activateNextRoute", (builder, newRoute) -> builder
					.clause((oldRoute, from, to, semaphore, GO) -> List.of(
							GO.isConstant(this.SIGNAL_GO),
							routeClass.call(oldRoute),
							active.call(oldRoute),
							not(active.call(newRoute)),
							connectsTo.call(from, to),
							location.call(Variable.of(), from),
							exit.call(oldRoute, semaphore),
							semaphores.call(to, semaphore),
							routeEntry.call(newRoute, to),
							signal.call(semaphore, GO)
					))
					.action(
							PartialActionLiterals.modify(active, TRUE, newRoute)
					)));

	PartialRelation moveTrainToNextRoutePreconditionPartialRelation;
	TransitionRule moveTrainToNextRoute;

	ModelSeed.Builder modelSeedBuilder;

	Criterion acceptanceCriterion = _ -> () -> false;

	public void init(int size, MeasurementScenario scenario, Abstraction abstraction, boolean visualize) {
		this.visualize = visualize;
		this.scenario = scenario;
		this.abstraction = abstraction;
		this.size = size;
		if (abstraction == Abstraction.CONCRETE) {
			setConcreteReasoning(true);
		}

		if (visualize) {
			visualizationOutputPath = "output_visualization/trainbenchmark_" + size + "_modelSeed";
		}

		var filenameScenario = scenario.toString().toLowerCase();
		filenameScenario = switch (filenameScenario) {
			case "query" -> "repair";
			case "simulate" -> "batch";
			default -> filenameScenario;
		};
		var filenameAbstraction = "-" + abstraction.getFileInfix();
		fileNamePrefix = fileNamePrefix + filenameScenario + filenameAbstraction + "-" + size + "-";
		System.out.println(fileNamePrefix);

		posLength = Query.of("posLength", (builder, segment) -> builder
				.clause(
						segmentClass.call(segment),
						partialCheck(AbstractDomainTerms.lessEq(
								IntIntervalDomain.INSTANCE,
								length.call(Concreteness.PARTIAL, segment),
								IntIntervalTerms.constant(IntInterval.ZERO)
						))
				));

		switchMonitored = Query.of("switchMonitored", (builder, sw) -> builder
				.clause(
						switchClass.call(sw),
						not(monitoredBy.call(sw, Variable.of()))
				));

		routeSensor = Query.of("routeSensor", (builder, route, sensor, swP, sw) -> builder
				.clause(
						routeClass.call(route),
						sensorClass.call(sensor),
						monitoredBy.call(sw, sensor),
						target.call(swP, sw),
						follows.call(route, swP),
						not(requires.call(route, sensor)
						)));

		switchSet = Query.of("switchSet", (builder, semaphore, route, swP, sw) -> builder
				.clause((GO, swCurrentPosition, swpPosition) -> List.of(
						switchClass.call(sw),
						positionEnum.call(swCurrentPosition),
						positionEnum.call(swpPosition),
						GO.isConstant(this.SIGNAL_GO),

						active.call(route),
						entry.call(route, semaphore),
						follows.call(route, swP),
						target.call(swP, sw),

						signal.call(semaphore, GO),
						position.call(swP, swpPosition),
						currentPosition.call(sw, swCurrentPosition),
						swCurrentPosition.notEquivalent(swpPosition)
				)));

		semaphoreNeighbor = Query.of("semaphoreNeighbor", (builder, route1, route2) -> builder
				.clause((semaphore, sensor1, sensor2, te1, te2) -> List.of(
						exit.call(route1, semaphore),
						requires.call(route1, sensor1),
						monitoredBy.call(te1, sensor1),
						connectsTo.call(te1, te2),
						monitoredBy.call(te2, sensor2),
						requires.call(route2, sensor2),
						not(entry.call(route2, semaphore)),
						route1.notEquivalent(route2)
				)));

		QueryBuilder queryBuilder = Query.builder("connectedSegments");
		NodeVariable parameterSensor = queryBuilder.parameter("sensor");
		NodeVariable parameterSegment1 = queryBuilder.parameter("segment1");
		NodeVariable parameterSegment2 = queryBuilder.parameter("segment2");
		NodeVariable parameterSegment3 = queryBuilder.parameter("segment3");
		NodeVariable parameterSegment4 = queryBuilder.parameter("segment4");
		NodeVariable parameterSegment5 = queryBuilder.parameter("segment5");
		NodeVariable parameterSegment6 = queryBuilder.parameter("segment6");
		queryBuilder.clause(
				segmentClass.call(parameterSegment1),
				segmentClass.call(parameterSegment2),
				segmentClass.call(parameterSegment3),
				segmentClass.call(parameterSegment4),
				segmentClass.call(parameterSegment5),
				segmentClass.call(parameterSegment6),
				connectsTo.call(parameterSegment1, parameterSegment2),
				connectsTo.call(parameterSegment2, parameterSegment3),
				connectsTo.call(parameterSegment3, parameterSegment4),
				connectsTo.call(parameterSegment4, parameterSegment5),
				connectsTo.call(parameterSegment5, parameterSegment6),
				monitoredBy.call(parameterSegment1, parameterSensor),
				monitoredBy.call(parameterSegment2, parameterSensor),
				monitoredBy.call(parameterSegment3, parameterSensor),
				monitoredBy.call(parameterSegment4, parameterSensor),
				monitoredBy.call(parameterSegment5, parameterSensor),
				monitoredBy.call(parameterSegment6, parameterSensor),
				parameterSegment1.notEquivalent(parameterSegment2),
				parameterSegment1.notEquivalent(parameterSegment3),
				parameterSegment1.notEquivalent(parameterSegment4),
				parameterSegment1.notEquivalent(parameterSegment5),
				parameterSegment1.notEquivalent(parameterSegment6),
				parameterSegment2.notEquivalent(parameterSegment3),
				parameterSegment2.notEquivalent(parameterSegment4),
				parameterSegment2.notEquivalent(parameterSegment5),
				parameterSegment2.notEquivalent(parameterSegment6),
				parameterSegment3.notEquivalent(parameterSegment4),
				parameterSegment3.notEquivalent(parameterSegment5),
				parameterSegment3.notEquivalent(parameterSegment6),
				parameterSegment4.notEquivalent(parameterSegment5),
				parameterSegment4.notEquivalent(parameterSegment6),
				parameterSegment5.notEquivalent(parameterSegment6)
		);
		connectedSegments = queryBuilder.build();



		QueryBuilder moveTrainToNextRoutePreconditionQueryBuilder = Query.builder("moveTrainToNextRoutePrecondition");
		moveTrainToNextRoutePreconditionQueryBuilder.clause(
				segmentClass.call(parameterSegment1),
				segmentClass.call(parameterSegment2),
				segmentClass.call(parameterSegment3)
		);


		moveTrainToNextRoutePreconditionPartialRelation = new PartialRelation("moveTrainToNextRoute_precondition", 8);

		RuleBuilder moveTrainToNextRouteRuleBuilder = Rule.builder("moveTrainToNextRoute");
		NodeVariable parameterTrain = moveTrainToNextRouteRuleBuilder.parameter("train");
		NodeVariable parameterFrom = moveTrainToNextRouteRuleBuilder.parameter("from");
		NodeVariable parameterTo = moveTrainToNextRouteRuleBuilder.parameter("to");
		NodeVariable parameterOldRoute = moveTrainToNextRouteRuleBuilder.parameter("oldRoute");
		NodeVariable parameterOldSemaphore = moveTrainToNextRouteRuleBuilder.parameter("oldSemaphore");
		NodeVariable parameterNewSemaphore = moveTrainToNextRouteRuleBuilder.parameter("newSemaphore");
		NodeVariable parameterGO = moveTrainToNextRouteRuleBuilder.parameter("GO");
		NodeVariable parameterSTOP = moveTrainToNextRouteRuleBuilder.parameter("STOP");

		moveTrainToNextRouteRuleBuilder
				.clause((newRoute, oldEntry) -> List.of(
						parameterGO.isConstant(this.SIGNAL_GO),
						parameterSTOP.isConstant(this.SIGNAL_STOP),
						trainClass.call(parameterTrain),
						trackElementClass.call(parameterFrom),
						trackElementClass.call(parameterTo),
						routeClass.call(parameterOldRoute),
						semaphoreClass.call(parameterOldSemaphore),
						semaphoreClass.call(parameterNewSemaphore),
						active.call(newRoute),
						connectsTo.call(parameterFrom, parameterTo),
						location.call(parameterTrain, parameterFrom),
						exit.call(parameterOldRoute, parameterNewSemaphore),
						semaphores.call(parameterTo, parameterNewSemaphore),
						routeEntry.call(newRoute, parameterTo),
						routeEntry.call(parameterOldRoute, oldEntry),
						semaphores.call(oldEntry, parameterOldSemaphore)
				))
				.action(
						PartialActionLiterals.modify(location, FALSE, parameterTrain, parameterFrom),
						PartialActionLiterals.modify(location, TRUE, parameterTrain, parameterTo),
						PartialActionLiterals.modify(active, FALSE, parameterOldRoute),
						PartialActionLiterals.modify(signal, FALSE, parameterOldSemaphore, parameterSTOP),
						PartialActionLiterals.modify(signal, TRUE, parameterOldSemaphore, parameterGO),
						PartialActionLiterals.modify(signal, FALSE, parameterNewSemaphore, parameterGO),
						PartialActionLiterals.modify(signal, TRUE, parameterNewSemaphore, parameterSTOP)
				);

		var moveTrainToNextRouteRule = moveTrainToNextRouteRuleBuilder.build();

		moveTrainToNextRoute = new TransitionRule(moveTrainToNextRoutePreconditionPartialRelation,
				moveTrainToNextRouteRule);

		classMaps.put(RegionClassName, regionClassSet);
		classMaps.put(SemaphoreClassName, semaphoreClassSet);
		classMaps.put(RouteClassName, routeClassSet);
		classMaps.put(SwitchPositionClassName, switchPositionClassSet);
		classMaps.put(SensorClassName, sensorClassSet);
		classMaps.put(SegmentClassName, segmentClassSet);
		classMaps.put(SwitchClassName, switchClassSet);
		classMaps.put(RailwayContainerClassName, railwayContainerClassSet);
		classMaps.put(TrackElementClassName, trackElementClassSet);
		classMaps.put(TrainClassName, trainClassSet);
		relationMaps.put(sensorsRelationName, sensorsMap);
		relationMaps.put(elementsRelationName, elementsMap);
		relationMaps.put(followsRelationName, followsMap);
		relationMaps.put(requiresRelationName, requiresMap);
		relationMaps.put(entryRelationName, entryMap);
		relationMaps.put(exitRelationName, exitMap);
		relationMaps.put(routeRelationName, routeMap);
		relationMaps.put(targetRelationName, targetMap);
		relationMaps.put(monitoredByRelationName, monitoredByMap);
		relationMaps.put(connectsToRelationName, connectsToMap);
		relationMaps.put(semaphoresRelationName, semaphoresMap);
		relationMaps.put(straightRelationName, straightMap);
		relationMaps.put(divergingRelationName, divergingMap);
		relationMaps.put(monitorsRelationName, monitorsMap);
		relationMaps.put(positionsRelationName, positionsMap);
		relationMaps.put(regionsRelationName, regionsMap);
		relationMaps.put(routesRelationName, routesMap);
		relationMaps.put(locationRelationName, locationMap);

		enumMaps.put(SignalEnumName, signalEnumMap);
		enumMaps.put(PositionEnumName, positionEnumMap);
		enumAttributeMaps.put(signalRelationName, signalMap);
		enumAttributeMaps.put(positionRelationName, positionMap);
		enumAttributeMaps.put(currentPositionRelationName, currentPositionMap);

		intAttributeMaps.put(lengthAttributeName, lengthMap);

		booleanAttributeMaps.put(activeAttributeName, activeMap);

		storeBuilder = storeBuilder
				.with(QueryInterpreterAdapter.builder())
				.with(PropagationAdapter.builder())
				.with(StateCoderAdapter.builder()
						.individuals(IntStream.range(0, firstFreeId).mapToObj(Tuple::of).toList())
						.stateCodeCalculatorFactory(PartialNeighborhoodCalculator.factory(Concreteness.PARTIAL, 7))
				)
				.with(ModificationAdapter.builder())
				.with(DesignSpaceExplorationAdapter.builder())
				.with(createReasoningBuilder())
				.with(new MultiObjectTranslator())
				.with(new MetamodelTranslator(metamodel))
				.with(new BasePredicateTranslator(active, List.of(routeClass), Set.of(), UNKNOWN,
						new ConcretizationSettings(true, true)))
		;
		var reasoningBuilder = storeBuilder.getAdapter(ReasoningBuilder.class);

		posLengthLifted = reasoningBuilder.lift(Modality.MUST, Concreteness.PARTIAL, posLength);
		switchMonitoredLifted = reasoningBuilder.lift(Modality.MUST, Concreteness.PARTIAL, switchMonitored);
		routeSensorLifted = reasoningBuilder.lift(Modality.MUST, Concreteness.PARTIAL, routeSensor);
		switchSetLifted = reasoningBuilder.lift(Modality.MUST, Concreteness.PARTIAL, switchSet);
		semaphoreNeighborLifted = reasoningBuilder.lift(Modality.MUST, Concreteness.PARTIAL, semaphoreNeighbor);
		connectedSegmentsLifted = reasoningBuilder.lift(Modality.MUST, Concreteness.PARTIAL, connectedSegments);

		queries.add(posLengthLifted);
		queries.add(switchMonitoredLifted);
		queries.add(routeSensorLifted);
		queries.add(switchSetLifted);
		queries.add(semaphoreNeighborLifted);
		queries.add(connectedSegmentsLifted);


		switch (scenario) {
		case QUERY -> {
			// no additional transitions or translators needed
			storeBuilder = storeBuilder
					.with(TransitionSystemAdapter.builder());
		}
		case SIMULATE -> {
			storeBuilder = storeBuilder
					.with(TransitionSystemAdapter.builder()
							.transition(activateRoute)
							.transition(placeTrainOnRoute)
							.transition(changeSwitch)
							.transition(moveTrainOnRoute)
							.transition(activateNextRoute)
							.transition(moveTrainToNextRoute)
							.transition(repairSwitchSet)
							.accept(_ -> () -> false) // full state space exploration
					)
					.with(new PredicateTranslator(
							activateRoutePreconditionPartialRelation,
							activateRoute.rule().getPrecondition(),
							List.of(routeClass), Set.of(), true, UNKNOWN))
					.with(new PredicateTranslator(
							placeTrainOnRoutePreconditionPartialRelation,
							placeTrainOnRoute.rule().getPrecondition(),
							List.of(routeClass, trackElementClass, semaphoreClass, signalEnum, signalEnum), Set.of(), true, UNKNOWN))
					.with(new PredicateTranslator(
							changeSwitchPreconditionPartialRelation,
							changeSwitch.rule().getPrecondition(),
							List.of(switchClass, positionEnum, positionEnum), Set.of(), true, UNKNOWN))
					.with(new PredicateTranslator(
							moveTrainOnRoutePreconditionPartialRelation,
							moveTrainOnRoute.rule().getPrecondition(),
							List.of(trainClass, trackElementClass, trackElementClass), Set.of(), true, UNKNOWN))
					.with(new PredicateTranslator(
							activateNextRoutePreconditionPartialRelation,
							activateNextRoute.rule().getPrecondition(),
							List.of(routeClass), Set.of(), true, UNKNOWN))
					.with(new PredicateTranslator(
							moveTrainToNextRoutePreconditionPartialRelation,
							moveTrainToNextRoute.rule().getPrecondition(),
							List.of(trainClass, trackElementClass, trackElementClass, routeClass, semaphoreClass,
									semaphoreClass, signalEnum, signalEnum), Set.of(), true, UNKNOWN))
					.with(new PredicateTranslator(
							repairSwitchSetPreconditionPartialRelation,
							repairSwitchSet.rule().getPrecondition(),
							List.of(switchClass, switchPositionClass, positionEnum, positionEnum), Set.of(), true, UNKNOWN));
			fireOneTransitionRules.add(activateRoute.rule().getName());
			fireOneTransitionRules.add(placeTrainOnRoute.rule().getName());
			fireOneTransitionRules.add(changeSwitch.rule().getName());
			fireOneTransitionRules.add(moveTrainOnRoute.rule().getName());
			fireOneTransitionRules.add(activateNextRoute.rule().getName());
			fireOneTransitionRules.add(moveTrainToNextRoute.rule().getName());
			fireOneTransitionRules.add(repairSwitchSet.rule().getName());
			symbolNamesToIgnoreForSize.add(activateRoutePreconditionPartialRelation.name());
			symbolNamesToIgnoreForSize.add(placeTrainOnRoutePreconditionPartialRelation.name());
			symbolNamesToIgnoreForSize.add(changeSwitchPreconditionPartialRelation.name());
			symbolNamesToIgnoreForSize.add(moveTrainOnRoutePreconditionPartialRelation.name());
			symbolNamesToIgnoreForSize.add(activateNextRoutePreconditionPartialRelation.name());
			symbolNamesToIgnoreForSize.add(moveTrainToNextRoutePreconditionPartialRelation.name());
			symbolNamesToIgnoreForSize.add(repairSwitchSetPreconditionPartialRelation.name());
		}
		case INJECT -> {
			storeBuilder = storeBuilder
					.with(TransitionSystemAdapter.builder()
							.transition(injectConnectedSegments)
							.transition(injectPosLength)
							.transition(injectRouteSensor)
							.transition(injectSemaphoreNeighbor)
							.transition(injectSwitchMonitored)
							.transition(injectSwitchSet)
							.accept(_ -> () -> false) // full state space exploration
					)
					.with(new PredicateTranslator(
							injectConnectedSegmentsPreconditionPartialRelation,
							injectConnectedSegments.rule().getPrecondition(),
							List.of(sensorClass, segmentClass, segmentClass, regionClass), Set.of(), true, UNKNOWN))
					.with(new PredicateTranslator(
							injectPosLengthPreconditionPartialRelation,
							injectPosLength.rule().getPrecondition(),
							List.of(segmentClass), Set.of(), true, UNKNOWN))
					.with(new PredicateTranslator(
							injectRouteSensorPreconditionPartialRelation,
							injectRouteSensor.rule().getPrecondition(),
							List.of(routeClass, sensorClass), Set.of(), true, UNKNOWN))
					.with(new PredicateTranslator(
							injectSemaphoreNeighborPreconditionPartialRelation,
							injectSemaphoreNeighbor.rule().getPrecondition(),
							List.of(semaphoreClass, routeClass), Set.of(), true, UNKNOWN))
					.with(new PredicateTranslator(
							injectSwitchMonitoredPreconditionPartialRelation,
							injectSwitchMonitored.rule().getPrecondition(),
							List.of(switchClass, sensorClass), Set.of(), true, UNKNOWN))
					.with(new PredicateTranslator(
							injectSwitchSetPreconditionPartialRelation,
							injectSwitchSet.rule().getPrecondition(),
							List.of(switchClass, positionEnum, positionEnum), Set.of(), true, UNKNOWN));
			fireOneTransitionRules.add(injectConnectedSegments.rule().getName());
			fireOneTransitionRules.add(injectPosLength.rule().getName());
			fireOneTransitionRules.add(injectRouteSensor.rule().getName());
			fireOneTransitionRules.add(injectSemaphoreNeighbor.rule().getName());
			fireOneTransitionRules.add(injectSwitchSet.rule().getName());
			fireAllTransitionRules.add(injectSwitchMonitored.rule().getName());
			symbolNamesToIgnoreForSize.add(injectConnectedSegmentsPreconditionPartialRelation.name());
			symbolNamesToIgnoreForSize.add(injectPosLengthPreconditionPartialRelation.name());
			symbolNamesToIgnoreForSize.add(injectRouteSensorPreconditionPartialRelation.name());
			symbolNamesToIgnoreForSize.add(injectSemaphoreNeighborPreconditionPartialRelation.name());
			symbolNamesToIgnoreForSize.add(injectSwitchMonitoredPreconditionPartialRelation.name());
			symbolNamesToIgnoreForSize.add(injectSwitchSetPreconditionPartialRelation.name());
		}
		case REPAIR -> {
			storeBuilder = storeBuilder
					.with(TransitionSystemAdapter.builder()
							.transition(repairConnectedSegments)
							.transition(repairPosLength)
							.transition(repairRouteSensor)
							.transition(repairSemaphoreNeighbor)
							.transition(repairSwitchMonitored)
							.transition(repairSwitchSet)
							.accept(_ -> () -> false) // full state space exploration
					)
					.with(new PredicateTranslator(
							repairConnectedSegmentsPreconditionPartialRelation,
							repairConnectedSegments.rule().getPrecondition(),
							List.of(segmentClass, segmentClass, segmentClass), Set.of(), true, UNKNOWN))
					.with(new PredicateTranslator(
							repairPosLengthPreconditionPartialRelation,
							repairPosLength.rule().getPrecondition(),
							List.of(segmentClass), Set.of(), true, UNKNOWN))
					.with(new PredicateTranslator(
							repairRouteSensorPreconditionPartialRelation,
							repairRouteSensor.rule().getPrecondition(),
							List.of(routeClass, sensorClass), Set.of(), true, UNKNOWN))
					.with(new PredicateTranslator(
							repairSemaphoreNeighborPreconditionPartialRelation,
							repairSemaphoreNeighbor.rule().getPrecondition(),
							List.of(semaphoreClass, routeClass), Set.of(), true, UNKNOWN))
					.with(new PredicateTranslator(
							repairSwitchMonitoredPreconditionPartialRelation,
							repairSwitchMonitored.rule().getPrecondition(),
							List.of(switchClass, regionClass), Set.of(), true, UNKNOWN))
					.with(new PredicateTranslator(
							repairSwitchSetPreconditionPartialRelation,
							repairSwitchSet.rule().getPrecondition(),
							List.of(switchClass, switchPositionClass, positionEnum, positionEnum), Set.of(), true, UNKNOWN));

			fireOneTransitionRules.add(repairConnectedSegments.rule().getName());
			fireOneTransitionRules.add(repairPosLength.rule().getName());
			fireOneTransitionRules.add(repairRouteSensor.rule().getName());
			fireOneTransitionRules.add(repairSemaphoreNeighbor.rule().getName());
			fireOneTransitionRules.add(repairSwitchMonitored.rule().getName());
			fireOneTransitionRules.add(repairSwitchSet.rule().getName());
			symbolNamesToIgnoreForSize.add(repairConnectedSegmentsPreconditionPartialRelation.name());
			symbolNamesToIgnoreForSize.add(repairPosLengthPreconditionPartialRelation.name());
			symbolNamesToIgnoreForSize.add(repairRouteSensorPreconditionPartialRelation.name());
			symbolNamesToIgnoreForSize.add(repairSemaphoreNeighborPreconditionPartialRelation.name());
			symbolNamesToIgnoreForSize.add(repairSwitchMonitoredPreconditionPartialRelation.name());
			symbolNamesToIgnoreForSize.add(repairSwitchSetPreconditionPartialRelation.name());
		}
		default -> throw new IllegalArgumentException("Invalid scenario for this measurement: " + scenario);
		}

		String pathToCsvFolder = getInputFolder("input/models/trainbenchmark");

		signalEnumMap.put("Signal::FAILURE", Tuple.of(SIGNAL_FAILURE));
		signalEnumMap.put("Signal::STOP", Tuple.of(SIGNAL_STOP));
		signalEnumMap.put("Signal::GO", Tuple.of(SIGNAL_GO));
		positionEnumMap.put("Position::FAILURE", Tuple.of(POSITION_FAILURE));
		positionEnumMap.put("Position::STRAIGHT", Tuple.of(POSITION_STRAIGHT));
		positionEnumMap.put("Position::DIVERGING", Tuple.of(POSITION_DIVERGING));
		railwayContainerClassSet.put(Tuple.of(firstFreeId), TRUE);

		for (var csvFile :
				Objects.requireNonNull(new File(pathToCsvFolder).listFiles((dir, name) -> name.startsWith(fileNamePrefix) &&
						name.endsWith(".csv") && classMaps.keySet().stream().anyMatch(name::contains)))) {
			String relationName = csvFile.getName().replace(fileNamePrefix, "").replace(".csv", "");
			System.out.println("Loading class: " + relationName);
			var inputMap = classMaps.get(relationName);
			try (java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader(csvFile))) {
				String line;
				while ((line = br.readLine()) != null) {
					String[] values = line.split(",");
					inputMap.put(Tuple.of(Integer.parseInt(values[0]) + firstFreeId),
							TruthValue.valueOf(values[1].toUpperCase()));
				}
			} catch (java.io.IOException e) {
				e.printStackTrace();
			}
		}
		for (var csvFile :
				Objects.requireNonNull(new File(pathToCsvFolder).listFiles((dir, name) -> name.startsWith(fileNamePrefix) &&
						name.endsWith(".csv") && relationMaps.keySet().stream().anyMatch(name::contains)))) {
			String relationName = csvFile.getName().replace(fileNamePrefix, "").replace(".csv", "");
			var inputMap = relationMaps.get(relationName);
			try (java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader(csvFile))) {
				String line;
				while ((line = br.readLine()) != null) {
					String[] values = line.split(",");
					inputMap.put(Tuple.of(Integer.parseInt(values[0]) + firstFreeId,
							Integer.parseInt(values[1]) + firstFreeId), TruthValue.valueOf(values[2].toUpperCase()));
				}
			} catch (java.io.IOException e) {
				e.printStackTrace();
			}
		}
		for (var csvFile :
				Objects.requireNonNull(new File(pathToCsvFolder).listFiles((dir, name) -> name.startsWith(fileNamePrefix) &&
						name.endsWith(".csv") && booleanAttributeMaps.keySet().stream().anyMatch(name::contains)))) {
			String relationName = csvFile.getName().replace(fileNamePrefix, "").replace(".csv", "");
			var inputMap = booleanAttributeMaps.get(relationName);
			try (java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader(csvFile))) {
				String line;
				while ((line = br.readLine()) != null) {
					String[] values = line.split(",");
					inputMap.put(Tuple.of(Integer.parseInt(values[0]) + firstFreeId), TruthValue.valueOf(values[1].toUpperCase()));
				}
			} catch (java.io.IOException e) {
				e.printStackTrace();
			}
		}
		for (var csvFile :
				Objects.requireNonNull(new File(pathToCsvFolder).listFiles((dir, name) -> name.startsWith(fileNamePrefix) &&
						name.endsWith(".csv") && intAttributeMaps.keySet().stream().anyMatch(name::contains)))) {
			String relationName = csvFile.getName().replace(fileNamePrefix, "").replace(".csv", "");
			var inputMap = intAttributeMaps.get(relationName);
			try (java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader(csvFile))) {
				String line;
				while ((line = br.readLine()) != null) {
					String[] values = line.split(",");
					inputMap.put(Tuple.of(Integer.parseInt(values[0]) + firstFreeId), IntInterval.of(Integer.parseInt(values[1])));
				}
			} catch (java.io.IOException e) {
				e.printStackTrace();
			}
		}
		for (var csvFile :
				Objects.requireNonNull(new File(pathToCsvFolder).listFiles((dir, name) -> name.startsWith(fileNamePrefix) &&
						name.endsWith(".csv") && enumAttributeMaps.keySet().stream().anyMatch(name::contains)))) {
			String relationName = csvFile.getName().replace(fileNamePrefix, "").replace(".csv", "");
			var inputMap = enumAttributeMaps.get(relationName);
			try (java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader(csvFile))) {
				String line;
				while ((line = br.readLine()) != null) {
					String[] values = line.split(",");
					var enumValue = signalEnumMap.get(values[1]);
					if (enumValue == null) {
						enumValue = positionEnumMap.get(values[1]);
					}
					if (enumValue == null) {
						throw new IllegalArgumentException("Invalid enum value: " + values[1]);
					}
					inputMap.put(Tuple.of(Integer.parseInt(values[0]) + firstFreeId, enumValue.get(0)), TruthValue.valueOf(values[2].toUpperCase()));
				}
			} catch (java.io.IOException e) {
				e.printStackTrace();
			}
		}

		// The only RailwayContainer is the one created above, so it contains every Region and Route. The input has
		// no 'regions' and 'routes' files, so add these containment links explicitly instead of relying on
		// propagation to infer them (which doesn't happen with concrete reasoning).
		var railwayContainer = firstFreeId;
		regionClassSet.forEach((tuple, value) -> {
			if (value.must()) {
				regionsMap.put(Tuple.of(railwayContainer, tuple.get(0)), TRUE);
			}
		});
		routeClassSet.forEach((tuple, value) -> {
			if (value.must()) {
				routesMap.put(Tuple.of(railwayContainer, tuple.get(0)), TRUE);
			}
		});

		if (scenario == MeasurementScenario.SIMULATE) {
			// The batch input has every route active. The simulation starts with no active route and activates
			// the routes it places trains on. Signals stay as loaded (GO).
			activeMap.clear();
			routeClassSet.forEach((tuple, value) -> activeMap.put(tuple, FALSE));
		}

////////////////////////////////////////////////////////////////////////////////////////////////////////////////////////

		var nodeCount = classMaps.values().stream().flatMap(map -> map.keySet().stream())
				.mapToInt(t -> t.get(0)).max().orElse(0) + 1;
		System.out.println(nodeCount + " nodes in the model seed");

		initStartTime = System.nanoTime();
		modelSeedBuilder = ModelSeed.builder(nodeCount)
				.seed(MultiObjectTranslator.COUNT_SYMBOL, builder -> builder
						.reducedValue(CardinalityIntervals.ONE)
				)
				.seed(ContainmentHierarchyTranslator.CONTAINED_SYMBOL, builder ->
						builder.reducedValue(UNKNOWN))
				.seed(ContainmentHierarchyTranslator.CONTAINER_SYMBOL, builder ->
						builder.reducedValue(UNKNOWN))
				.seed(ContainmentHierarchyTranslator.CONTAINS_SYMBOL, builder ->
						builder.reducedValue(UNKNOWN))
		;

		// The 'routes' and 'regions' edges are added to relationMaps above.
		for (var entry : classMaps.entrySet()) {
			String relationName = entry.getKey();
			Map<Tuple, TruthValue> valueMap = entry.getValue();
			var partialRelation = switch (relationName) {
				case RegionClassName -> regionClass;
				case SemaphoreClassName -> semaphoreClass;
				case RouteClassName -> routeClass;
				case SwitchPositionClassName -> switchPositionClass;
				case SensorClassName -> sensorClass;
				case SegmentClassName -> segmentClass;
				case SwitchClassName -> switchClass;
				case RailwayContainerClassName -> railwayContainerClass;
				case TrackElementClassName -> trackElementClass;
				case TrainClassName -> trainClass;
				default -> throw new IllegalArgumentException("Unknown relation name: " + relationName);
			};
			modelSeedBuilder.seed(partialRelation, builder -> {
				for (var valueEntry : valueMap.entrySet()) {
					builder.put(valueEntry.getKey(), valueEntry.getValue());
				}
				builder.reducedValue(UNKNOWN);
			});
		}


		for (var mapEntry : relationMaps.entrySet()) {
			String relationName = mapEntry.getKey();
			Map<Tuple, TruthValue> valueMap = mapEntry.getValue();
			var partialRelation = switch (relationName) {
				case monitorsRelationName -> monitors;
				case sensorsRelationName -> sensors;
				case elementsRelationName -> elements;
				case positionsRelationName -> positions;
				case followsRelationName -> follows;
				case semaphoresRelationName -> semaphores;
				case regionsRelationName -> regions;
				case routesRelationName -> routes;
				case routeRelationName -> route;
				default -> null;
			};
			if (partialRelation == null) {
				continue;
			}
			modelSeedBuilder.seed(partialRelation, builder -> {
				for (var valueEntry : valueMap.entrySet()) {
					builder.put(valueEntry.getKey(), valueEntry.getValue());
				}
				builder.reducedValue(UNKNOWN);
			});
		}


		for (var mapEntry : relationMaps.entrySet()) {
			String relationName = mapEntry.getKey();
			Map<Tuple, TruthValue> valueMap = mapEntry.getValue();
			var partialRelation = switch (relationName) {
				case requiresRelationName -> requires;
				case entryRelationName -> entry;
				case exitRelationName -> exit;
				case targetRelationName -> target;
				case monitoredByRelationName -> monitoredBy;
				case connectsToRelationName -> connectsTo;
				case straightRelationName -> straight;
				case divergingRelationName -> diverging;
				case locationRelationName -> location;
				default -> null;
			};
			if (partialRelation == null) {
				continue;
			}
			modelSeedBuilder.seed(partialRelation, builder -> {
				for (var valueEntry : valueMap.entrySet()) {
					builder.put(valueEntry.getKey(), valueEntry.getValue());
				}
				builder.reducedValue(FALSE);
			});
		}

		for (var entry : enumMaps.entrySet()) {
			String relationName = entry.getKey();
			Map<String, Tuple> tuples = entry.getValue();
			var partialRelation = switch (relationName) {
				case SignalEnumName -> signalEnum;
				case PositionEnumName -> positionEnum;
				default -> throw new IllegalArgumentException("Unknown relation name: " + relationName);
			};
			modelSeedBuilder.seed(partialRelation, builder -> {
				for (var tupleEntry : tuples.entrySet()) {
					builder.put(tupleEntry.getValue(), TRUE);
				}
				builder.reducedValue(UNKNOWN);
			});
		}

		for (var mapEntry : enumAttributeMaps.entrySet()) {
			String relationName = mapEntry.getKey();
			Map<Tuple, TruthValue> valueMap = mapEntry.getValue();
			var partialRelation = switch (relationName) {
				case signalRelationName -> signal;
				case positionRelationName -> position;
				case currentPositionRelationName -> currentPosition;
				default -> throw new IllegalArgumentException("Unknown relation name: " + relationName);
			};
			modelSeedBuilder.seed(partialRelation, builder -> {
				for (var valueEntry : valueMap.entrySet()) {
					builder.put(valueEntry.getKey(), valueEntry.getValue());
				}
				builder.reducedValue(FALSE);
			});
		}

		for (var mapEntry : booleanAttributeMaps.entrySet()) {
			String relationName = mapEntry.getKey();
			Map<Tuple, TruthValue> valueMap = mapEntry.getValue();
			if (!relationName.equals(activeAttributeName)) {
				throw new IllegalArgumentException("Unknown relation name: " + relationName);
			}
			var partialRelation = active;
			modelSeedBuilder.seed(partialRelation, builder -> {
				for (var valueEntry : valueMap.entrySet()) {
					builder.put(valueEntry.getKey(), valueEntry.getValue());
				}
				builder.reducedValue(UNKNOWN);
			});
		}

		for (var mapEntry : intAttributeMaps.entrySet()) {
			String relationName = mapEntry.getKey();
			Map<Tuple, IntInterval> valueMap = mapEntry.getValue();
			if (!relationName.equals(lengthAttributeName)) {
				throw new IllegalArgumentException("Unknown relation name: " + relationName);
			}
			var partialRelation = length;
			modelSeedBuilder.seed(partialRelation, builder -> {
				for (var valueEntry : valueMap.entrySet()) {
					builder.put(valueEntry.getKey(), valueEntry.getValue());
				}
				builder.reducedValue(IntInterval.UNKNOWN);
			});
		}

		switch (scenario) {
		case SIMULATE -> {
			modelSeedBuilder.seed(activateRoutePreconditionPartialRelation, builder -> builder.reducedValue(UNKNOWN));
			modelSeedBuilder.seed(placeTrainOnRoutePreconditionPartialRelation, builder -> builder.reducedValue(UNKNOWN));
			modelSeedBuilder.seed(changeSwitchPreconditionPartialRelation, builder -> builder.reducedValue(UNKNOWN));
			modelSeedBuilder.seed(moveTrainOnRoutePreconditionPartialRelation, builder -> builder.reducedValue(UNKNOWN));
			modelSeedBuilder.seed(activateNextRoutePreconditionPartialRelation, builder -> builder.reducedValue(UNKNOWN));
			modelSeedBuilder.seed(moveTrainToNextRoutePreconditionPartialRelation, builder -> builder.reducedValue(UNKNOWN));
			modelSeedBuilder.seed(repairSwitchSetPreconditionPartialRelation, builder -> builder.reducedValue(UNKNOWN));
		}
		case INJECT -> {
			modelSeedBuilder.seed(injectConnectedSegmentsPreconditionPartialRelation, builder -> builder.reducedValue(UNKNOWN));
			modelSeedBuilder.seed(injectPosLengthPreconditionPartialRelation, builder -> builder.reducedValue(UNKNOWN));
			modelSeedBuilder.seed(injectRouteSensorPreconditionPartialRelation, builder -> builder.reducedValue(UNKNOWN));
			modelSeedBuilder.seed(injectSemaphoreNeighborPreconditionPartialRelation, builder -> builder.reducedValue(UNKNOWN));
			modelSeedBuilder.seed(injectSwitchMonitoredPreconditionPartialRelation, builder -> builder.reducedValue(UNKNOWN));
			modelSeedBuilder.seed(injectSwitchSetPreconditionPartialRelation, builder -> builder.reducedValue(UNKNOWN));

		}
		case REPAIR -> {
			modelSeedBuilder.seed(repairConnectedSegmentsPreconditionPartialRelation, builder -> builder.reducedValue(UNKNOWN));
			modelSeedBuilder.seed(repairPosLengthPreconditionPartialRelation, builder -> builder.reducedValue(UNKNOWN));
			modelSeedBuilder.seed(repairRouteSensorPreconditionPartialRelation, builder -> builder.reducedValue(UNKNOWN));
			modelSeedBuilder.seed(repairSemaphoreNeighborPreconditionPartialRelation, builder -> builder.reducedValue(UNKNOWN));
			modelSeedBuilder.seed(repairSwitchMonitoredPreconditionPartialRelation, builder -> builder.reducedValue(UNKNOWN));
			modelSeedBuilder.seed(repairSwitchSetPreconditionPartialRelation, builder -> builder.reducedValue(UNKNOWN));
		}

		}

		this.modelSeed = this.modelSeedBuilder.build();
		super.init();
	}

	@Override
	protected boolean renderTransitionsToAlreadyVisitedStates() {
		return true;
	}

	public MeasurementResult runQueries(int steps) {
		var queryAdapter = model.getAdapter(ModelQueryAdapter.class);
		var resultSetPosLength = queryAdapter.getResultSet(posLengthLifted);
		var resultSetSwitchMonitored = queryAdapter.getResultSet(switchMonitoredLifted);
		var resultSetRouteSensor = queryAdapter.getResultSet(routeSensorLifted);
		var resultSetSwitchSet = queryAdapter.getResultSet(switchSetLifted);
		var resultSetSemaphoreNeighbor = queryAdapter.getResultSet(semaphoreNeighborLifted);
		var resultSetConnectedSegments = queryAdapter.getResultSet(connectedSegmentsLifted);
		System.out.println("Result set sizes:");
		System.out.println("posLength: " + resultSetPosLength.size());
		System.out.println("switchMonitored: " + resultSetSwitchMonitored.size());
		System.out.println("routeSensor: " + resultSetRouteSensor.size());
		System.out.println("switchSet: " + resultSetSwitchSet.size());
		System.out.println("semaphoreNeighbor: " + resultSetSemaphoreNeighbor.size());
		System.out.println("connectedSegments: " + resultSetConnectedSegments.size());
		var transformationIndex = 0;
		for (var transition : measuredTransitionRules.values()) {
			for (int i = 0; i < steps; i++) {
				List<Activation> activations = new ArrayList<>();
				var activationCursor = transition.transition().getAllActivationsAsResultSet().getAll();
				var tupleIndex = 0;
				while (activationCursor.move()) {
					var activation = new Activation(transition, activationCursor.getKey(), transformationIndex, tupleIndex);
					activations.add(activation);
					tupleIndex++;
				}
				if (activations.isEmpty()) {
					System.out.println("Transition " + transition + " has no " +
							"activations at step " + i);
					break;
				}
				var randomActivation = activations.get((random.nextInt(activations.size())));
				fireTransition(randomActivation);
			}
			transformationIndex++;
		}
		System.out.println("Result set sizes:");
		System.out.println("posLength: " + resultSetPosLength.size());
		System.out.println("switchMonitored: " + resultSetSwitchMonitored.size());
		System.out.println("routeSensor: " + resultSetRouteSensor.size());
		System.out.println("switchSet: " + resultSetSwitchSet.size());
		System.out.println("semaphoreNeighbor: " + resultSetSemaphoreNeighbor.size());
		System.out.println("connectedSegments: " + resultSetConnectedSegments.size());
		return MeasurementResult.MAX_STEPS_REACHED;
	}

	@Override
	public void transformAndRecheck(int steps) {
		if (Objects.requireNonNull(scenario) == MeasurementScenario.SIMULATE) {
			simulate(steps);
		} else {
			super.transformAndRecheck(steps);
		}
	}

	/**
	 * Generator for the choices that exist only in abstract models (which placement, move or tuple to take when an
	 * uncertain value gives more than one), so that they don't shift the sequence of {@link #random}. Concrete and
	 * abstract runs at the same size therefore play the same scenario.
	 */
	private final Random abstractRandom = new Random(2);

	private static final int MAX_MOVES_PER_STEP = 10;

	/**
	 * The route structure of the loaded model, read from the model seed. None of it is made uncertain by the
	 * abstraction, except {@code connectsTo}, which keeps its uncertain candidates here.
	 */
	private record RouteTopology(List<Integer> routes, Map<Integer, Integer> next, Map<Integer, Integer> entrySemaphore,
								 Map<Integer, Integer> exitSemaphore, Map<Integer, Integer> exitSegment,
								 Map<Integer, List<Integer>> switchPositions, Map<Integer, Integer> switchOf,
								 Map<Integer, Integer> requiredPosition, Map<Integer, List<Integer>> successors,
								 Map<Integer, List<Integer>> predecessors) {
	}

	private RouteTopology readRouteTopology() {
		var routes = routeClassSet.entrySet().stream()
				.filter(entry -> entry.getValue().must())
				.map(entry -> entry.getKey().get(0))
				.sorted()
				.toList();
		var entrySemaphore = certainFunction(entryMap);
		var exitSemaphore = certainFunction(exitMap);
		var segmentOfSemaphore = new HashMap<Integer, Integer>();
		semaphoresMap.forEach((tuple, value) -> {
			if (value.must()) {
				segmentOfSemaphore.put(tuple.get(1), tuple.get(0));
			}
		});
		var routeOfEntrySemaphore = new HashMap<Integer, Integer>();
		entrySemaphore.forEach((route, semaphore) -> routeOfEntrySemaphore.put(semaphore, route));
		var next = new HashMap<Integer, Integer>();
		var exitSegment = new HashMap<Integer, Integer>();
		for (var route : routes) {
			var semaphore = exitSemaphore.get(route);
			var nextRoute = routeOfEntrySemaphore.get(semaphore);
			var segment = segmentOfSemaphore.get(semaphore);
			if (nextRoute == null || segment == null) {
				throw new IllegalStateException("Route " + route + " has no next route or exit segment");
			}
			next.put(route, nextRoute);
			exitSegment.put(route, segment);
		}
		var switchPositions = new HashMap<Integer, List<Integer>>();
		followsMap.forEach((tuple, value) -> {
			if (value.must()) {
				switchPositions.computeIfAbsent(tuple.get(0), _ -> new ArrayList<>()).add(tuple.get(1));
			}
		});
		switchPositions.values().forEach(Collections::sort);
		var switchOf = certainFunction(targetMap);
		var requiredPosition = new HashMap<Integer, Integer>();
		positionMap.forEach((tuple, value) -> {
			if (value.must()) {
				requiredPosition.put(tuple.get(0), tuple.get(1));
			}
		});
		var successors = new HashMap<Integer, List<Integer>>();
		var predecessors = new HashMap<Integer, List<Integer>>();
		connectsToMap.forEach((tuple, value) -> {
			if (value.may()) {
				successors.computeIfAbsent(tuple.get(0), _ -> new ArrayList<>()).add(tuple.get(1));
				predecessors.computeIfAbsent(tuple.get(1), _ -> new ArrayList<>()).add(tuple.get(0));
			}
		});
		successors.values().forEach(Collections::sort);
		predecessors.values().forEach(Collections::sort);
		return new RouteTopology(routes, next, entrySemaphore, exitSemaphore, exitSegment, switchPositions, switchOf,
				requiredPosition, successors, predecessors);
	}

	private static Map<Integer, Integer> certainFunction(Map<Tuple, TruthValue> relation) {
		var function = new HashMap<Integer, Integer>();
		relation.forEach((tuple, value) -> {
			if (value.must() && function.put(tuple.get(0), tuple.get(1)) != null) {
				throw new IllegalStateException("More than one certain value for " + tuple.get(0));
			}
		});
		return function;
	}

	private static final class SimulatedTrain {
		final int route;
		final int id;
		int location;
		boolean crossed;

		SimulatedTrain(int route, int id, int location) {
			this.route = route;
			this.id = id;
			this.location = location;
		}
	}

	private boolean hasActivation(String ruleName, Tuple tuple) {
		return Boolean.TRUE.equals(measuredTransitionRules.get(ruleName).getAllActivations().get(tuple));
	}

	private List<Tuple> currentActivations(String ruleName, List<Tuple> candidates) {
		var activations = new ArrayList<Tuple>();
		for (var candidate : candidates) {
			if (hasActivation(ruleName, candidate)) {
				activations.add(candidate);
			}
		}
		return activations;
	}

	private Tuple pickActivation(String ruleName, List<Tuple> activations, String what) {
		if (activations.isEmpty()) {
			throw new IllegalStateException("No " + ruleName + " activation for " + what);
		}
		if (activations.size() == 1) {
			return activations.getFirst();
		}
		return activations.get(abstractRandom.nextInt(activations.size()));
	}

	private void fireSimulationStep(String ruleName, Tuple tuple) {
		fireAndRecord(new Activation(measuredTransitionRules.get(ruleName), tuple, 0, 0));
	}

	private int findNewTrain(Set<Integer> knownTrains, int segment) {
		var cursor = model.getAdapter(ReasoningAdapter.class)
				.getPartialInterpretation(Concreteness.PARTIAL, location)
				.getAll();
		while (cursor.move()) {
			var tuple = cursor.getKey();
			if (tuple.get(1) == segment && cursor.getValue().must() && !knownTrains.contains(tuple.get(0))) {
				return tuple.get(0);
			}
		}
		throw new IllegalStateException("The train placed on segment " + segment + " was not found");
	}

	/**
	 * The SIMULATE scenario: trains on random routes, and in every step one ready train
	 * crosses into the next route.
	 * <ul>
	 *     <li>Setup: for each of {@code min(steps, routes - 1)} randomly drawn routes, {@code activateRoute} and
	 *     {@code placeTrainOnRoute} (2 elements before the exit).</li>
	 *     <li>Step: a random train whose next route is free runs up to the signal ({@code moveTrainOnRoute} until
	 *     it can't move), a random switch of the next route is thrown ({@code changeSwitch}), the next route is set
	 *     ({@code activateNextRoute}), the interlocking repairs every switch of it that may be out of place
	 *     ({@code repairSwitchSet}), and the train enters the next route ({@code moveTrainToNextRoute}).</li>
	 * </ul>
	 * Every firing goes through {@link #fireAndRecord}, so a failed firing or an excluded state aborts the run. A
	 * missing expected activation aborts it too.
	 */
	private void simulate(int steps) {
		var topology = readRouteTopology();
		var capacity = topology.routes().size() - 1;
		actualSteps = Math.min(steps, capacity);
		if (actualSteps < steps) {
			System.out.println("Warning: " + steps + " steps requested, but the model has room for " + capacity +
					"; simulating " + actualSteps + " steps");
		}
		var positions = List.of(POSITION_FAILURE, POSITION_STRAIGHT, POSITION_DIVERGING);
		var firings = new TreeMap<String, Integer>();
		int extraMoves = 0;
		int uncertainRepairs = 0;

		// Setup
		var drawnRoutes = new ArrayList<>(topology.routes());
		Collections.shuffle(drawnRoutes, random);
		drawnRoutes.subList(actualSteps, drawnRoutes.size()).clear();
		var trains = new ArrayList<SimulatedTrain>();
		var trainIds = new HashSet<Integer>();
		var occupiedRoutes = new HashSet<Integer>();
		for (int index = 0; index < drawnRoutes.size(); index++) {
			int route = drawnRoutes.get(index);
			firingContext = MeasuredTransitionRule.FiringContext.setup(index);
			var activateRoute = Tuple.of(route);
			pickActivation("activateRoute", currentActivations("activateRoute", List.of(activateRoute)),
					"route " + route);
			fireSimulationStep("activateRoute", activateRoute);

			var entrySemaphore = topology.entrySemaphore().get(route);
			var placements = new ArrayList<Tuple>();
			for (int beforeExit : topology.predecessors().getOrDefault(topology.exitSegment().get(route), List.of())) {
				for (int segment : topology.predecessors().getOrDefault(beforeExit, List.of())) {
					var placement = Tuple.of(route, segment, entrySemaphore, SIGNAL_GO, SIGNAL_STOP);
					if (!placements.contains(placement)) {
						placements.add(placement);
					}
				}
			}
			var placement = pickActivation("placeTrainOnRoute", currentActivations("placeTrainOnRoute",
					placements), "route " + route);
			fireSimulationStep("placeTrainOnRoute", placement);
			int segment = placement.get(1);
			var train = new SimulatedTrain(route, findNewTrain(trainIds, segment), segment);
			trains.add(train);
			trainIds.add(train.id);
			occupiedRoutes.add(route);
		}
		firings.put("activateRoute", actualSteps);
		firings.put("placeTrainOnRoute", actualSteps);

		// Steps
		for (int step = 0; step < actualSteps; step++) {
			var stepContext = MeasuredTransitionRule.FiringContext.step(step);
			firingContext = stepContext;
			var readyTrains = new ArrayList<SimulatedTrain>();
			for (var train : trains) {
				if (!train.crossed && !occupiedRoutes.contains(topology.next().get(train.route))) {
					readyTrains.add(train);
				}
			}
			if (readyTrains.isEmpty()) {
				throw new IllegalStateException("No ready train in step " + step);
			}
			var train = readyTrains.get(random.nextInt(readyTrains.size()));
			int route = train.route;
			int nextRoute = topology.next().get(route);

			// 1. Run up to the signal.
			int moves = 0;
			var path = new ArrayList<>(List.of(train.location));
			while (true) {
				var moveCandidates = new ArrayList<Tuple>();
				for (int to : topology.successors().getOrDefault(train.location, List.of())) {
					moveCandidates.add(Tuple.of(train.id, train.location, to));
				}
				var moveActivations = currentActivations("moveTrainOnRoute", moveCandidates);
				if (moveActivations.isEmpty()) {
					break;
				}
				// Each uncertain shortcut on the way to the exit can add one move. The bound
				// only guards against a train that runs on past its exit.
				if (moves >= MAX_MOVES_PER_STEP) {
					throw new IllegalStateException("Train " + train.id + " keeps moving on route " + route + ": path " +
							path + ", next moves " + moveActivations + ", exit segment " +
							topology.exitSegment().get(route));
				}
				var move = pickActivation("moveTrainOnRoute", moveActivations, "train " + train.id);
				fireSimulationStep("moveTrainOnRoute", move);
				train.location = move.get(2);
				path.add(train.location);
				moves++;
			}
			if (moves == 0) {
				throw new IllegalStateException("No moveTrainOnRoute activation for train " + train.id);
			}
			extraMoves += moves - 1;
			firings.merge("moveTrainOnRoute", moves, Integer::sum);

			// 2. Throw a random switch of the next route to a random other position.
			var nextSwitchPositions = topology.switchPositions().getOrDefault(nextRoute, List.of());
			if (nextSwitchPositions.isEmpty()) {
				throw new IllegalStateException("Route " + nextRoute + " has no switch");
			}
			int thrownSwitchPosition = nextSwitchPositions.get(random.nextInt(nextSwitchPositions.size()));
			int thrownSwitch = topology.switchOf().get(thrownSwitchPosition);
			int required = topology.requiredPosition().get(thrownSwitchPosition);
			var otherPositions = positions.stream().filter(position -> position != required).toList();
			int thrownTo = otherPositions.get(random.nextInt(otherPositions.size()));
			var changeCandidates = positions.stream()
					.filter(position -> position != thrownTo)
					.map(position -> (Tuple) Tuple.of(thrownSwitch, position, thrownTo))
					.toList();
			fireSimulationStep("changeSwitch", pickActivation("changeSwitch",
					currentActivations("changeSwitch", changeCandidates), "switch " + thrownSwitch));
			firings.merge("changeSwitch", 1, Integer::sum);

			// 3. Set the next route.
			var activateNextRoute = Tuple.of(nextRoute);
			pickActivation("activateNextRoute", currentActivations("activateNextRoute", List.of(activateNextRoute)),
					"route " + nextRoute);
			fireSimulationStep("activateNextRoute", activateNextRoute);
			firings.merge("activateNextRoute", 1, Integer::sum);

			// 4. Repair every switch of the next route that may be out of place.
			var thrownRepaired = false;
			for (int switchPosition : nextSwitchPositions) {
				int sw = topology.switchOf().get(switchPosition);
				int requiredPosition = topology.requiredPosition().get(switchPosition);
				for (int current : positions) {
					if (current == requiredPosition) {
						continue;
					}
					var repair = Tuple.of(sw, switchPosition, current, requiredPosition);
					if (hasActivation("repairSwitchSet", repair)) {
						firingContext = stepContext.withTag(sw == thrownSwitch ? "thrown" : "uncertain");
						fireSimulationStep("repairSwitchSet", repair);
						firingContext = stepContext;
						firings.merge("repairSwitchSet", 1, Integer::sum);
						if (sw == thrownSwitch) {
							thrownRepaired = true;
						} else {
							uncertainRepairs++;
						}
					}
				}
			}
			if (!thrownRepaired) {
				throw new IllegalStateException("The thrown switch " + thrownSwitch + " was not repaired");
			}

			// 5. Enter the next route.
			var crossing = Tuple.of(train.id, train.location, topology.exitSegment().get(route), route,
					topology.entrySemaphore().get(route), topology.exitSemaphore().get(route), SIGNAL_GO,
					SIGNAL_STOP);
			pickActivation("moveTrainToNextRoute", currentActivations("moveTrainToNextRoute", List.of(crossing)),
					"train " + train.id);
			fireSimulationStep("moveTrainToNextRoute", crossing);
			firings.merge("moveTrainToNextRoute", 1, Integer::sum);
			train.location = crossing.get(2);
			train.crossed = true;
			occupiedRoutes.remove(route);
			occupiedRoutes.add(nextRoute);
		}

		System.out.println("Simulated " + actualSteps + " steps: " + firings + ", extra moves: " + extraMoves +
				", repairs of uncertain switches: " + uncertainRepairs);
	}

	public int countTuples() {
		var reasoningAdapter = model.getAdapter(ReasoningAdapter.class);
		var totalTuples = 0;
		for (var symbol : List.of(active, connectsTo, currentPosition, elements, entry, exit, follows, length, monitoredBy,
				position, regionClass, requires, routeClass, segmentClass, semaphoreClass, semaphores,
				sensorClass, sensors, signal,switchClass, switchPositionClass, target)) {
			var typedPartialSymbol = (PartialSymbol<?, ?>) symbol;
			var resultSet = reasoningAdapter.getPartialInterpretation(Concreteness.PARTIAL, typedPartialSymbol);
			while (resultSet.getAll().move()) {
				totalTuples++;
			}
		}
		return totalTuples;
	}
}

