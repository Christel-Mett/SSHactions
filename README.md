# SSH actions

SSH actions runs commands on your own servers and devices with a single tap.
You set up a command once as an "action"; tapping it connects via SSH,
runs the command and shows whether it succeeded.

<p>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="200" alt="Hosts">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="200" alt="actions">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="200" alt="Open group">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="200" alt="New action">
</p>

## Features

- Run a command on a host with one tap. The result is shown on the action:
  "OK", or an error with the exit code and the last line of the error output.
  SSH actions is a remote trigger, not a terminal: normal command output is not shown.
- Hosts with password or key authentication.
- Keys: generate an Ed25519 key in the app, or import a key file
  (OpenSSH, PEM, PKCS#8, PuTTY; Ed25519, ECDSA, RSA). The public key can be
  shared or added to the host from within the app.
- Host key check: the fingerprint is shown and must be confirmed on the first
  connection; a changed host key stops the connection.
- Groups: an action can be in no group, one group or several groups.
  Groups open and close on the start page. Order of groups, actions and
  hosts can be changed by dragging.
- Long-running commands: optional, without time limit; the command keeps
  running on the host if the connection drops.
- A running action can be stopped.
- Optional lock per action: run only after unlocking with fingerprint or PIN.
  Editing hosts and actions always requires unlocking.
- Home screen widgets for single actions: a tap runs the action, with timer,
  result and a button to stop it. Locked actions ask for fingerprint or PIN on every tap.
- A short pop-up message when an action finishes while the app is in the background.
- Backup: export and import of all data, optionally encrypted with a password.
- Color profiles; English and German.

## Requirements

Android 10 or newer.

## Download

- GitHub Releases: <https://github.com/Christel-Mett/SSHactions/releases>
- F-Droid: planned.

Note: F-Droid builds the app itself and signs it with its own key.
The GitHub and F-Droid versions therefore cannot update each other.
To switch, export a backup in the app, uninstall, install the other
version and import the backup.

SHA-256 fingerprint of the signing certificate (GitHub releases):
`EC:A7:D7:22:81:FF:B2:17:1E:9E:21:F2:2C:F4:75:9C:D6:75:EE:A1:7B:B9:C1:BF:C5:C7:71:D8:04:22:F1:F5`

## Permissions

- **Internet**: for the SSH connections to your hosts.
- **Notifications** (Android 13 and newer): Android shows the short pop-up
  message from an app in the background only if notifications are allowed.
  The app itself sends no notifications.
- **Biometrics / fingerprint**: for unlocking with fingerprint or PIN
  (added by the AndroidX Biometric library).
- **Background work** (wake lock, network state, run at startup, foreground service;
  added by the AndroidX WorkManager library): lets an action started from a widget
  finish while the app is not open. The foreground service, with a short
  notification, is only used on Android 10 and 11. An action is never started
  later or after a restart.

## Privacy

- No tracking, no ads, no analytics, no account.
- The app only connects to the hosts you enter.
- Passwords, private keys and commands are stored encrypted on the device
  (AES-256-GCM with a key in the Android Keystore). The private key is never shown.
- App data is excluded from Android cloud backup and device transfer.
- Exported backups contain passwords and private keys only if they are
  encrypted with a backup password (PBKDF2-HMAC-SHA256, AES-256-GCM).
- Screenshots are blocked on screens that show credentials.

## Languages

English, German.

## Building

Requires JDK 17 or newer (the JDK bundled with Android Studio works).

    ./gradlew assembleDebug

The unsigned release build is created with `./gradlew assembleRelease`
(output in `app/build/outputs/apk/release/`).

## Contact

- Bugs and suggestions: [GitHub Issues](https://github.com/Christel-Mett/SSHactions/issues)
  or by email: christel-mett@tutamail.com
- Security issues: please report them privately via GitHub
  ("Security" tab → "Report a vulnerability"), not as a public issue.

## License

SSH actions is free software, licensed under the GNU General Public License,
version 3 or later (GPL-3.0-or-later). See [LICENSE](LICENSE).

Libraries used:

- [JSch](https://github.com/mwiede/jsch) (SSH): BSD and ISC licenses
- [Bouncy Castle](https://www.bouncycastle.org) (Ed25519): MIT license
- AndroidX and Jetpack Compose: Apache License 2.0
- Kotlin and kotlinx libraries: Apache License 2.0

The full list with license texts is shown in the app under
About → Open source licenses.

## Development

This app was developed with the help of Claude Code, an AI coding assistant.
The author planned the features and tested every change on a real device.
