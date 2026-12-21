package tools.refinery.measurement;

import tools.refinery.logic.AbstractValue;
import tools.refinery.logic.term.cardinalityinterval.CardinalityIntervals;
import tools.refinery.logic.term.intinterval.IntInterval;
import tools.refinery.logic.term.truthvalue.TruthValue;
import tools.refinery.store.dse.modification.ModificationAdapter;
import tools.refinery.store.dse.propagation.PropagationAdapter;
import tools.refinery.store.dse.propagation.PropagationRejectedResult;
import tools.refinery.store.dse.propagation.PropagationResult;
import tools.refinery.store.dse.transition.DesignSpaceExplorationAdapter;
import tools.refinery.store.map.Version;
import tools.refinery.store.model.Model;
import tools.refinery.store.model.ModelStore;
import tools.refinery.store.model.ModelStoreBuilder;
import tools.refinery.store.query.ModelQueryAdapter;
import tools.refinery.store.query.interpreter.QueryInterpreterAdapter;
import tools.refinery.store.reasoning.ReasoningAdapter;
import tools.refinery.store.reasoning.ReasoningBuilder;
import tools.refinery.store.reasoning.ReasoningMode;
import tools.refinery.store.reasoning.ReasoningStoreAdapter;
import tools.refinery.store.reasoning.interpretation.PartialNeighborhoodCalculator;
import tools.refinery.store.reasoning.literal.Concreteness;
import tools.refinery.store.reasoning.representation.AnyPartialSymbol;
import tools.refinery.store.reasoning.representation.PartialRelation;
import tools.refinery.store.reasoning.representation.PartialSymbol;
import tools.refinery.store.reasoning.seed.ModelSeed;
import tools.refinery.store.reasoning.translator.containment.ContainmentHierarchyTranslator;
import tools.refinery.store.reasoning.translator.metamodel.Metamodel;
import tools.refinery.store.reasoning.translator.metamodel.MetamodelTranslator;
import tools.refinery.store.reasoning.translator.multiobject.MultiObjectTranslator;
import tools.refinery.store.reasoning.translator.predicate.PredicateTranslator;
import tools.refinery.store.representation.Symbol;
import tools.refinery.store.statecoding.StateCoderAdapter;
import tools.refinery.store.transition.system.TransitionSystemAdapter;
import tools.refinery.store.transition.system.statespace.TransitionRule;
import tools.refinery.store.dse.transition.statespace.StateSpaceStore;
import tools.refinery.store.tuple.Tuple;
import tools.refinery.visualization.ModelVisualizerAdapter;
import tools.refinery.visualization.internal.FileFormat;

import java.io.*;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.stream.IntStream;

/**
 * Common base class of the measurements of the domains: loads the input model, builds the model store with the
 * rules of the scenario, fires and times the rules, and records their statistics. The domains provide the metamodel,
 * the rules and the seeding of their relations.
 */
public abstract class MeasurementBase implements MeasurementCase {
    protected boolean visualize = false;
	protected MeasurementScenario scenario;
	protected Abstraction abstraction;
	protected int size;

	protected Map<String, MeasuredTransitionRule> measuredTransitionRules = new LinkedHashMap<>();

	protected List<MeasuredTransitionRule.TransitionStats> transitionStats = new ArrayList<>();
	protected long initStartTime;
	protected long initTime;
	protected long loadTime;
	protected long heapUsedAfterLoad;

	protected Set<String> symbolNamesToIgnoreForSize = new HashSet<>();

	protected MeasuredTransitionRule.FiringContext firingContext = MeasuredTransitionRule.FiringContext.NONE;

	protected int actualSteps = -1;

	private int trackedModelSize = -1;
	private Version modelSizeVersion;

    protected ModelStore store;
    protected ModelQueryAdapter queryEngine;
    protected PropagationAdapter propagationAdapter;
    protected DesignSpaceExplorationAdapter dseAdapter;
    protected TransitionSystemAdapter tsAdapter;
	protected ModelSeed modelSeed;
    protected Model model;
    protected long randomSeed = 1;
    protected Random random;
    protected Version currentVersion;
    protected ModelVisualizerAdapter modelVisualizerAdapter;
    protected StateSpaceStore stateSpaceStore;
    protected StateCoderAdapter stateCoderAdapter;
	protected ModelStoreBuilder storeBuilder = ModelStore.builder();
	protected String visualizationOutputPath = "output";
	protected ReasoningMode reasoningMode = ReasoningMode.FULL;


	public void setReasoningMode(ReasoningMode reasoningMode) {
		if (reasoningMode == ReasoningMode.CONCRETE && abstraction != null && !abstraction.isConcrete()) {
			throw new IllegalArgumentException("Concrete reasoning needs the concrete abstraction, but got " +
					abstraction.name().toLowerCase());
		}
		this.reasoningMode = reasoningMode;
	}

	public void setRandomSeed(long randomSeed) {
		this.randomSeed = randomSeed;
	}

	protected String inputFolder;

	public void setInputFolder(String inputFolder) {
		this.inputFolder = inputFolder;
	}

	protected String getInputFolder(String defaultFolder) {
		return inputFolder == null ? defaultFolder : inputFolder;
	}

	protected ReasoningBuilder createReasoningBuilder() {
		return ReasoningAdapter.builder(reasoningMode);
	}

	protected String fileNamePrefix;

	protected final Map<String, Map<Tuple, TruthValue>> classMaps = new HashMap<>();

	protected final Map<String, Map<Tuple, TruthValue>> relationMaps = new HashMap<>();

	protected final Map<String, Map<Tuple, TruthValue>> enumAttributeMaps = new HashMap<>();

	protected final Map<String, Map<Tuple, TruthValue>> booleanAttributeMaps = new HashMap<>();

	protected final Map<String, Map<Tuple, IntInterval>> intAttributeMaps = new HashMap<>();

	private final Map<PartialRelation, List<Integer>> enumLiterals = new LinkedHashMap<>();

	private final Map<String, Integer> enumLiteralsByName = new HashMap<>();

	private final Map<String, ScenarioRule> scenarioRules = new LinkedHashMap<>();


	protected record ScenarioRule(TransitionRule transition, TransitionType type,
								  List<PartialRelation> parameterTypes) {
		public static ScenarioRule fireOne(TransitionRule transition, PartialRelation... parameterTypes) {
			return new ScenarioRule(transition, TransitionType.FIRE_ONE, List.of(parameterTypes));
		}

		public static ScenarioRule fireAll(TransitionRule transition, PartialRelation... parameterTypes) {
			return new ScenarioRule(transition, TransitionType.FIRE_ALL, List.of(parameterTypes));
		}
	}

	protected abstract String getModelFilePrefix();

	protected abstract String getDefaultInputFolder();

	protected abstract String getVisualizationOutputPath();

	protected abstract Metamodel getMetamodel();

	protected abstract void configureDomain();

	protected abstract List<ScenarioRule> getScenarioRules(MeasurementScenario scenario);

	protected abstract void seedModel(ModelSeed.Builder seedBuilder);

	protected int enumLiteral(PartialRelation enumType, String name) {
		var node = enumLiteralsByName.size();
		var qualifiedName = enumType.name() + "::" + name;
		if (enumLiteralsByName.putIfAbsent(qualifiedName, node) != null) {
			throw new IllegalArgumentException("Duplicate enum literal: " + qualifiedName);
		}
		enumLiterals.computeIfAbsent(enumType, _ -> new ArrayList<>()).add(node);
		return node;
	}

	protected final int getIndividualCount() {
		return enumLiteralsByName.size();
	}

	protected Map<Tuple, TruthValue> getExistsSeed() {
		return Map.of();
	}

	protected void loadInput(String folder) {
		loadCsvFiles(folder, classMaps, "class",
				(map, row) -> map.put(Tuple.of(nodeId(row[0])), truthValue(row[1])));
		loadCsvFiles(folder, relationMaps, "relation",
				(map, row) -> map.put(Tuple.of(nodeId(row[0]), nodeId(row[1])), truthValue(row[2])));
		loadCsvFiles(folder, booleanAttributeMaps, "attribute",
				(map, row) -> map.put(Tuple.of(nodeId(row[0])), truthValue(row[1])));
		loadCsvFiles(folder, intAttributeMaps, "attribute",
				(map, row) -> map.put(Tuple.of(nodeId(row[0])), IntInterval.of(Integer.parseInt(row[1]))));
		loadCsvFiles(folder, enumAttributeMaps, "attribute", (map, row) -> {
			var literal = enumLiteralsByName.get(row[1]);
			if (literal == null) {
				throw new IllegalArgumentException("Invalid enum value: " + row[1]);
			}
			map.put(Tuple.of(nodeId(row[0]), literal), truthValue(row[2]));
		});
	}

	@Override
	public void init(int size, MeasurementScenario scenario, Abstraction abstraction, ReasoningMode reasoningMode,
					 boolean visualize) {
		this.visualize = visualize;
		this.random = new Random(new SplittableRandom(randomSeed).nextLong());
		this.scenario = scenario;
		this.abstraction = abstraction;
		this.size = size;
		setReasoningMode(reasoningMode);
		if (visualize) {
			visualizationOutputPath = getVisualizationOutputPath();
		}
		var fileScenario = scenario == MeasurementScenario.SIMULATE ? "batch" : scenario.name().toLowerCase();
		fileNamePrefix = getModelFilePrefix() + "-" + fileScenario + "-" + abstraction.getFileInfix() + "-" + size +
				"-";
		System.out.println(fileNamePrefix);

		storeBuilder = storeBuilder
				.with(QueryInterpreterAdapter.builder())
				.with(PropagationAdapter.builder())
				.with(StateCoderAdapter.builder()
						.individuals(IntStream.range(0, getIndividualCount()).mapToObj(Tuple::of).toList())
						.stateCodeCalculatorFactory(PartialNeighborhoodCalculator.factory(Concreteness.PARTIAL, 7)))
				.with(ModificationAdapter.builder())
				.with(DesignSpaceExplorationAdapter.builder())
				.with(createReasoningBuilder())
				.with(new MultiObjectTranslator())
				.with(new MetamodelTranslator(getMetamodel()));
		configureDomain();
		registerRules(getScenarioRules(scenario));

		var loadStartTime = System.nanoTime();
		loadInput(getInputFolder(getDefaultInputFolder()));
		loadTime = System.nanoTime() - loadStartTime;
		var nodeCount = classMaps.values().stream()
				.flatMap(map -> map.keySet().stream())
				.mapToInt(tuple -> tuple.get(0))
				.max().orElse(0) + 1;
		System.out.println(nodeCount + " nodes in the model seed");

		heapUsedAfterLoad = HeapUsage.afterGc();
		initStartTime = System.nanoTime();
		var seedBuilder = ModelSeed.builder(nodeCount)
				.seed(MultiObjectTranslator.COUNT_SYMBOL, builder -> {
					getExistsSeed().forEach((tuple, value) -> builder.put(tuple, switch (value) {
						case TRUE -> CardinalityIntervals.ONE;
						case FALSE -> CardinalityIntervals.NONE;
						case UNKNOWN -> CardinalityIntervals.LONE;
						case ERROR -> CardinalityIntervals.ERROR;
					}));
					builder.reducedValue(CardinalityIntervals.ONE);
				})
				.seed(ContainmentHierarchyTranslator.CONTAINED_SYMBOL, builder -> builder.reducedValue(TruthValue.UNKNOWN))
				.seed(ContainmentHierarchyTranslator.CONTAINER_SYMBOL, builder -> builder.reducedValue(TruthValue.UNKNOWN))
				.seed(ContainmentHierarchyTranslator.CONTAINS_SYMBOL, builder -> builder.reducedValue(TruthValue.UNKNOWN));
		enumLiterals.forEach((enumType, literals) -> seedBuilder.seed(enumType, builder -> {
			literals.forEach(literal -> builder.put(Tuple.of(literal), TruthValue.TRUE));
			builder.reducedValue(TruthValue.UNKNOWN);
		}));
		seedModel(seedBuilder);
		for (var rule : scenarioRules.values()) {
			seedBuilder.seed(rule.transition().preconditionRelation(),
					builder -> builder.reducedValue(TruthValue.UNKNOWN));
		}
		modelSeed = seedBuilder.build();
		buildModel();
	}

	private void registerRules(List<ScenarioRule> rules) {
		var transitionSystemBuilder = TransitionSystemAdapter.builder();
		for (var rule : rules) {
			transitionSystemBuilder.transition(rule.transition());
		}
		transitionSystemBuilder.accept(_ -> () -> false); // full state space exploration
		storeBuilder = storeBuilder.with(transitionSystemBuilder);
		for (var rule : rules) {
			var transition = rule.transition();
			storeBuilder = storeBuilder.with(new PredicateTranslator(transition.preconditionRelation(),
					transition.rule().getPrecondition(), rule.parameterTypes(), Set.of(), true, TruthValue.UNKNOWN));
			var name = transition.rule().getName();
			if (scenarioRules.put(name, rule) != null) {
				throw new IllegalArgumentException("Duplicate rule name: " + name);
			}
			symbolNamesToIgnoreForSize.add(transition.preconditionRelation().name());
		}
	}

	protected static <V> Map<Tuple, V> inputMap(Map<String, Map<Tuple, V>> maps, AnyPartialSymbol symbol) {
		return maps.computeIfAbsent(symbol.name(), _ -> new HashMap<>());
	}

	protected int nodeId(String inputId) {
		return Integer.parseInt(inputId) + getIndividualCount();
	}

	protected static TruthValue truthValue(String inputValue) {
		return TruthValue.valueOf(inputValue.toUpperCase());
	}

	protected static void readCsv(File file, Consumer<String[]> rowReader) {
		try (var reader = new BufferedReader(new FileReader(file))) {
			String line;
			while ((line = reader.readLine()) != null) {
				rowReader.accept(line.split(","));
			}
		} catch (IOException e) {
			throw new UncheckedIOException("Cannot read input file " + file, e);
		}
	}

	protected <T> void loadCsvFiles(String folder, Map<String, T> maps, String kind,
									BiConsumer<T, String[]> rowReader) {
		var files = Objects.requireNonNull(new File(folder).listFiles((dir, name) ->
				name.startsWith(fileNamePrefix) && name.endsWith(".csv")), () -> "Cannot list " + folder);
		for (var file : files) {
			var name = file.getName().substring(fileNamePrefix.length(), file.getName().length() - ".csv".length());
			var target = maps.get(name);
			if (target != null) {
				System.out.println("Loading " + kind + ": " + name + " from file: " + file.getName());
				readCsv(file, row -> rowReader.accept(target, row));
			}
		}
	}

	protected static <A extends AbstractValue<A, ?>> void seed(ModelSeed.Builder seedBuilder,
															   PartialSymbol<A, ?> symbol, Map<Tuple, A> values,
															   A defaultValue) {
		seedBuilder.seed(symbol, builder -> {
			values.forEach(builder::put);
			builder.reducedValue(defaultValue);
		});
	}

	protected static void seedFromMaps(ModelSeed.Builder seedBuilder, Map<String, Map<Tuple, TruthValue>> maps,
									   TruthValue defaultValue, PartialRelation... relations) {
		for (var relation : relations) {
			var values = Objects.requireNonNull(maps.get(relation.name()), () -> "No input map for " + relation);
			seed(seedBuilder, relation, values, defaultValue);
		}
	}

	private void buildModel() {
		if (visualize) {
			storeBuilder = storeBuilder.with(ModelVisualizerAdapter.builder()
					.withOutputPath(visualizationOutputPath)
					.withFormat(FileFormat.DOT)
					.withFormat(FileFormat.SVG)
					.saveStates()
					.saveDesignSpace()
			);
		}
		this.store = storeBuilder.build();
		this.model = store.getAdapter(ReasoningStoreAdapter.class).tryCreateInitialModel(modelSeed).model();
		this.queryEngine = model.getAdapter(ModelQueryAdapter.class);
		this.currentVersion = model.commit();
		this.queryEngine.flushChanges();
		this.initTime = System.nanoTime() - initStartTime;
		storeBuilder = null;
		modelSeed = null;
		this.propagationAdapter = model.getAdapter(PropagationAdapter.class);
		this.dseAdapter = model.getAdapter(DesignSpaceExplorationAdapter.class);
		this.tsAdapter = model.getAdapter(TransitionSystemAdapter.class);

		if (visualize) {
			this.modelVisualizerAdapter = model.getAdapter(ModelVisualizerAdapter.class);
			this.stateSpaceStore = model.getAdapter(DesignSpaceExplorationAdapter.class).getStateSpaceStore();
			this.stateCoderAdapter = model.getAdapter(StateCoderAdapter.class);
		}

		for (var transition : tsAdapter.getTransitions()) {
			var name = transition.toString();
			var rule = scenarioRules.get(name);
			if (rule == null) {
				throw new IllegalStateException("Transition " + name + " is not a rule of the scenario");
			}
			measuredTransitionRules.put(name, new MeasuredTransitionRule(transition, rule.type()));
		}
		if (visualize) {
			stateSpaceStore.addState(currentVersion, stateCoderAdapter.calculateModelCode(), false, false);
		}
	}

	public void transformAndRecheck(int steps) {
		actualSteps = steps;
		var transitions = List.copyOf(measuredTransitionRules.values());
		for (int step = 0; step < steps; step++) {
			System.out.println("Step " + (step + 1) + " of " + steps);
			firingContext = MeasuredTransitionRule.FiringContext.step(step);
			for (var transition : transitions) {
				var activationCursor = transition.getAllActivations().getAll();
				List<Tuple> tuples = new ArrayList<>();
				while (activationCursor.move()) {
					var tuple = activationCursor.getKey();
					if (transition.transitionType() == TransitionType.FIRE_ALL) {
						tuple = Tuple.of(tuple.get(0));
					}
					tuples.add(tuple);
				}
				if (tuples.isEmpty()) {
					continue;
				}
				tuples.sort(null);
				if (transition.transitionType() == TransitionType.FIRE_ALL) {
					// Each prefix is a candidate once, however many activations it covers.
					tuples = tuples.stream().distinct().toList();
				}
				fireAndRecord(new Activation(transition, tuples.get(random.nextInt(tuples.size()))));
			}
		}
	}

    /**
     * Finish the measurement and release the model. Only the plain-valued results
     * ({@link #getTransitionStats()}, {@link #getInitTime()}, ...) remain usable afterwards.
     */
    public void finish() {
        if (visualize) {
			System.out.println("Visualizing final state space to: " + visualizationOutputPath);
            modelVisualizerAdapter.visualize(stateSpaceStore, renderTransitionsToAlreadyVisitedStates());
        }
        model.close();
		// Drop every reference into the model, so that a stray reference to this measurement object
		// cannot keep the model, its query engine and its store (with all committed versions) reachable.
		measuredTransitionRules.clear();
		modelVisualizerAdapter = null;
		stateSpaceStore = null;
		stateCoderAdapter = null;
		propagationAdapter = null;
		dseAdapter = null;
		tsAdapter = null;
		queryEngine = null;
		currentVersion = null;
		model = null;
		store = null;
		storeBuilder = null;
		modelSeed = null;
    }

	protected record FiringResult(MeasuredTransitionRule.TransitionTimes times,
								  MeasuredTransitionRule.FiringOutcome outcome, boolean excluded) {
	}

	protected MeasuredTransitionRule.TransitionStats fireAndRecord(Activation activation) {
		var prevVersion = currentVersion;
		var modelSize = getModelSize();
		var activationCountBefore = getActivationCount();
		var result = fireTransition(activation);
		var activationCountAfter = getActivationCount();
		var diff = countDiff(prevVersion, currentVersion);
		trackedModelSize += diff.sizeDelta();
		modelSizeVersion = currentVersion;
		var stats = new MeasuredTransitionRule.TransitionStats(activation, result.times(), modelSize,
				activationCountBefore, activationCountAfter, diff.changed(), result.outcome(), result.excluded(),
				firingContext);
		transitionStats.add(stats);
		return stats;
	}


	public int getModelSize() {
		if (trackedModelSize < 0) {
			trackedModelSize = getTupleSize();
		} else if (!Objects.equals(modelSizeVersion, currentVersion)) {
			trackedModelSize += countDiff(modelSizeVersion, currentVersion).sizeDelta();
		}
		modelSizeVersion = currentVersion;
		return trackedModelSize;
	}

	public int getActualSteps() {
		return actualSteps;
	}

	private static String rejectionMessage(PropagationResult result) {
		return result instanceof PropagationRejectedResult rejected ? rejected.formatMessage() : null;
	}

	protected FiringResult fireTransition(Activation activation) {
		final long notMeasured = MeasuredTransitionRule.TransitionTimes.NOT_MEASURED;
		var lastVersion = this.currentVersion;
		var rule = activation.transition();
		// Collecting the activations covered by a FIRE_ALL activation is not part of the measured firing.
		var tuples = rule.resolveActivations(activation.tuple());
		long mergePropagationTime = notMeasured;
		long mergeFlushTime = notMeasured;
		long transitionTime = notMeasured;
		long propagationTime = notMeasured;
		var outcome = MeasuredTransitionRule.FiringOutcome.OK;
		String rejection = null;

		var startTime = System.nanoTime();
		var merged = rule.mergePreconditions(tuples);
		long mergeTime = System.nanoTime() - startTime;
		if (!merged) {
			outcome = MeasuredTransitionRule.FiringOutcome.MERGE_FAILED;
		} else {
			startTime = System.nanoTime();
			var mergePropagation = propagationAdapter.propagate();
			var mergeRejected = mergePropagation.isRejected();
			rejection = rejectionMessage(mergePropagation);
			mergePropagationTime = System.nanoTime() - startTime;
			if (mergeRejected) {
				outcome = MeasuredTransitionRule.FiringOutcome.MERGE_REJECTED;
			} else {
				startTime = System.nanoTime();
				queryEngine.flushChanges();
				mergeFlushTime = System.nanoTime() - startTime;

				startTime = System.nanoTime();
				var fired = rule.fireActions(tuples);
				transitionTime = System.nanoTime() - startTime;
				if (!fired) {
					outcome = MeasuredTransitionRule.FiringOutcome.ACTION_FAILED;
				} else {
					startTime = System.nanoTime();
					var propagation = propagationAdapter.propagate();
					var rejected = propagation.isRejected();
					rejection = rejectionMessage(propagation);
					propagationTime = System.nanoTime() - startTime;
					if (rejected) {
						outcome = MeasuredTransitionRule.FiringOutcome.ACTION_REJECTED;
					}
				}
			}
		}

		if (outcome != MeasuredTransitionRule.FiringOutcome.OK) {
			model.restore(lastVersion);
			queryEngine.flushChanges();
			var message = "Firing " + activation + " failed: " + outcome + (rejection == null ? "" : " (" + rejection + ")");
			if (scenario == MeasurementScenario.SIMULATE) {
				throw new IllegalStateException(message);
			}
			System.out.println(message);
			return new FiringResult(new MeasuredTransitionRule.TransitionTimes(mergeTime, mergePropagationTime,
					mergeFlushTime, transitionTime, propagationTime, notMeasured), outcome, false);
		}

		this.currentVersion = model.commit();
		if (visualize) {
			stateSpaceStore.addState(currentVersion, stateCoderAdapter.calculateModelCode(), false, false);
			stateSpaceStore.addTransition(lastVersion, this.currentVersion,
					activation.transition().transition().toString(), activation.tuple());
		}
		startTime = System.nanoTime();
		queryEngine.flushChanges();
		long flushTime = System.nanoTime() - startTime;
		var times = new MeasuredTransitionRule.TransitionTimes(mergeTime, mergePropagationTime, mergeFlushTime,
				transitionTime, propagationTime, flushTime);

		var excluded = dseAdapter.checkExclude();
		if (excluded) {
			var message = "Firing " + activation + " led to an excluded state";
			if (scenario == MeasurementScenario.SIMULATE) {
				throw new IllegalStateException(message);
			}
			System.out.println(message);
		}
		return new FiringResult(times, outcome, excluded);
	}

	/**
	 * @param changed   the number of tuples whose value changed
	 * @param sizeDelta the change of the model size: tuples that got a non-default value minus tuples that got
	 *                  back their default value
	 */
	protected record DiffCount(int changed, int sizeDelta) {
	}

	protected DiffCount countDiff(Version v1, Version v2) {
		if (Objects.equals(v1, v2)) {
			return new DiffCount(0, 0);
		}
		var diffCursor = model.getStore().getDiffCursor(v1, v2, true);
		var changed = 0;
		var sizeDelta = 0;
		for (var symbol : model.getStore().getSymbols()) {
			if (symbolNamesToIgnoreForSize.contains(symbol.name())) {
				continue;
			}
			var typedSymbol = (Symbol<?>) symbol;
			var defaultValue = typedSymbol.defaultValue();
			var cursor = diffCursor.getCursor(typedSymbol);
			while (cursor.move()) {
				changed++;
				var wasStored = !Objects.equals(cursor.getFromValue(), defaultValue);
				var isStored = !Objects.equals(cursor.getToValue(), defaultValue);
				if (isStored && !wasStored) {
					sizeDelta++;
				} else if (wasStored && !isStored) {
					sizeDelta--;
				}
			}
		}
		return new DiffCount(changed, sizeDelta);
	}

	public int getActivationCount() {
		return tsAdapter.getTransitions().stream()
				.mapToInt(t -> t.getAllActivationsAsResultSet().size())
				.sum();
	}

    protected boolean renderTransitionsToAlreadyVisitedStates() {
		return true;
	}

	public int getTupleSize() {
		// get interpretations for each symbol and sum their sizes
		var tupleSize = 0;
		for (var symbol : model.getStore().getSymbols()) {
			if (symbolNamesToIgnoreForSize.contains(symbol.name())) {
				continue;
			}
			var typedSymbol = (Symbol<?>) symbol;
			var interpretation = model.getInterpretation(typedSymbol);
			var cursor = interpretation.getAll();
			while (cursor.move()) {
				tupleSize++;
			}
		}
		return tupleSize;
	}

	public long getInitTime() {
		return initTime;
	}

	public long getLoadTime() {
		return loadTime;
	}

	public long getHeapUsedAfterLoad() {
		return heapUsedAfterLoad;
	}

	public List<MeasuredTransitionRule.TransitionStats> getTransitionStats() {
		return transitionStats;
	}
}

