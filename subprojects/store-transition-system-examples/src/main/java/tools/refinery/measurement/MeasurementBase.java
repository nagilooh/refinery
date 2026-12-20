package tools.refinery.measurement;

import org.jspecify.annotations.NonNull;
import tools.refinery.logic.dnf.RelationalQuery;
import tools.refinery.store.dse.propagation.PropagationAdapter;
import tools.refinery.store.dse.propagation.PropagationRejectedResult;
import tools.refinery.store.dse.propagation.PropagationResult;
import tools.refinery.store.dse.transition.DesignSpaceExplorationAdapter;
import tools.refinery.store.map.Version;
import tools.refinery.store.model.Model;
import tools.refinery.store.model.ModelStore;
import tools.refinery.store.model.ModelStoreBuilder;
import tools.refinery.store.query.ModelQueryAdapter;
import tools.refinery.store.query.ModelQueryBuilder;
import tools.refinery.store.query.resultset.ResultSet;
import tools.refinery.store.reasoning.ReasoningAdapter;
import tools.refinery.store.reasoning.ReasoningBuilder;
import tools.refinery.store.reasoning.ReasoningMode;
import tools.refinery.store.reasoning.ReasoningStoreAdapter;
import tools.refinery.store.reasoning.seed.ModelSeed;
import tools.refinery.store.representation.Symbol;
import tools.refinery.store.statecoding.StateCoderAdapter;
import tools.refinery.store.transition.system.TransitionSystemAdapter;
import tools.refinery.store.transition.system.strategy.TransitionSystemStoreManager;
import tools.refinery.store.dse.transition.statespace.StateSpaceStore;
import tools.refinery.store.tuple.Tuple;
import tools.refinery.visualization.ModelVisualizerAdapter;
import tools.refinery.visualization.internal.FileFormat;

import java.util.*;

/**
 * Common base class for measurement classes. Extracts shared fields and behavior used by
 * the various measurement implementations (e.g. step, run, finish, transition system start,
 * activation collection).
 */
public abstract class MeasurementBase implements MeasurementCase {
    protected boolean visualize = false;
	protected MeasurementScenario scenario;
	protected Abstraction abstraction;
	protected int size;

	protected List<RelationalQuery> queries = new ArrayList<>();
	protected Map<String, MeasuredTransitionRule> measuredTransitionRules = new HashMap<>();
	protected List<String> fireOneTransitionRules = new ArrayList<>();
	protected List<String> fireAllTransitionRules = new ArrayList<>();

	protected int tupleSize;
	protected Map<RelationalQuery, List<Long>> queryTimes = new HashMap<>();
	protected Map<RelationalQuery, List<Integer>> queryMatches = new HashMap<>();
	protected List<MeasuredTransitionRule.TransitionStats> transitionStats = new ArrayList<>();
	protected long initStartTime;
	protected long initTime;

	protected Set<String> symbolNamesToIgnoreForSize = new HashSet<>();

	protected MeasuredTransitionRule.FiringContext firingContext = MeasuredTransitionRule.FiringContext.NONE;

	protected int actualSteps = -1;

	private int trackedModelSize = -1;
	private Version modelSizeVersion;

    protected ModelStore store;
	protected ModelQueryBuilder modelQueryBuilder;
    protected ModelQueryAdapter queryEngine;
    protected PropagationAdapter propagationAdapter;
    protected DesignSpaceExplorationAdapter dseAdapter;
    protected TransitionSystemAdapter tsAdapter;
	protected ModelSeed modelSeed;
    protected Model model;
    protected final Random random = new Random(1);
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

	protected void init() {
		if (visualize) {
			storeBuilder = storeBuilder.with(ModelVisualizerAdapter.builder()
					.withOutputPath(visualizationOutputPath)
					.withFormat(FileFormat.DOT)
					.withFormat(FileFormat.SVG)
					.saveStates()
					.saveDesignSpace()
			);
		}
		this.modelQueryBuilder = storeBuilder.getAdapter(ModelQueryBuilder.class);
		modelQueryBuilder.queries(queries
		);
		this.store = storeBuilder.build();
		this.model = store.getAdapter(ReasoningStoreAdapter.class).tryCreateInitialModel(modelSeed).model();
		this.queryEngine = model.getAdapter(ModelQueryAdapter.class);
		this.currentVersion = model.commit();
		this.queryEngine.flushChanges();
		this.initTime = System.nanoTime() - initStartTime;
		this.propagationAdapter = model.getAdapter(PropagationAdapter.class);
		this.dseAdapter = model.getAdapter(DesignSpaceExplorationAdapter.class);
		this.tsAdapter = model.getAdapter(TransitionSystemAdapter.class);

		if (visualize) {
			this.modelVisualizerAdapter = model.getAdapter(ModelVisualizerAdapter.class);
			this.stateSpaceStore = model.getAdapter(DesignSpaceExplorationAdapter.class).getStateSpaceStore();
			this.stateCoderAdapter = model.getAdapter(StateCoderAdapter.class);
		}

		for (var query : queries) {
			queryTimes.put(query, new ArrayList<>());
			queryMatches.put(query, new ArrayList<>());
		}
		for (var transition : tsAdapter.getTransitions()) {
			TransitionType transitionType;
			if (fireOneTransitionRules.contains(transition.toString())) {
				transitionType = TransitionType.FIRE_ONE;
			} else if (fireAllTransitionRules.contains(transition.toString())) {
				transitionType = TransitionType.FIRE_ALL;
			} else {
				transitionType = TransitionType.FIRE_ONE;
			}
			measuredTransitionRules.put(transition.toString(), new MeasuredTransitionRule(transition, transitionType));
		}
		if (visualize) {
			stateSpaceStore.addState(currentVersion, stateCoderAdapter.calculateModelCode(), false, false);
		}
	}

	public void transformAndRecheck(int steps) {
		actualSteps = steps;
		for (int step = 0; step < steps; step++) {
			System.out.println("Step " + (step + 1) + " of " + steps);
			firingContext = MeasuredTransitionRule.FiringContext.step(step);
			for (int i = 0; i < measuredTransitionRules.size(); i++) {
				var transition = measuredTransitionRules.values().stream().toList().get(i);
				var activationCursor = transition.transition().getAllActivationsAsResultSet().getAll();
				List<Activation> activationList = new ArrayList<>();
				var tupleIndex = 0;
				while (activationCursor.move()) {
					var tuple = activationCursor.getKey();
					if (transition.transitionType() == TransitionType.FIRE_ALL) {
						tuple = Tuple.of(tuple.get(0));
					}
					var activation = new Activation(transition, tuple, i, tupleIndex);
					activationList.add(activation);
					tupleIndex++;
				}
				if (activationList.isEmpty()) {
					continue;
				}
				var randomActivation = activationList.get((random.nextInt(activationList.size())));
				fireAndRecord(randomActivation);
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
		modelQueryBuilder = null;
		storeBuilder = null;
		modelSeed = null;
    }

    /**
     * Start transition system exploration
     */
    public void runTransitionSystem() {
        var manager = new TransitionSystemStoreManager(store);
        manager.startExploration(this.currentVersion);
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
     * Collect all activations from the transition system adapter.
     */
    protected List<Activation> getActivations() {
        List<Activation> activationList = new ArrayList<>();
        var transformationIndex = 0;
        for (var transition : measuredTransitionRules.values()) {
            var activationCursor = transition.transition().getAllActivationsAsResultSet().getAll();
            var tupleIndex = 0;
            while (activationCursor.move()) {
				var activation = new Activation(transition, activationCursor.getKey(), transformationIndex, tupleIndex);
                activationList.add(activation);
                tupleIndex++;
            }
            transformationIndex++;
        }
        return activationList;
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

    /**
     * Subclasses control the boolean parameter passed to the model visualizer when finishing.
     */
    protected abstract boolean renderTransitionsToAlreadyVisitedStates();

	public int getTupleSize() {
		// get interpretations for each symbol and sum their sizes
		tupleSize = 0;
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

	public Map<RelationalQuery, List<Long>> getQueryTimes() {
		return queryTimes;
	}

	public Map<RelationalQuery, List<Integer>> getQueryMatches() {
		return queryMatches;
	}

	public long getInitTime() {
		return initTime;
	}

	public List<MeasuredTransitionRule.TransitionStats> getTransitionStats() {
		return transitionStats;
	}
}

