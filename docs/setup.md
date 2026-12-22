# Setting it up, step by step

[🇹🇷 Türkçe](setup.tr.md) · [Back to the README](../README.md)

For someone who has never done this. No code is needed: the steps use the ready-made sample app, a home screen with a
face that tells the time and the battery when asked, and the apps that may open. Allow about half an hour.

**Read this first:** the device is reset at the start, and everything on it is deleted. Do not use the phone you need
every day.

## Which devices

| Device | Works? |
|---|---|
| Android tablet, Android 9 or newer | Yes. Tried on a Galaxy Tab S9 FE+ with Android 16 |
| Android phone, Android 9 or newer | The same steps; not tried. Calls ring only if you let the phone app in, see [More apps](#more-apps) |
| Android TV, Fire tablet, other Android devices | Not tried. The check in step 4 says whether the device can do it at all |
| Android 8 or older | No |
| iPhone and iPad | No. Look for "Guided Access" in their settings |

You also need a Windows, Mac or Linux computer and a USB cable that carries data. Many cables only charge.

## 1. Reset the device

1. Copy your photos and files to another place.
2. Remove your accounts in Settings > Accounts. Otherwise the device asks for the old password after the reset.
3. Open Settings, search for "reset" and choose **Factory data reset**. On Samsung it is under General management > Reset.
4. When the device starts again, connect it to Wi-Fi. **Add no Google, Samsung or other account and no screen lock**: choose
   Skip. Android refuses step 6 on a device with an account. You can add them after step 7.

## 2. Turn on USB debugging

This lets the computer send commands to the device.

1. Find the **Build number** and tap it seven times, until the device says you are a developer:

| Brand | Where it is |
|---|---|
| Samsung | Settings > About phone or About tablet > Software information |
| Google Pixel and most others | Settings > About phone or About tablet |
| Xiaomi | Settings > About phone; tap the OS or MIUI version instead |
| Not there | Search for "build" in the settings |

2. Go back and open **Developer options**. It is at the bottom of the settings or under System.
3. Turn on **USB debugging**.

Greyed out on a Samsung? Turn off Settings > Security and privacy > **Auto Blocker**, then try again.

## 3. Get the computer ready

1. Download [Android's platform tools](https://developer.android.com/tools/releases/platform-tools) for your computer and
   unpack the zip file.
2. Download `haze-kiosk-sample-0.1.0.apk` from the [release page](https://github.com/yarimbyte/haze-kiosk/releases) and put it
   into the unpacked `platform-tools` folder, next to `adb`.
3. Open a terminal in that folder. On Windows: open the folder, click the address bar, type `powershell` and press Enter.

The commands below begin with `adb`. **In PowerShell write `.\adb`, on a Mac or Linux `./adb`.**

## 4. Connect

1. Connect the device with the cable and unlock its screen.
2. It asks "Allow USB debugging?". Tick **Always allow from this computer** and choose Allow.
3. Check the connection. A line that ends in `device` is right:

```sh
adb devices
```

4. Check that the device can be locked. The answer must be `true`; `false` means it cannot, and
   nothing further will work:

```sh
adb shell pm has-feature android.software.device_admin
```

## 5. Install the app

```sh
adb install haze-kiosk-sample-0.1.0.apk
```

The answer is `Success`.

## 6. Give it the right to lock

```sh
adb shell dpm set-device-owner io.github.yarimbyte.kiosk.sample/io.github.yarimbyte.kiosk.KioskAdmin
```

The answer starts with `Success: Device owner set`. This is done once.

## 7. Lock

```sh
adb shell am broadcast -n io.github.yarimbyte.kiosk.sample/io.github.yarimbyte.kiosk.KioskCommandReceiver -a io.github.yarimbyte.kiosk.ON
```

The answer contains `owner=true on=true`. The device now shows the face and the buttons, and nothing else opens. Restart it
once to see the lock come back.

### More apps

The browser, the camera and the settings open from the start. To let others in, first find their package names:

```sh
adb shell pm list packages -3
```

Then lock again with all the names you want, separated by commas and without spaces. The new list replaces the old one:

```sh
adb shell am broadcast -n io.github.yarimbyte.kiosk.sample/io.github.yarimbyte.kiosk.KioskCommandReceiver -a io.github.yarimbyte.kiosk.ON --es allow "com.example.one,com.example.two"
```

On a phone, let the phone app in the same way if it should ring and be used for calls. Its name often contains `dialer`;
the list without `-3` shows it. Try a call before you rely on it.

## Getting out

There is no button for it on the device; that is the point of the lock. The way out is the cable.

### For a while

This opens the device, and the app stays on it. To lock again, repeat step 7:

```sh
adb shell am broadcast -n io.github.yarimbyte.kiosk.sample/io.github.yarimbyte.kiosk.KioskCommandReceiver -a io.github.yarimbyte.kiosk.OFF
```

### For good: remove everything

1. Give the device back. Your files, apps and settings stay:

```sh
adb shell am broadcast -n io.github.yarimbyte.kiosk.sample/io.github.yarimbyte.kiosk.KioskCommandReceiver -a io.github.yarimbyte.kiosk.RELEASE
```

2. Delete the app:

```sh
adb uninstall io.github.yarimbyte.kiosk.sample
```

3. Press the Home button. If the device asks which home screen to use, choose its own, then **Always**.
4. Turn off USB debugging, and Auto Blocker back on if you turned it off.

Nothing of haze-kiosk is left. **Keep this order:** while the lock is on, Android refuses to delete the app and answers
`DELETE_FAILED_APP_PINNED`.

### The computer is gone

Any other computer works. Do steps 3 and 4 there: the question about USB debugging opens while the device is locked too.
Then use the commands above.

### USB debugging is off or the cable does not work

Only a reset is left, and it deletes everything on the device:

1. If the settings are among the buttons, reset it there as in step 1.
2. If not, start **safe mode**: hold the power button, then hold "Power off" on the screen until safe mode is offered. Apps
   you installed do not run there, so the settings should open and the device can be reset. We have not tried this one.
3. If neither works, search the web for your model's name and "recovery mode".

## When a step fails

| What you see | What to do |
|---|---|
| `adb` is not recognised or not found | The terminal is in the wrong folder, or `.\` or `./` is missing before `adb` |
| `adb devices` lists nothing | Try another cable and port. On Windows the maker's [USB driver](https://developer.android.com/studio/run/oem-usb) may be missing |
| `unauthorized` | Unlock the screen and answer the question. If it does not come, unplug the cable and connect it again |
| `already some accounts on the device` | Remove every account in the settings. If it still says so, reset again and add none |
| `already several users` | Remove the other users, the guest and the work profile |
| Step 6 answers anything else than `Success` | The app is not installed, or its name in the command is wrong |
| `DELETE_FAILED_DEVICE_POLICY_MANAGER` when deleting | Android is still letting go of the lock. Wait a few seconds and repeat the command |
| `on=true locked=false` | Press the Home button once |
| `not the device owner` | Step 6 is missing |
| A newer sample does not install | Remove the old one first, as in [For good](#for-good-remove-everything) |
| Xiaomi refuses a command | Turn on "Install via USB" and "USB debugging (Security settings)" in the developer options too |

## With your own app

Add the library as the [README](../README.md#in-your-own-app) shows, then follow the same steps. Use your app's file in step 5,
and write its name instead of `io.github.yarimbyte.kiosk.sample` in every command.
