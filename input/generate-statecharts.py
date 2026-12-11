import csv
import os
import random


def generate_random_statechart(
    abstract_size=16,
    num_states=6,
    num_transitions=10,
    scenario="batch",
    abstraction="concrete",
    folder="models/statechart",
):
    """Generates a random statechart model with strong connectivity

    and purely numerical, globally unique IDs, saving to five CSV files.
    """
    if num_transitions < num_states:
        raise ValueError(
            "num_transitions must be at least num_states to guarantee"
            " reachability via a cycle."
        )

    state_ids = list(range(0, num_states))
    transition_ids = list(range(num_states, num_states + num_transitions))

    outgoing_transitions = []  # (state_id, transition_id, truthvalue)
    incoming_transitions = []  # (state_id, transition_id, truthvalue)

    loop_error_states = []
    no_outgoing_error_states = set()

    abstract_transition_to = set()
    abstract_transition_from = set()
    abstract_reverse_transition = set()
    abstract_remove_transition = set()

    # Step A: Determine abstractions
    if abstraction == "abstract":
        pct = 2
        randrange = random.randrange
        for i in transition_ids:
            if randrange(100) < pct:
                abstract_transition_to.add(i)
            if randrange(100) < pct:
                abstract_transition_from.add(i)
            if randrange(100) < pct:
                abstract_reverse_transition.add(i)
            if randrange(100) < pct:
                abstract_remove_transition.add(i)

    # Step B: Add errors
    if scenario != "batch":
        if scenario == "inject":
            loop_error_pct = 5
            no_outgoing_error_pct = 3
        elif scenario == "repair":
            loop_error_pct = 10
            no_outgoing_error_pct = 6
        else:
            loop_error_pct = 0
            no_outgoing_error_pct = 0

        randrange = random.randrange
        for i in range(num_states):
            if randrange(100) < loop_error_pct:
                loop_error_states.append(i)
            if randrange(100) < no_outgoing_error_pct:
                no_outgoing_error_states.add(i)

        for i, loop_state in enumerate(loop_error_states):
            t_id = num_states + i
            outgoing_transitions.append((loop_state, t_id, "true"))
            incoming_transitions.append((loop_state, t_id, "true"))

    # Step C: Guarantee strong connectivity via a cycle
    for i in range(num_states):
        t_id = transition_ids[i]
        src_state = state_ids[i]
        if src_state not in no_outgoing_error_states:
            tgt_state = state_ids[(i + 1) % num_states]
            outgoing_transitions.append((src_state, t_id, "true"))
            incoming_transitions.append((tgt_state, t_id, "true"))

    # Step D: Add remaining transitions with random sources and targets
    valid_src_states = [s for s in state_ids if s not in no_outgoing_error_states]
    choice = random.choice

    for i in range(num_states + len(loop_error_states), num_transitions):
        t_id = transition_ids[i]
        src_state = choice(valid_src_states)
        tgt_state = choice(state_ids)
        while src_state == tgt_state:
            tgt_state = choice(state_ids)

        outgoing_modified = False
        incoming_modified = False

        if t_id in abstract_reverse_transition:
            outgoing_modified = True
            incoming_modified = True
            outgoing_transitions.append((tgt_state, t_id, "unknown"))
            incoming_transitions.append((src_state, t_id, "unknown"))

        if t_id in abstract_transition_from:
            outgoing_modified = True
            other_src_state = choice(valid_src_states)
            while other_src_state == src_state:
                other_src_state = choice(valid_src_states)
            outgoing_transitions.append((other_src_state, t_id, "unknown"))

        if t_id in abstract_transition_to:
            incoming_modified = True
            other_tgt_state = choice(state_ids)
            while other_tgt_state == tgt_state:
                other_tgt_state = choice(state_ids)
            incoming_transitions.append((other_tgt_state, t_id, "unknown"))

        outgoing_transitions.append(
            (src_state, t_id, "unknown" if outgoing_modified else "true")
        )
        incoming_transitions.append(
            (tgt_state, t_id, "unknown" if incoming_modified else "true")
        )

    # 2. Save to CSV Files
    os.makedirs(folder, exist_ok=True)
    model_size = num_states + num_transitions
    prefix = os.path.join(
        folder, f"statechart-{scenario}-{abstraction}-{abstract_size}"
    )

    with open(f"{prefix}-State.csv", "w", newline="", encoding="utf-8") as f:
        csv.writer(f).writerows((s_id, "true") for s_id in state_ids)

    with open(f"{prefix}-Transition.csv", "w", newline="", encoding="utf-8") as f:
        csv.writer(f).writerows((t_id, "true") for t_id in transition_ids)

    with open(f"{prefix}-outgoing.csv", "w", newline="", encoding="utf-8") as f:
        csv.writer(f).writerows(outgoing_transitions)

    with open(f"{prefix}-incoming.csv", "w", newline="", encoding="utf-8") as f:
        csv.writer(f).writerows(incoming_transitions)

    with open(f"{prefix}-exists.csv", "w", newline="", encoding="utf-8") as f:
        csv.writer(f).writerows(
            (t_id, "unknown") for t_id in abstract_remove_transition
        )

    print(
        f"Successfully generated statechart {scenario}-{abstraction}! Created"
        f" {num_states} states and {num_transitions} transitions."
    )


if __name__ == "__main__":
    abstract_size = 1
    max_asbtract_size = 1024
    while abstract_size <= max_asbtract_size:
        model_size = abstract_size * 1000
        for scenario in ["batch", "inject", "repair"]:
            for abstraction in ["concrete", "abstract"]:
                generate_random_statechart(
                    abstract_size=abstract_size,
                    num_states=model_size // 4,
                    num_transitions=(model_size // 4) * 3,
                    scenario=scenario,
                    abstraction=abstraction,
                    folder="models/statechart2",
                )
        abstract_size *= 2
