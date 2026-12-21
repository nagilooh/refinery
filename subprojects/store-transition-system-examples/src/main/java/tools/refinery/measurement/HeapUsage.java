package tools.refinery.measurement;

import java.lang.management.ManagementFactory;

public final class HeapUsage {
	private HeapUsage() {
	}

	/**
	 * Runs a full garbage collection and returns the heap still in use afterwards.
	 */
	public static long afterGc() {
		var memoryBean = ManagementFactory.getMemoryMXBean();
		long used = Long.MAX_VALUE;
		// Repeat until the used heap stops shrinking (bounded), as one System.gc() may not clear everything.
		for (int i = 0; i < 5; i++) {
			System.gc();
			long current = memoryBean.getHeapMemoryUsage().getUsed();
			if (current >= used) {
				return current;
			}
			used = current;
		}
		return used;
	}
}
