# 間 Ma

The pause between things. A quiet blocker for apps, sites and installs, made on a Xiaomi phone, for any Android phone from Android 8 up.

## What it does

| Tab | Kanji | Purpose |
|---|---|---|
| Path | 道 | Habit tracker for hard addictions: day count, a daily record of kept and missed days with streaks, metal seals at milestones, urge surfing, slip recovery, a safety plan and crisis help. |
| Apps | 器 | Search or scroll your apps, tap to let one rest. Opening it shows a calm screen with a verse. |
| Sites | 門 | Type `youtube` or `youtube.com`. Ma checks the site exists, shows its icon and name, and closes the door. |
| Installs | 関 | Search Google Play inside Ma and choose apps by their icon, so they are kept by their exact id, not a typed name. On a store's install page for one of them, Ma steps back once; searching and browsing the store stay free. If one gets in anyway it stays closed and Ma asks Android to remove it. |
| Seal | 印 | A PIN that guards opening anything again. Write your own, or seal with a hidden random one. |

## How it works

- **Guard** (`guard/GuardService.kt`): an AccessibilityService. It watches which app is in front and reads store install pages for refused names. Browsers are never touched: closed sites are refused in DNS by the shield, so they simply fail to load and the browser stays usable. It draws its overlay as `TYPE_ACCESSIBILITY_OVERLAY`.
- **Shield** (`shield/ShieldVpnService.kt`): a local VPN that carries only DNS. Blocked names get NXDOMAIN; everything else goes to your network's own resolver. Web traffic never enters the tunnel.
- **Seal** (`security/PinVault.kt`): PBKDF2-HMAC-SHA256, 210,000 rounds, random salt, hash encrypted with an Android Keystore key. Five free tries, then growing pauses. If the PIN is lost, "Ask for the key" opens the seal after 6, 24 or 72 hours.
- **Veil** (`data/Veil.kt`): explicit apps, sites and installs can be blocked without ever being shown again. Only an HMAC-SHA256 fingerprint is stored (random key in the no-backup folder), so no list can reveal them. The block screen says only "Not here." and offers no way through. Lift a veil in Seal by typing the exact name.
- **App locks**: hold an app in Apps to choose several, then give them all one lock: Resting (pause, or the seal), My PIN (a PIN you know), Unknown PIN (drawn by Ma, shown once to hand to someone, or never), Closed (no way through), or Veiled. The two app PINs live in their own slots (`security/PinVault.kt`, `PinSlot`), each with its own wrong-try pauses, and never open Ma itself. Stricter is free; loosening or freeing asks for the seal.
- **Keep Ma in place** (`guard/SelfGuard.kt`, Seal tab): Ma becomes a device admin with no policies, so Android refuses to uninstall it, and the guard turns back any screen that would uninstall, force stop, clear or deactivate Ma or switch off its guard. Turning it off asks for the seal and releases the admin. Safe mode, a factory reset or a computer with adb can still remove it.
- **Timed locks**: any lock (Resting, My PIN, Unknown PIN, Closed) can last for good or end after 1 day, 1 week, 2 weeks, 1 month or on a chosen date, then the apps are free again. Ending one sooner asks for the seal; a lock that ends while holding firm waits for the hold to end.
- **Hold firm** (Seal tab): a promise with a clock, 1 hour to 3 days. Until it ends nothing opens: block screens show no way through, every seal-guarded change is refused, the lost-PIN key waits, and open allowances end at once. It can be lengthened, never shortened (`PinVault.holdFirm`).
- **Guard watch**: if the accessibility guard is switched off (HyperOS sometimes does this itself), a notification says so (`guard/GuardWatch.kt`), checked when the guard stops, at boot and with each Path alarm.
- **A quiet web**: sends the shield's DNS questions to Cloudflare's family resolver (1.1.1.3), which answers 0.0.0.0 for adult and malware domains. Looking up a site first asks that resolver; if it is flagged, Ma veils it at once and shows only "Closed, and out of sight." Nothing about it is fetched, named or described.
- **Path, without categories**: a path has the person's own name for it (a poetic line or private key), a sign from nature (道 月 山 水 灯 竹 松 石 風 空 朝 雪) and a mode: "Days away from it" (a slip restarts the run) or "Days I stay" (hard days are noted, never reset, help is one tap away). Nothing on screen says what it is about.
- **Icon**: 間 drawn from Zen Old Mincho, the gate in ink and the sun inside it in vermilion. Ma means the space between: the pause between an urge and what you do.
- **Record** (`path/Record.kt`): "I keep today" marks a day. A month calendar shows every day as kept, not kept or began again; past days can be marked if forgotten. Streak, best run, totals and the last 30 days. The evening reminder stays silent once every path is kept.
- **Path** (`path/`): based on relapse prevention research. A slip resets only the current run: seals (earned by the longest run), total days kept and the longest run stay, to avoid the shame spiral that turns a lapse into a relapse. Urge surfing with paced breathing (in 4, out 6), HALT tagging (hungry, angry, lonely, tired) that surfaces patterns, if-then plans, and for suicidal thoughts a personal safety plan, saved contacts, 112 and findahelpline.com. Seals: bronze 1, 3, 7 days; silver 14, 30, 60; gold 90, 180, 365; jade every year after. Notifications never name the habit.
- **Data**: Room (SQLite) and DataStore, all on the phone. No accounts, no server, no analytics. Backups are disabled.

## Install on the phone

1. Send `Ma-1.8.apk` to yourself on WhatsApp **as a Document** (or Telegram, or Google Drive).
2. Tap it on the phone, allow "install unknown apps" for WhatsApp, then Install. If Play Protect warns, choose More details, Install anyway.
3. Open Ma and follow the setup checklist. For the Accessibility switch, if it is grey: Settings, Apps, Ma, the three dots at the top, **Allow restricted settings**.

Updates: build again and send the new APK. It installs over the old one and keeps your lists, as long as `keystore/ma-release.jks` is kept safe.

## Build

```
./gradlew :app:assembleRelease      # app/build/outputs/apk/release/app-release.apk
./gradlew :app:testDebugUnitTest    # logic tests, and screen previews in app/build/previews
```

Needs the Android SDK at `~/Android/Sdk` (set in `local.properties`) and `keystore.properties` for signing.

## Fonts

Zen Old Mincho and Zen Kaku Gothic New (Yoshimichi Ohira) and JetBrains Mono, all SIL Open Font License, subset to Latin, Cyrillic, kana and the kanji Ma uses.
