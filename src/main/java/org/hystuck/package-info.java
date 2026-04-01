/**
 * HyStuck: rewind and paradox-clone mechanics for Hytale using ECS components, tick systems, and small services.
 * <ul>
 *   <li><b>Components</b> — position history, rewind state, recording frames, lineage, and spatial query caches.</li>
 *   <li><b>Systems</b> — sampling, playback, targeting, and clone lifecycle.</li>
 *   <li><b>Services</b> — {@link org.hystuck.service.RewindService} and {@link org.hystuck.service.CloneService} for
 *   orchestrating rewinds and clone spawns.</li>
 *   <li><b>Plugin</b> — {@link org.hystuck.HyStuck} registers types and systems at startup.</li>
 * </ul>
 */
package org.hystuck;
