package io.github.yarimbyte.kiosk;

import android.app.admin.DeviceAdminReceiver;

/**
 * The component Android knows as the device's owner. An app that is already the owner under a component of its own keeps
 * that name by extending this class: Android does not let an owner be renamed.
 */
public class KioskAdmin extends DeviceAdminReceiver {}
