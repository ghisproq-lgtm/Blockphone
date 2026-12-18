package dev.blockphone.api.client;

import org.jetbrains.annotations.ApiStatus;

/** Registrierung ueber den Fabric-Entrypoint blockphone:apps. */
public final class RegisterPhoneAppsEvent {
    @ApiStatus.Internal
    public RegisterPhoneAppsEvent() {}

    public void register(PhoneApp app) {
        PhoneApps.register(app);
    }
}
