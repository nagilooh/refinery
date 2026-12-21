package tools.refinery.measurement;

import tools.refinery.store.reasoning.ReasoningMode;

import java.io.IOException;
import java.util.List;

public interface MeasurementCase {
	void setRandomSeed(long randomSeed);

	void init(int size, MeasurementScenario scenario, Abstraction abstraction, ReasoningMode reasoningMode,
			  boolean visualize) throws IOException;
	void finish();
	void transformAndRecheck(int steps);

	int getActualSteps();

	int getTupleSize();

	long getLoadTime();

	long getInitTime();

	long getHeapUsedAfterLoad();

	List<MeasuredTransitionRule.TransitionStats> getTransitionStats();
}
