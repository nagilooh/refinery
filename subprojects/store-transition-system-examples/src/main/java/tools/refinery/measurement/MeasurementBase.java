package tools.refinery.measurement;

import tools.refinery.logic.dnf.RelationalQuery;
import tools.refinery.store.dse.propagation.PropagationAdapter;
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
	protected boolean concreteReasoning = false;
	protected boolean transitionsOnly = true;

	public void setConcreteReasoning(boolean concreteReasoning) {
		this.concreteReasoning = concreteReasoning;
	}

	public void setTransitionsOnly(boolean transitionsOnly) {
		this.transitionsOnly = transitionsOnly;
	}

	protected ReasoningBuilder createReasoningBuilder() {
		var builder = concreteReasoning ? ReasoningAdapter.concreteBuilder() : ReasoningAdapter.builder();
		return builder.transitionsOnly(transitionsOnly);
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
		for (int step = 0; step < steps; step++) {
			System.out.println("Step " + (step + 1) + " of " + steps);
			for (int i = 0; i < measuredTransitionRules.size(); i++) {
				var prevVersion = currentVersion;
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

				var modelSize = getTupleSize();
				var activationCountBefore = getActivationCount();
				var transitionTimes = fireTransition(randomActivation);
				var activationCountAfter = getActivationCount();
				var changeSize = getDiffSize(prevVersion, currentVersion);
				transitionStats.add(new MeasuredTransitionRule.TransitionStats(randomActivation, transitionTimes,
						modelSize, activationCountBefore, activationCountAfter, changeSize));
			}
//			check();
		}
	}

    /**
     * Run a number of random exploration steps using the transition system activations.
     */
    public void run(int steps) {
		if (visualize) {
			stateSpaceStore.addState(currentVersion, stateCoderAdapter.calculateModelCode(), false, false);
		}
        for (int i = 0; i < steps; i++) {
			var prevVersion = currentVersion;
			List<Activation> activations = getActivations();
			if (activations.isEmpty()) {
				System.out.println("No more activations available, stopping exploration.");
			}
			var repairActivations =
					activations.stream().filter(a -> a.transition().toString().contains("repair")).toList();
			if (!repairActivations.isEmpty()) {
				System.out.println("Repair activations available, prioritizing repair activations.");
				activations = repairActivations;
			}
            var randomActivation = activations.get((random.nextInt(activations.size())));

			var modelSize = getTupleSize();
			var activationCountBefore = getActivationCount();
			var transitionTimes = fireTransition(randomActivation);
			var activationCountAfter = getActivationCount();
			var changeSize = getDiffSize(prevVersion, currentVersion);
			transitionStats.add(new MeasuredTransitionRule.TransitionStats(randomActivation, transitionTimes,
					modelSize, activationCountBefore, activationCountAfter, changeSize));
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

    /**
     * Fire a single activation
     */
    protected MeasuredTransitionRule.TransitionTimes fireTransition(Activation activation) {
        Version lastVersion = null;
        if (visualize) {
            lastVersion = this.currentVersion;
        }
		var transitionStartTime = System.nanoTime();
        var result = activation.fire();
		var transitionEndTime = System.nanoTime();
		if (!result) {
			System.out.println("Activation failed to fire: " + activation);
			return null;
		}
		var propagationStartTime = System.nanoTime();
        propagationAdapter.propagate();
		var propagationEndTime = System.nanoTime();
		this.currentVersion = model.commit();
		if (visualize) {
			stateSpaceStore.addState(currentVersion, stateCoderAdapter.calculateModelCode(), false, false);
			stateSpaceStore.addTransition(lastVersion, this.currentVersion, activation.transition().transition().toString(), activation.tuple());
		}
		var flushStartTime = System.nanoTime();
        queryEngine.flushChanges();
		var flushEndTime = System.nanoTime();
		return new MeasuredTransitionRule.TransitionTimes(transitionEndTime - transitionStartTime,
				propagationEndTime - propagationStartTime, flushEndTime - flushStartTime);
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

	public void check() {
		for (var query : queryTimes.keySet()) {
			var matches = getMatches(query).size();
			queryMatches.get(query).add(matches);
		}
	}

	protected ResultSet<Boolean> getMatches(RelationalQuery query) {
		var queryStartTime = System.nanoTime();
		var resultSet = queryEngine.getResultSet(query);
		var queryEndTime = System.nanoTime();
		queryTimes.get(query).add(queryEndTime - queryStartTime);
		return resultSet;
	}

	public int getDiffSize(Version v1, Version v2) {
		var diffCursor = model.getStore().getDiffCursor(v1, v2, true);
		var diffSize = 0;
		for (var symbol : model.getStore().getSymbols()) {
			if (symbolNamesToIgnoreForSize.contains(symbol.name())) {
				continue;
			}
			var typedSymbol = (Symbol<?>) symbol;
			var resultSet = diffCursor.getCursor(typedSymbol);
			while (resultSet.move()) {
				diffSize++;
			}
		}
		return diffSize;
	}

	public int getActivationCount() {
		return tsAdapter.getTransitions().stream()
				.mapToInt(t -> t.getAllActivationsAsResultSet().size())
				.sum();
	}

	public void printActivationCounts() {
		for (var transition : tsAdapter.getTransitions()) {
			var activationCount = transition.getAllActivationsAsResultSet().size();
			System.out.println("Transition: " + transition + ", Activation count: " + activationCount);
		}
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

