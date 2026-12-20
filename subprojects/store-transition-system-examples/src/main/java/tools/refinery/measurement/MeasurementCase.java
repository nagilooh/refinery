package tools.refinery.measurement;

import tools.refinery.logic.dnf.RelationalQuery;

import java.io.IOException;
import java.util.List;
import java.util.Map;

public interface MeasurementCase {
	void init(int size, MeasurementScenario scenario, Abstraction abstraction, boolean concreteReasoning,
			  boolean transitionsOnly, boolean visualize) throws IOException;
	void finish();
	void transformAndRecheck(int steps);

	int getActualSteps();

	int getTupleSize();

	Map<RelationalQuery, List<Long>> getQueryTimes();

	Map<RelationalQuery, List<Integer>> getQueryMatches();

	long getInitTime();

	List<MeasuredTransitionRule.TransitionStats> getTransitionStats();
}
