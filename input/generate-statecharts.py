import csv
import random
import os



def generate_random_statechart(num_states=6, num_transitions=10, scenario='batch', abstraction='concrete', folder="models/statechart"):
    """Generates a random statechart model with strong connectivity

    and purely numerical, globally unique IDs, saving to four CSV files.
    """
    if num_transitions < num_states:
        raise ValueError(
                "num_transitions must be at least num_states to guarantee"
                " reachability via a cycle."
        )

    # Generate a sequence of globally unique, incrementing numerical IDs
    # (e.g., States: 0 to N-1, Transitions: N to N+M-1)
    state_ids = list(range(0, num_states))
    transition_ids = list(
            range(num_states, num_states + num_transitions)
    )

    transitions = []
    outgoing_transitions = []    # (state_id, transition_id)
    incoming_transitions = []    # (state_id, transition_id)

    loopErrorStates = []
    noOutgoingErrorStates = []

    abstractTransitionTo = []
    abstractTransitionFrom = []
    abstractReverseTransition = []
    abstractRemoveTransition = []


    # Step A: Determine abstractions
    if abstraction == 'abstract':
        abstractTransitionToPercentage = 2
        abstractTransitionFromPercentage = 2
        abstractReverseTransitionPercentage = 2
        abstractRemoveTransitionPercentage = 2

        for i in range(num_transitions):
            if random.choice(range(100)) < abstractTransitionToPercentage:
                abstractTransitionTo.append(i)
            if random.choice(range(100)) < abstractTransitionFromPercentage:
                abstractTransitionFrom.append(i)
            if random.choice(range(100)) < abstractReverseTransitionPercentage:
                abstractReverseTransition.append(i)
            if random.choice(range(100)) < abstractRemoveTransitionPercentage:
                abstractRemoveTransition.append(i)


    # Step B: Add errors
    if scenario != 'batch':
        if scenario == 'inject':
            loopErrorPercentage = 5             # precentage of states that have a loop edge
            noOutgoingErrorPercentage = 3       # percentage of states that have no outgoing edge (other than a loop edge)
        elif scenario == 'repair':
            loopErrorPercentage = 10
            noOutgoingErrorPercentage = 6
        else:
            loopErrorPercentage = 0
            noOutgoingErrorPercentage = 0


        for i in range(num_states):
            if random.choice(range(100)) < loopErrorPercentage:
                loopErrorStates.append(i)
            if random.choice(range(100)) < noOutgoingErrorPercentage:
                noOutgoingErrorStates.append(i)

        for i in range(len(loopErrorStates)):
            t_id = num_states + i
            outgoing_transitions.append((loopErrorStates[i], t_id, 'true'))
            incoming_transitions.append((loopErrorStates[i], t_id, 'true'))


    # Step C: Guarantee strong connectivity by creating a cycle of transitions (except for noOutgoingErrorStates)
    for i in range(num_states):
        t_id = transition_ids[i]
        transitions.append((t_id, 'true'))
        src_state = state_ids[i]
        if src_state not in noOutgoingErrorStates:
            tgt_state = state_ids[(i + 1) % num_states]    # points to the next state in a loop

            outgoing_transitions.append((src_state, t_id, 'true'))
            incoming_transitions.append((tgt_state, t_id, 'true'))


    # Step D: Add remaining transitions with random sources and targets
    for i in range(num_states + len(loopErrorStates), num_transitions):
        t_id = transition_ids[i]
        transitions.append((t_id, 'true'))
        src_state = random.choice(state_ids)
        tgt_state = random.choice(state_ids)
        while src_state in noOutgoingErrorStates:
            src_state = random.choice(state_ids)
        while src_state == tgt_state:
            tgt_state = random.choice(state_ids)

        outgoing_modified = False
        incoming_modified = False

        if t_id in abstractReverseTransition:
            outgoing_modified = True
            incoming_modified = True
            outgoing_transitions.append((tgt_state, t_id, 'unknown'))
            incoming_transitions.append((src_state, t_id, 'unknown'))

        if t_id in abstractTransitionFrom:
            outgoing_modified = True
            other_src_state = random.choice(state_ids)
            while other_src_state == src_state or other_src_state in noOutgoingErrorStates:
                other_src_state = random.choice(state_ids)
            outgoing_transitions.append((other_src_state, t_id, 'unknown'))

        if t_id in abstractTransitionTo:
            incoming_modified = True
            other_tgt_state = random.choice(state_ids)
            while other_tgt_state == tgt_state:
                other_tgt_state = random.choice(state_ids)
            incoming_transitions.append((other_tgt_state, t_id, 'unknown'))

        if outgoing_modified:
            outgoing_transitions.append((src_state, t_id, 'unknown'))
        else:
            outgoing_transitions.append((src_state, t_id, 'true'))

        if incoming_modified:
            incoming_transitions.append((tgt_state, t_id, 'unknown'))
        else:
            incoming_transitions.append((tgt_state, t_id, 'true'))


    # # Step E: Add abstractions
    # for i in range(len(outgoing_transitions)):
    #     (src_state, t_id, truthvalue) = outgoing_transitions[i]
    #     if t_id in abstractTransitionFrom:
    #         outgoing_transitions[i] = (src_state, t_id, 'unknown')
    #         other_src_state = random.choice(state_ids)
    #         while other_src_state == src_state or other_src_state in noOutgoingErrorStates:
    #             other_src_state = random.choice(state_ids)
    #         outgoing_transitions.append((other_src_state, t_id, 'unknown'))



    # 2. Save to CSV Files
    os.makedirs(folder, exist_ok=True)
    model_size = num_states + num_transitions

    # File 1: List of state IDs
    with open(f"{folder}/statechart-{scenario}-{abstraction}-{model_size}-State.csv", "w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        for s_id in state_ids:
            writer.writerow([s_id, 'true'])

    # File 2: List of transition IDs
    with open(f"{folder}/statechart-{scenario}-{abstraction}-{model_size}-Transition.csv", "w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        for t_id in transition_ids:
            writer.writerow([t_id, 'true'])

    # File 3: outgoing_ransitions (state, transition)
    with open(f"{folder}/statechart-{scenario}-{abstraction}-{model_size}-outgoing.csv", "w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        writer.writerows(outgoing_transitions)

    # File 4: Targets (state, transition)
    with open(f"{folder}/statechart-{scenario}-{abstraction}-{model_size}-incoming.csv", "w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        writer.writerows(incoming_transitions)

    # File 5: Exists (state/transition)
    with open(f"{folder}/statechart-{scenario}-{abstraction}-{model_size}-exists.csv", "w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        for t_id in abstractRemoveTransition:
            writer.writerow([t_id, 'unknown'])

    print(
            f"Successfully generated statechart {scenario}-{abstraction}! Created"
            f" {num_states} states and {num_transitions} transitions."
    )


if __name__ == "__main__":
    for model_size in [20, 200, 2000, 20000, 200000]:
        for scenario in ['batch', 'inject', 'repair']:
            for abstraction in ['concrete', 'abstract']:
                generate_random_statechart(num_states=int(model_size/4), num_transitions=int(model_size/4*3), scenario=scenario, abstraction=abstraction, folder="models/statechart_abstraction_test")
