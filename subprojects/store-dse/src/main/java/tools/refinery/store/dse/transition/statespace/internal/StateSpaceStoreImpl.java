/*
 * SPDX-FileCopyrightText: 2026 The Refinery Authors <https://refinery.tools/>
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package tools.refinery.store.dse.transition.statespace.internal;

import tools.refinery.store.dse.transition.ObjectiveValue;
import tools.refinery.store.dse.transition.statespace.StateSpaceStore;
import tools.refinery.store.dse.transition.statespace.internal.ActivationStoreWorker.ActivationResult;
import tools.refinery.store.map.Version;
import tools.refinery.store.tuple.Tuple;

import java.util.ArrayList;
import java.util.List;

public class StateSpaceStoreImpl implements StateSpaceStore {

	private final List<State> states = new ArrayList<>();
	private final List<StateTransition> transitions = new ArrayList<>();
	private final List<StateTransition> transitionsToAlreadyVisited = new ArrayList<>();
	private final List<SimpleStateTransition> simpleTransitions = new ArrayList<>();

	@Override
	public void addState(Version state, int stateCode, boolean isSolution, boolean isError, ObjectiveValue objectiveValue) {
		states.add(new State(state, states.size(), stateCode, isSolution, isError, objectiveValue));
	}

	@Override
	public void addTransition(Version from, Version to, ActivationResult activationResult) {
		transitions.add(new StateTransition(from, to, transitions.size(), activationResult));
	}

	@Override
	public void addTransition(Version from, Version to, String transitionLabel, Tuple tuple) {
		simpleTransitions.add(new SimpleStateTransition(from, to, simpleTransitions.size(), transitionLabel, tuple));
	}

	@Override
	public void addTransition(Version from, int toStateCode, ActivationResult activationResult) {
		var toState = states.stream().filter(s -> s.stateCode() == toStateCode).findFirst();
		if (toState.isPresent()) {
			transitionsToAlreadyVisited.add(new StateTransition(from, toState.get().version(), transitions.size(), activationResult));
		} else {
			throw new IllegalArgumentException("No state with stateCode " + toStateCode + " found.");
		}
	}

	@Override
	public List<State> getStates() {
		return states;
	}

	@Override
	public List<StateTransition> getTransitions() {
		return transitions;
	}

	@Override
	public List<SimpleStateTransition> getSimpleTransitions() {
		return simpleTransitions;
	}

	@Override
	public List<StateTransition> getTransitionsToAlreadyVisited() {
		return transitionsToAlreadyVisited;
	}

	@Override
	public int getStateId(Version state) {
		return states.stream()
				.filter(s -> s.version().equals(state))
				.map(State::id)
				.findFirst()
				.orElseThrow(() -> new IllegalArgumentException("State not found: " + state));
	}


}
