/**
 * Zweite Kamera fuer das Handy: alles, was noetig ist, damit die Handy-Kamera die Welt zeichnen kann, ohne die
 * normale Ansicht zu stoeren.
 * <ul>
 *   <li>{@code SelfieCamera} (eine Ebene hoeher): eigenes Bild, eigene Bildgroesse, Durchgang und Zuruecksetzen.</li>
 *   <li>{@link dev.blockphone.client.render.SodiumCameraGuard}: eigene Chunk-Liste unter Sodium.</li>
 *   <li>{@link dev.blockphone.client.render.IrisCameraGuard}: eigene Shader-Pipeline unter Iris.</li>
 * </ul>
 * Sodium und Iris sind freiwillig. Beide Klassen greifen ueber Reflection zu und schalten sich bei einer
 * unpassenden Version mit einer Warnung im Log selbst aus.
 */
package dev.blockphone.client.render;
