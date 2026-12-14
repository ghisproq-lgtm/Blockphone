package dev.mchandy.api.client;

import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
import org.jetbrains.annotations.ApiStatus;

/**
 * Hier melden Zusatzmods ihre Handy-Apps an. Kommt einmal beim Start des Spiels
 * (nur auf dem Client) auf dem Mod-Bus:
 *
 * <pre>{@code
 * @EventBusSubscriber(modid = "meinaddon", value = Dist.CLIENT)
 * public class MeinAddonClient {
 *     @SubscribeEvent
 *     static void apps(RegisterPhoneAppsEvent event) {
 *         event.register(PhoneApp.builder("meinaddon", "notizen")
 *                 .icon(PhoneIcon.item(Items.WRITABLE_BOOK, PhoneUi.YELLOW))
 *                 .screen(NotizenApp::new)
 *                 .build());
 *     }
 * }
 * }</pre>
 */
public final class RegisterPhoneAppsEvent extends Event implements IModBusEvent {
    @ApiStatus.Internal
    public RegisterPhoneAppsEvent() {}

    public void register(PhoneApp app) {
        PhoneApps.register(app);
    }
}
