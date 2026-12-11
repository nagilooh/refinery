package tools.refinery.measurement;

import tools.refinery.logic.dnf.RelationalQuery;

import java.io.IOException;
import java.util.List;
import java.util.Map;

public interface MeasurementCase {
	void init(int size, MeasurementScenario scenario, Abstraction abstraction, boolean visualize) throws IOException;
	void run(int steps);
	void finish();
	void check();
	void transformAndRecheck(int steps);

	int getTupleSize();

	Map<RelationalQuery, List<Long>> getQueryTimes();

	Map<RelationalQuery, List<Integer>> getQueryMatches();

	long getInitTime();

	List<MeasuredTransitionRule.TransitionStats> getTransitionStats();
}
