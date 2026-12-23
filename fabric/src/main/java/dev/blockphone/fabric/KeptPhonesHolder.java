package dev.blockphone.fabric;

/** Stellt voruebergehend entnommene Handys wieder her, falls eine andere Mod dropAll() abbricht. */
public interface KeptPhonesHolder {
    void blockphone$flushKeptPhones();
}
