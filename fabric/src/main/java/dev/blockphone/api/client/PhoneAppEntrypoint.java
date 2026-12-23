package dev.blockphone.api.client;

/** Nur Client: typisierter Fabric-Entrypoint fuer die einmalige App-Anmeldung. */
@FunctionalInterface
public interface PhoneAppEntrypoint {
    void registerApps(RegisterPhoneAppsEvent event);
}
