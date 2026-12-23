//? if >=26.4 {
/*package dev.blockphone.client.render;

import dev.blockphone.client.SelfieCamera;
import com.mojang.logging.LogUtils;
import dev.blockphone.Platform;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.joml.Vector3d;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/^*
 * Sodium merkt sich, welche Chunks die Kamera sieht, und geht dabei von nur einer Kamera aus. Ohne das hier zeichnet es
 * nach jedem Bild der Handy-Kamera die normale Ansicht mit deren Chunks: Die halbe Welt fehlt kurz, es flackert.
 * Sodium ist nicht Pflicht, deshalb Zugriff ueber Reflection. Passt ein Feld nicht mehr, bleibt nur dieser Schutz aus.
 ^/
public final class SodiumCameraGuard {
    private SodiumCameraGuard() {}

    private static final Map<String, Field> FIELDS = new HashMap<>();
    private static boolean broken;

    private static Object taskLists, fog;
    private static Vector3d cameraPos;
    private static Matrix4f cullMatrix;
    private static double pitch, yaw;
    private static boolean savedWorld, savedSections;

    /^* So viele Kamerabilder duerfen vergehen, bis jeder Eingriff einmal gelaufen sein muss (einzelne Bilder ueberspringt Minecraft). ^/
    private static final int CHECK_PASSES = 20;
    /^* Eingriffe der Sodium-Mixins, die noch nie gelaufen sind. Im Kamerabild ruft Sodium jede dieser Methoden auf. ^/
    private static final Set<String> MISSING = new TreeSet<>(List.of("setupTerrain", "prepareRenderTrees", "notifyChangedCamera",
            "processGFNIMovement", "finalizeRenderLists", "finalizeRenderLists (direct)"));
    private static int passes;
    private static boolean checked;

    /^* true, waehrend Sodium fuer die Handy-Kamera arbeitet und nichts Gemerktes anfassen darf. ^/
    public static boolean active() {
        if (Boolean.getBoolean("blockphone.test.noSodiumGuard")) return false; // @dev-line
        return !broken && SelfieCamera.isRendering();
    }

    /^* Vor Sodiums Methoden, die Gemerktes aendern: true, wenn sie im Kamerabild ausfallen sollen. ^/
    public static boolean keepMainView(String method) {
        ran(method);
        return active();
    }

    /^* true, wenn Sodium die Chunk-Liste direkt berechnen soll. ^/
    public static boolean direct() {
        ran("finalizeRenderLists (direct)");
        return active();
    }

    private static void ran(String hook) {
        if (!checked && SelfieCamera.isRendering()) MISSING.remove(hook);
    }

    /^*
     * Nach jedem fertigen Kamerabild. Die Mixins haben require = 0: Benennt Sodium eine Methode um, faellt der Eingriff
     * still aus. Deshalb einmal warnen, wenn einer nach mehreren Bildern nie gelaufen ist.
     ^/
    public static void afterPass(Minecraft mc) {
        if (checked) return;
        if (broken || MISSING.isEmpty() || !Platform.loaded("sodium")) {
            checked = true; // schon gewarnt, alles in Ordnung oder kein Sodium
            return;
        }
        // Mit festgehaltenem Sichtbereich (Debug-Taste) baut Sodium keine Listen
        if (mc.gameRenderer.mainCamera().getCapturedFrustum() != null || ++passes < CHECK_PASSES) return;
        checked = true;
        LogUtils.getLogger().warn("Blockphone: this Sodium version is not fully supported by the phone camera, the world may flicker during video calls. Hooks that never ran: {}",
                String.join(", ", MISSING));
    }

    public static void beforeTerrain(Object world) {
        ran("setupTerrain");
        savedWorld = false;
        if (!active()) return;
        try {
            Vector3d pos = (Vector3d) field(world, "lastCameraPos").get(world);
            Matrix4f matrix = (Matrix4f) field(world, "cullMatrix").get(world);
            cameraPos = pos == null ? null : new Vector3d(pos);
            cullMatrix = matrix == null ? null : new Matrix4f(matrix);
            pitch = field(world, "lastCameraPitch").getDouble(world);
            yaw = field(world, "lastCameraYaw").getDouble(world);
            fog = field(world, "lastFogParameters").get(world);
            savedWorld = true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            fail(e);
        }
    }

    public static void afterTerrain(Object world) {
        if (!savedWorld) return;
        savedWorld = false;
        try {
            field(world, "lastCameraPos").set(world, cameraPos);
            field(world, "cullMatrix").set(world, cullMatrix);
            field(world, "lastCameraPitch").setDouble(world, pitch);
            field(world, "lastCameraYaw").setDouble(world, yaw);
            field(world, "lastFogParameters").set(world, fog);
        } catch (ReflectiveOperationException | RuntimeException e) {
            fail(e);
        }
        fog = null;
    }

    public static void beforeLists(Object sections) {
        ran("finalizeRenderLists");
        savedSections = false;
        if (!active()) return;
        try {
            taskLists = field(sections, "taskLists").get(sections);
            field(sections, "needsRenderListUpdate");
            savedSections = true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            fail(e);
        }
    }

    /^* Die normale Ansicht baut ihre Liste im naechsten Bild wieder aus ihren eigenen Daten auf. ^/
    public static void afterLists(Object sections) {
        if (!savedSections) return;
        savedSections = false;
        try {
            field(sections, "taskLists").set(sections, taskLists);
            field(sections, "needsRenderListUpdate").setBoolean(sections, true);
        } catch (ReflectiveOperationException | RuntimeException e) {
            fail(e);
        }
        taskLists = null;
    }

    private static Field field(Object owner, String name) throws NoSuchFieldException {
        Field f = FIELDS.get(name);
        if (f == null) {
            f = owner.getClass().getDeclaredField(name);
            f.setAccessible(true);
            FIELDS.put(name, f);
        }
        return f;
    }

    private static void fail(Exception e) {
        broken = true;
        LogUtils.getLogger().warn("Blockphone: this Sodium version is not supported by the phone camera, the world may flicker during video calls", e);
    }
}
*///?}
