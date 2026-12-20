package tools.refinery.measurement;

import tools.refinery.language.ProblemStandaloneSetup;

import java.io.IOException;

public class MeasurementMain {

    static void main(String[] args) {
		var injector = new ProblemStandaloneSetup().createInjectorAndDoEMFRegistration();
//
		var measurement = injector.getInstance(StatechartMeasurement.class);
		var loadingStartTime = System.currentTimeMillis();
		measurement.init(64, MeasurementScenario.SIMULATE, Abstraction.CONCRETE, false, false, false);
		var loadingEndTime = System.currentTimeMillis();
		System.out.println("Model loading time: " + (loadingEndTime - loadingStartTime) + " ms");
		var runStartTime = System.nanoTime();
		measurement.transformAndRecheck(10);
		var runEndTime = System.nanoTime();
		System.out.println("Transformation run time: " + (runEndTime - runStartTime) / 1000000.0 + " ms");
		measurement.finish();

    }
}
