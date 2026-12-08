package tools.refinery.measurement;

import tools.refinery.language.ProblemStandaloneSetup;
import tools.refinery.store.transition.system.statespace.Transition;

import java.io.IOException;
import java.util.List;

public class MeasurementMain {

    static void main(String[] args) throws IOException {
		var injector = new ProblemStandaloneSetup().createInjectorAndDoEMFRegistration();
//
//		var measurement = injector.getInstance(StatechartMeasurement.class);
//		var loadingStartTime = System.currentTimeMillis();
//		measurement.init(2000, MeasurementScenario.INJECT, Abstraction.ABSTRACT, false);
//		var loadingEndTime = System.currentTimeMillis();
//		System.out.println("Model loading time: " + (loadingEndTime - loadingStartTime) + " ms");
//		measurement.check();
//		var runStartTime = System.nanoTime();
//		measurement.transformAndRecheck(10);
//		var runEndTime = System.nanoTime();
//		System.out.println("Model run time: " + (runEndTime - runStartTime) + " ns");
//		System.out.println("Average time per step: " + ((runEndTime - runStartTime) / 10.0) + " ns");
//		System.out.println("Average time per step: " + ((runEndTime - runStartTime) / 10.0 / 1000000.0) + " ms");
//		measurement.finish();

//		for (int size = 20; size <= 200000; size *= 10) {
		for (int size = 1; size <= 1024; size *= 2) {
			for (var scenario : MeasurementScenario.values()) {
				if (scenario == MeasurementScenario.QUERY) {
					continue;
				}
				System.out.println("Running measurement for size: " + size + " and scenario: " + scenario);
//				var measurement = injector.getInstance(StatechartAbstractModelCreator.class);
				var measurement = injector.getInstance(TrainBenchmarkAbstractModelCreator.class);
				System.out.println("Loading model");
//				measurement.init(size, scenario, Abstraction.CONCRETE, false);
				measurement.init(size, scenario, Abstraction.CONCRETE, false);
				System.out.println("Transforming and rechecking model");
//				measurement.transformAndRecheck(Math.max(10, size / 50));
				measurement.transformAndRecheck(Math.max(100, size * 5));
				System.out.println("Saving model to file");
//				measurement.saveModelToFile("input/models/statechart_fast/statechart");
				measurement.saveModelToFile("input/models/trainbenchmark3_abstract/railway");
				System.out.println("Finishing measurement");
				measurement.finish();
			}
		}

    }
}
