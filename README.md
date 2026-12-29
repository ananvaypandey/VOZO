<p align="center">
  <img src="docs/images/cover.gif" width="100%" alt="VOZO — Offline, together. A Bluetooth mesh messenger for Android.">
</p>

<p align="center">
  <strong>Android 10+ &nbsp; · &nbsp; v2.2 source &nbsp; · &nbsp; Kotlin + Jetpack Compose &nbsp; · &nbsp; MIT</strong>
</p>
<p align="center">
  <a href="https://play.google.com/store/apps/details?id=com.aistudio.vozo.kdnoqm"><strong>Google Play</strong></a>
  &nbsp; / &nbsp; <a href="#try-it-with-a-friend">Try it</a>
  &nbsp; / &nbsp; <a href="#how-a-note-travels">How it works</a>
  &nbsp; / &nbsp; <a href="#build-from-source">Build</a>
  &nbsp; / &nbsp; <a href="https://github.com/ananvaypandey/VOZO/issues">Report an issue</a>
</p>

**VOZO lets Android phones exchange messages over Bluetooth without Wi-Fi, mobile data, a SIM, or an account.** If your friend is out of range, another phone running VOZO can carry an encrypted copy and pass it on later.

<img src="docs/images/screens.png" width="100%" alt="Three VOZO screens showing nearby friends, a conversation with a photo and voice note, and a mesh map with direct and indirect routes.">

<p align="center">
  <sub>Android preview with sample conversations and routes. The version on Google Play may differ from this branch.</sub>
</p>

## Try it with a friend

<img src="docs/images/features.gif" width="100%" alt="Typing dots, a pair of photos, a voice waveform and a ringing handset illustrate the four ways to connect.">

1. Open the same VOZO build on two phones. Airplane mode works: turn **Bluetooth** back on.
2. Enter the name you want people to see and allow **Nearby devices**. Android 10 and 11 also require location access and location services for scanning.
3. Tap **Mesh**, pick your friend, and send a note. Tap their name to compare their fingerprint with the one on their **Me** screen.
4. Try **+** for a photo or document, **Voice** for a recorded message, or **Call** for a live conversation.

| What you can send | What to expect |
| --- | --- |
| Text | Up to 4,000 characters with delivery receipts |
| Photos and documents | Photos are resized to JPEG. Attachments can be up to 1 MiB each. |
| Voice notes | Record up to 90 seconds. Notes can travel through a relay. |
| Voice calls | Experimental live audio with mute and incoming call alerts. Both people need a working route. |

## How a note travels

**When everyone is connected**, VOZO picks a short path through nearby phones, up to eight Bluetooth hops. The mesh map shows who is directly connected and who is reachable through someone else.

**When the path breaks**, a message can travel across separate encounters:

<img src="docs/images/relay.gif" width="100%" alt="In the morning Mira hands an encrypted message to Aman. Later Aman meets Zoya and delivers it, even though Mira is gone.">

Mira wants to tell Zoya where to meet after class. In the morning, only Aman is nearby. His phone stores an encrypted copy. When he meets Zoya later, her phone can receive it even if Mira has already left.

| Status | Meaning |
| --- | --- |
| **Queued** | Your phone saved the note and is waiting for confirmation. |
| **With relay** | Another phone reported storing an encrypted copy. |
| **Delivered** | A receipt came back from the recipient’s device. This can take longer than the message itself and does not mean it was read. |
| **Expired** | The seven-day retry window closed without a receipt. |

Delivery depends on phones meeting before expiry, with Bluetooth and VOZO running. It is not guaranteed. [Try the three-phone experiment →](docs/field-guide.md)

<details>
<summary><strong>What if my friend isn’t on the map?</strong></summary>

Ask them to tap **Me → Copy my VOZO ID** and share the full `VOZO:` code with you. Open **Chats → + New chat**, paste the ID and tap **Open chat**. An existing conversation works too. Reinstalling or clearing app data changes the ID.

<p align="center">
  <img src="docs/images/message-by-id.png" width="34%" alt="Find a friend by pasting their VOZO ID.">
  &nbsp;&nbsp;
  <img src="docs/images/offline.png" width="34%" alt="An offline chat waiting for a relay.">
</p>
</details>

## Privacy and connectivity

- Bluetooth Low Energy handles discovery. Android L2CAP channels carry the traffic. This is an application-level mesh, not the Bluetooth SIG Mesh profile.
- Messages and attachments are encrypted for the destination. Relays can see routing information, including identifiers. Display names are public and can be copied, so compare fingerprints in person.
- Endpoints keep local history. A relay can store up to 256 encrypted packets or 24 MiB. Copies can remain until expiry. The protocol has no forward secrecy and has not been independently audited.
- Internet access is used for advertising and consent. The Chats banner is hidden offline. The mesh does not use an internet fallback.
- **Me → Leave mesh & close** stops the background service. Force-stopping the app also stops delivery until you open it again.

## Build from source

Use **JDK 17**, **Android SDK 36** and the included Gradle wrapper. Open the repository root in Android Studio or run:

```sh
git clone https://github.com/ananvaypandey/VOZO.git
cd VOZO
./gradlew testDebugUnitTest assembleDebug
```

On Windows, use `.\gradlew.bat testDebugUnitTest assembleDebug`. Install `app/build/outputs/apk/debug/app-debug.apk` on two supported phones. The preview package ends in `.preview` and can coexist with the Play Store app.

The public project defaults to Google demo ad IDs. `./gradlew bundleRelease` produces an unsigned bundle. For your own release, copy [the example configuration](vozo-ads.properties.example) to `vozo-ads.properties`, supply your own IDs, and sign locally. Debug builds always use test ads.

### Inside the project

| Source | Responsibility |
| --- | --- |
| [MeshService](app/src/main/java/app/hopnote/MeshService.kt) | Bluetooth discovery, sockets, relaying and the background service |
| [Protocol](app/src/main/java/app/hopnote/Protocol.kt) · [Courier](app/src/main/java/app/hopnote/Courier.kt) | Routing, framing, encryption and delayed delivery |
| [Phone](app/src/main/java/app/hopnote/Phone.kt) · [Call alerts](app/src/main/java/app/hopnote/CallAlerts.kt) | Live audio and call notifications |
| [Scrapbook](app/src/main/java/app/hopnote/Scrapbook.kt) · [Chat](app/src/main/java/app/hopnote/Chat.kt) · [Call screen](app/src/main/java/app/hopnote/CallPage.kt) | Compose interface |
| [Protocol tests](app/src/test/java/app/hopnote/ProtocolTest.kt) | Multi-hop routes, names, delayed delivery, attachment framing and receipts |

The earlier [phone-to-desktop prototype](legacy/phase-05/) and [development snapshots](snapshots/) are archived separately. They use different transports and are not part of the Android build.

## Contributing

For Bluetooth issues, include phone models, Android versions, app versions, whether the screen was locked, and the last delivery status you saw. Please omit private conversations and VOZO IDs. [Open an issue →](https://github.com/ananvaypandey/VOZO/issues/new)

The illustrations use the bundled [Nunito](Nunito-LICENSE.txt) and [Caveat](Caveat-LICENSE.txt) fonts. With Pillow 13 installed, run `python docs/illustrate.py` followed by `python docs/motion.py` to rebuild the README graphics.

<img src="docs/images/flight.gif" width="100%" alt="See you nearby! A paper plane follows a dotted trail.">

<p align="center">
  <img src="docs/images/icon.png" width="72" alt="VOZO paper plane icon"><br>
  <strong>VOZO · VOIKES Technologies</strong><br>
  <a href="LICENSE">MIT license</a> &nbsp; · &nbsp; <a href="https://www.voikestechnologies.com/">Website</a>
</p>
