package dev.blockphone.client.render;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

/**
 * Gibt der Handy-Kamera unter Iris eine eigene Shader-Pipeline. Viele Shader rechnen mit dem vorigen Bild
 * (Schatten, Bewegungsunschaerfe, Wasser). Ohne eigene Pipeline kaeme das abwechselnd von der Handy-Kamera und
 * von der normalen Ansicht. Iris ist nicht Pflicht, deshalb Zugriff ueber Reflection. Passt etwas nicht mehr,
 * schaltet sich nur dieser Schutz aus.
 */
public final class IrisCameraGuard {
    private IrisCameraGuard() {}

    private static boolean ready, broken;
    private static Method getManager, destroy;
    private static Field managerMap, managerPipeline, levelPipeline;

    /** Eigene Pipelines der Handy-Kamera, je Dimension. */
    private static final Map<Object, Object> CAMERA = new HashMap<>();
    private static Object lastMain;

    private static boolean swapped;
    private static Object manager, savedMap, savedPipeline, savedLevelPipeline;

    /** Vor dem Weltdurchgang der Handy-Kamera. */
    public static void begin(Minecraft mc) {
        if (Boolean.getBoolean("blockphone.test.noIrisGuard")) return; // @dev-line
        if (!init()) return;
        try {
            Object m = getManager.invoke(null);
            if (m == null) return;
            Object main = managerPipeline.get(m);
            // Shader neu geladen oder Dimension gewechselt: alte Kamera-Pipelines passen nicht mehr
            if (main != lastMain) {
                release();
                lastMain = main;
            }
            manager = m;
            savedMap = managerMap.get(m);
            savedPipeline = main;
            savedLevelPipeline = levelPipeline.get(mc.levelRenderer);
            managerMap.set(m, CAMERA);
            swapped = true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            fail(e);
        }
    }

    /** Nach dem Weltdurchgang: alles wieder auf die normale Ansicht stellen. */
    public static void end(Minecraft mc) {
        if (!swapped) return;
        swapped = false;
        try {
            managerMap.set(manager, savedMap);
            managerPipeline.set(manager, savedPipeline);
            levelPipeline.set(mc.levelRenderer, savedLevelPipeline);
        } catch (ReflectiveOperationException | RuntimeException e) {
            fail(e);
        } finally {
            manager = savedMap = savedPipeline = savedLevelPipeline = null;
        }
    }

    /** Grafikspeicher der Kamera-Pipelines freigeben (Anruf vorbei, Welt verlassen, Shader gewechselt). */
    public static void release() {
        if (CAMERA.isEmpty() || swapped) return;
        for (Object pipeline : CAMERA.values()) {
            try {
                destroy.invoke(pipeline);
            } catch (ReflectiveOperationException | RuntimeException e) {
                LogUtils.getLogger().warn("Blockphone: could not free the phone camera shader pipeline", e);
            }
        }
        CAMERA.clear();
        lastMain = null;
    }

    private static boolean init() {
        if (ready) return true;
        if (broken) return false;
        try {
            Class<?> iris = Class.forName("net.irisshaders.iris.Iris", false, IrisCameraGuard.class.getClassLoader());
            Class<?> managerClass = Class.forName("net.irisshaders.iris.pipeline.PipelineManager", false, iris.getClassLoader());
            Class<?> pipelineClass = Class.forName("net.irisshaders.iris.pipeline.WorldRenderingPipeline", false, iris.getClassLoader());
            getManager = iris.getMethod("getPipelineManager");
            destroy = pipelineClass.getMethod("destroy");
            managerMap = open(managerClass.getDeclaredField("pipelinesPerDimension"));
            managerPipeline = open(managerClass.getDeclaredField("pipeline"));
            for (Field f : net.minecraft.client.renderer.LevelRenderer.class.getDeclaredFields()) {
                if (f.getType() == pipelineClass) levelPipeline = open(f);
            }
            if (levelPipeline == null) throw new NoSuchFieldException("LevelRenderer pipeline");
            ready = true;
            return true;
        } catch (ClassNotFoundException e) {
            broken = true; // kein Iris installiert
            return false;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            fail(e);
            return false;
        }
    }

    private static Field open(Field f) {
        f.setAccessible(true);
        return f;
    }

    private static void fail(Throwable e) {
        broken = true;
        ready = false;
        LogUtils.getLogger().warn("Blockphone: this Iris version is not supported by the phone camera, shaders may flicker during video calls", e);
    }
}
