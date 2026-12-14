package com.rieno.gadgetsandgizmos.content.shipmap;

/** Per-controller preference, persisted alongside its SCM settings. */
public interface ShipMapSettings {
    boolean xaeroMapVisible();
    void xaeroMapVisible(boolean visible);
}
