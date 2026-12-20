package tools.refinery.measurement;

import tools.refinery.store.query.resultset.ResultSet;
import tools.refinery.store.transition.system.statespace.Transition;
import tools.refinery.store.tuple.Tuple;

import java.util.ArrayList;
import java.util.List;

public record MeasuredTransitionRule(Transition transition, TransitionType transitionType) {

	public record TransitionTimes(long mergeTime, long mergePropagationTime, long mergeFlushTime,
								  long transitionTime, long propagationTime, long flushTime) {
		public static final long NOT_MEASURED = -1;

		public TransitionTimes(long transitionTime, long propagationTime, long flushTime) {
			this(NOT_MEASURED, NOT_MEASURED, NOT_MEASURED, transitionTime, propagationTime, flushTime);
		}
	}

	/**
	 * What happened when an activation was fired.
	 */
	public enum FiringOutcome {
		/** Merge and action succeeded, and both propagations were accepted. */
		OK,
		/** Merging the precondition to TRUE failed. */
		MERGE_FAILED,
		/** The propagation after the merge was rejected. */
		MERGE_REJECTED,
		/** The action failed. */
		ACTION_FAILED,
		/** The propagation after the action was rejected. */
		ACTION_REJECTED,
		/** Fired without checking (not through {@link MeasurementBase#fireTransition}). */
		UNCHECKED;

		public boolean isSuccessful() {
			return this == OK || this == UNCHECKED;
		}
	}

	public record FiringContext(String phase, int step, String tag) {
		public static final String PHASE_SETUP = "setup";
		public static final String PHASE_STEP = "step";
		public static final FiringContext NONE = new FiringContext(PHASE_STEP, -1, "");

		public static FiringContext setup(int index) {
			return new FiringContext(PHASE_SETUP, index, "");
		}

		public static FiringContext step(int step) {
			return new FiringContext(PHASE_STEP, step, "");
		}

		public FiringContext withTag(String tag) {
			return new FiringContext(phase, step, tag);
		}
	}

	public record TransitionStats(String transitionName, Tuple tuple,
								  TransitionTimes transitionTimes, int modelSize,
								  int activationCountBefore, int activationCountAfter, int changeSize,
								  FiringOutcome outcome, boolean excluded, FiringContext context) {
		public TransitionStats(Activation activation, TransitionTimes transitionTimes, int modelSize,
							   int activationCountBefore, int activationCountAfter, int changeSize,
							   FiringOutcome outcome, boolean excluded, FiringContext context) {
			this(activation.transition().transition().toString(), activation.tuple(), transitionTimes, modelSize,
					activationCountBefore, activationCountAfter, changeSize, outcome, excluded, context);
		}

		public TransitionStats(Activation activation, TransitionTimes transitionTimes, int modelSize,
							   int activationCountBefore, int activationCountAfter, int changeSize) {
			this(activation, transitionTimes, modelSize, activationCountBefore, activationCountAfter, changeSize,
					FiringOutcome.UNCHECKED, false, FiringContext.NONE);
		}
	}

	/**
	 * Fire the action for the activation without merging its precondition.
	 */
	public boolean fire(Tuple tuple) {
		return fireActions(resolveActivations(tuple));
	}

	public List<Tuple> resolveActivations(Tuple tuple) {
		return switch (transitionType) {
			case FIRE_ONE -> List.of(tuple);
			case FIRE_ALL -> getAllActivationsWithPartialMatch(tuple);
		};
	}

	/**
	 * Merge the precondition of each activation to TRUE.
	 */
	public boolean mergePreconditions(List<Tuple> activations) {
		for (var activation : activations) {
			if (!transition.mergePreconditionTrue(activation)) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Fire the action of each activation.
	 */
	public boolean fireActions(List<Tuple> activations) {
		for (var activation : activations) {
			if (!transition.fireAction(activation)) {
				return false;
			}
		}
		return true;
	}

	public List<Tuple> getAllActivationsWithPartialMatch(Tuple tuple) {
		if (transitionType != TransitionType.FIRE_ALL) {
			return List.of(tuple);
		}
		var activations = new ArrayList<Tuple>();
		var fixedParametersSize = tuple.getSize();
		var resultSet = transition.getAllActivationsAsResultSet();
		var activationCursor = resultSet.getAll();
		while (activationCursor.move()) {
			var activation = activationCursor.getKey();
			if (activation.getSize() <= fixedParametersSize) {
				throw new IllegalArgumentException("Activation tuple size is less than or equal to the fixed parameters size.");
			}
			var matchingParameters = true;
			for (int i = 0; i < fixedParametersSize; i++) {
				if (activation.get(i) != tuple.get(i)) {
					matchingParameters = false;
					break;
				}
			}
			if (!matchingParameters) {
				continue;
			}
			activations.add(activation);
		}
		activations.sort(null);
		return activations;
	}

	public ResultSet<Boolean> getAllActivations() {
		return transition.getAllActivationsAsResultSet();
	}

	public List<Tuple> getAllActivationsAsList() {
		var activations = new ArrayList<Tuple>();
		var resultSet = transition.getAllActivationsAsResultSet();
		var activationCursor = resultSet.getAll();
		while (activationCursor.move()) {
			activations.add(activationCursor.getKey());
		}
		return activations;
	}
}
