/*
 * SPDX-FileCopyrightText: 2021-2023 The Refinery Authors <https://refinery.tools/>
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package tools.refinery.store.map;

import tools.refinery.store.map.internal.VersionedMapStoreFactoryBuilderImpl;

public interface VersionedMapStore<K, V> {

	VersionedMap<K, V> createMap();

	VersionedMap<K, V> createMap(Version state);

	DiffCursor<K,V> getDiffCursor(Version fromState, Version toState);

	default DiffCursor<K, V> getDiffCursor(Version fromState, Version toState, boolean consolidate) {
		if (!consolidate) {
			return getDiffCursor(fromState, toState);
		}
		return new ConsolidatedDiffCursor<>(getDiffCursor(fromState, toState));
	}

	static <K,V> VersionedMapStoreFactoryBuilder<K,V> builder() {
		return new VersionedMapStoreFactoryBuilderImpl<>();
	}
}
