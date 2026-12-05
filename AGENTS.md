# SSH actions – Projektdoku für Entwickler und KI-Werkzeuge

Android-App, die per Fingertipp Befehle über SSH auf eigenen Servern ausführt. Diese Datei beschreibt Aufbau,
Entscheidungen und Regeln des Projekts. Sprache der Doku: Deutsch; Oberfläche der App: Englisch (Standard) und Deutsch.

## Regeln für Änderungen
- Room: Datenbank ist aktuell Version 9 (Migrationen 1→2 bis 8→9 vorhanden). Jede Schemaänderung bekommt
  eine neue Version mit Migration, die nächste ist 10. Nie destruktive Migration – in der App sind echte Daten.
  Room schreibt beim Bauen das Schema je Version nach app/schemas/ (exportSchema = true, KSP-Argument
  room.schemaLocation in app/build.gradle.kts; vorhanden ab Version 8). Die neue JSON-Datei immer mitcommitten.
- Passwörter und Befehle nie ins Log schreiben.
- Export-Format muss bei späteren Datenbankänderungen erweitert werden.
- Diese Datei enthält Versionsnummern (AGP, Kotlin, Room, KSP, Bibliotheken, Datenbank- und Sicherungsformat-Version).
  Bei jedem Update bzw. jeder Änderung die Angaben hier mitändern. Bei JSch, Bouncy Castle oder Glance auch die
  Lizenztexte unter app/config/licenses/ prüfen.

## Projekt
- Paket (namespace) de.mymadworld.sshactions, Kotlin + Jetpack Compose, minSdk 29.
- Paketkennung: Release de.mymadworld.sshactions („SSH actions“), Debug de.mymadworld.sshactions.debug
  („SSH actions debug“, app_name in app/src/debug/res/values/strings.xml; versionName mit "-debug").
  Beide können nebeneinander installiert sein. Die Activity-Klasse heißt immer de.mymadworld.sshactions.MainActivity,
  z. B. adb shell am start -n de.mymadworld.sshactions.debug/de.mymadworld.sshactions.MainActivity.
- Debug-Version hat ein blaues Icon aus app/src/debug/res, Release-Icon bleibt braun aus app/src/main/res.
- AGP 9.5.2 mit eingebautem Kotlin (kein kotlin-android-Plugin), Kotlin 2.4.21
  (per buildscript-classpath in build.gradle.kts des Projekts gehoben, Compose-Compiler-Plugin folgt der Kotlin-Version).
- Abhängigkeiten in gradle/libs.versions.toml und app/build.gradle.kts.
- Harmlose Warnungen: "platform(libs.androidx.compose.bom) is declared multiple times", setPassword in SshRunner veraltet,
  prefs.edit() (KTX-Vorschlag), POST_NOTIFICATIONS API-33-Hinweis.
- Entwickelt und getestet wird mit der Debug-Version (Shift+F10). Daten bleiben dabei erhalten. Umzug zwischen den
  Apps per verschlüsselter Sicherung (unabhängig von Paketkennung und Gerät).
- APK-Name: in app/build.gradle.kts base { archivesName = "SSHactions-${android.defaultConfig.versionName}" },
  z. B. SSHactions-1.0-release.apk bzw. SSHactions-1.0-debug.apk.

## Release
- Signiert wird ausschließlich über den Android-Studio-Assistenten (Build → Generate Signed App Bundle or APK).
  Signaturschlüssel und Passwörter liegen nie im Repository.
  Bewusst KEINE signingConfig in build.gradle.kts und keine keystore.properties – nichts davon vorschlagen oder anlegen.
- Vor jeder neuen Release-Version versionCode in app/build.gradle.kts erhöhen und versionName anpassen.
- R8 im Release aktiv und getestet (Import/Export, SSH mit Passwort und Schlüssel, Host-Key, Sperre). Bewusst
  eingeschränkt: optimization { enable = true; packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**") }.
  JSch und Bouncy Castle (laden Klassen zur Laufzeit) sowie der App-Code werden nicht optimiert, daher für sie keine
  eigenen Keep-Regeln nötig. Nicht ausweiten ohne Rücksprache.
  Eine Keep-Regel in app/src/main/keepRules/rules.keep: -keepnames class **Kt__* (Kotlin-Mehrdatei-Klassen erben
  package-privat voneinander; R8 hatte in 1.1 eine davon in ein anderes Paket verschoben → IllegalAccessError beim Start).
- Vor jedem signierten Release-Build: unsignierte Release-APK bauen (Build Variants: release, Build → Generate App
  Bundles or APKs → Generate APKs) und prüfen:
  python3 tools/check_dex_access.py app/build/outputs/apk/release/SSHactions-<versionName>-release-unsigned.apk
  Meldet Klassen, deren Oberklasse/Interface package-privat in einem anderen Paket liegt (IllegalAccessError zur
  Laufzeit). Nur Python-Standardbibliothek, kein Android SDK nötig. Danach Build Variants wieder auf debug.
- Baseline Profile verworfen: Ruckeln trat nur einmal in der Debug-Version auf, Release läuft flüssig, Compose bringt
  eigene Profile mit, möglicher Ärger mit reproduzierbaren Builds bei F-Droid. Notlösung bei Ruckeln:
  adb shell cmd package compile -m speed-profile -f de.mymadworld.sshactions
- F-Droid: Die App wird von F-Droid selbst gebaut und mit dem F-Droid-Schlüssel signiert (bewusst keine
  reproduzierbaren Builds). GitHub-APK und F-Droid-APK lassen sich daher nicht gegenseitig aktualisieren (steht im README).

## Entscheidungen
- Anmeldung: Passwort oder Schlüssel (hosts.authType "PASSWORD"/"KEY"). Privater Schlüssel in hosts.privateKeyEncrypted
  (Geräteschlüssel, wie das Passwort), öffentlicher in hosts.publicKey (Klartext). Bei "KEY" nur Anmeldung per Schlüssel,
  kein Rückfall aufs Passwort; das Passwort dient dann nur zum Übertragen des Schlüssels. Privater Schlüssel wird nie angezeigt.
- Schlüssel (ssh/SshKeys): Erzeugen nur Ed25519, Kommentar "SSH actions". Gespeichert immer im OpenSSH-Format
  (writeOpenSSHv1PrivateKey; das alte PEM-Format kann JSch für Ed25519 nicht schreiben). Import: OpenSSH, PEM, PKCS#8,
  PuTTY (Ed25519, ECDSA, RSA), ggf. Passphrase einmalig; danach ohne Passphrase gespeichert, Kommentar bleibt.
- Room 2.8.5 (KSP 2.3.12). lifecycle-viewmodel-compose 2.11.0, navigation-compose 2.10.2.
- biometric 1.1.0, fragment 1.9.1 (bewusst festgelegt, sonst kommt eine alte Fragment-Version mit).
- Widgets: Glance (androidx.glance:glance-appwidget) 1.2.0, WorkManager (androidx.work:work-runtime-ktx) 2.12.0
  (ausdrücklich eingetragen, Glance bringt sonst 2.7.1 mit). Glance bringt u. a. datastore 1.0.0, core-remoteviews 1.1.0
  und glance-appwidget-external-protobuf (BSD-3-Clause) mit.
- Verschlüsselung: eigener CryptoManager mit Android Keystore, AES-256-GCM (Passwort und Befehl).
- Keine material-icons-Abhängigkeit; Pfeile, Plus, X und Haken werden per Canvas gezeichnet.
- SSH: JSch-Fork com.github.mwiede:jsch 2.28.7. Dazu Bouncy Castle org.bouncycastle:bcprov-jdk18on 1.86
  (Bouncy Castle Licence = MIT), weil JSch Ed25519 auf Android nur damit kann (sein Java-15-Teil wird auf Android
  nicht genutzt); JSch lädt die Klassen zur Laufzeit (com.jcraft.jsch.bc.*).
- Sicherung (data/backup): Format in BackupExporter (format "sshactions-backup", formatVersion 4; Kopf mit encrypted,
  createdAt, appVersion; data mit settings, hosts, groups, actions, members; ids gelten nur innerhalb der Datei).
  Verschlüsselt (BackupCrypto): PBKDF2WithHmacSHA256, 600.000 Iterationen, Salt 16 Byte, AES-256-GCM, IV 12 Byte,
  Kopf als AAD in der Prüfsumme. Passwörter nur in verschlüsselten Sicherungen; Export-Passwort mindestens 8 Zeichen.
  Neue Datenbankfelder gehören ins Format; bei Änderungen am Aufbau formatVersion erhöhen, ältere Versionen weiter lesen.
  Version 1 = ohne Schlüssel; Version 2 = publicKey immer, privateKey nur in verschlüsselten Sicherungen;
  Version 3 = actions mit longRunning (timeoutSeconds ist seitdem der Verbindungs-Timeout);
  Version 4 = actions mit uuid (feste Kennung, bleibt beim Import erhalten; fehlt, ungültig oder in der Datei doppelt
  → neue uuid). Beim Hinzufügen füllt ein Import auch einen fehlenden Schlüssel; Hinweis am Ende getrennt für fehlende Passwörter und Schlüssel.
- Einstellungen in der Sicherung über AppSettings.backupValues()/restore(); neue Einstellung (z. B. Sprache) dort ergänzen.
- Autofill: Passwortfelder per contentType gekennzeichnet (Export NewPassword, Import Password). Vorschlag des
  Passwort-Managers funktioniert; eine Speichern-Abfrage nach dem Export erscheint nicht (vermutlich FLAG_SECURE), akzeptiert.
- Lizenz der App: GPL-3.0-or-later. Alle Abhängigkeiten sind vereinbar (Apache-2.0; JSch: BSD und ISC; Bouncy Castle: MIT;
  protobuf in Glance: BSD-3-Clause).
  Neue Bibliotheken vorher auf GPL-3-Verträglichkeit prüfen.
- AboutLibraries 15.3.0 nur als Gradle-Plugin (com.mikepenz.aboutlibraries.plugin.android): erzeugt beim Bauen
  res/raw/aboutlibraries.json. Keine AboutLibraries-Bibliothek in der App, Anzeige selbst gebaut (org.json).
  Debug-Werkzeuge und BOMs stehen mit in der Liste (bewusst nicht gefiltert).
  offlineMode = true wegen F-Droid (kein Netzzugriff beim Bauen). Lizenztexte daher selbst unter app/config/licenses/
  (configPath = file("config"), relativ zum Modul), je Datei hash/name/url/content; hash = Lizenzschlüssel aus der
  erzeugten aboutlibraries.json. Texte unverändert aus den Quellen: Apache-2.0 von spdx.org; JSch 2.28.7 aus
  github.com/mwiede/jsch (Tag jsch-2.28.7): ISC = LICENSE.jBCrypt.txt, BSD = LICENSE.txt und LICENSE.JZlib.txt;
  Bouncy Castle 1.86 aus github.com/bcgit/bc-java (Tag r1rv86) LICENSE.md; BSD-3-Clause = LICENSE.txt aus
  glance-appwidget-external-protobuf-1.2.0.jar (META-INF/androidx/glance/glance-appwidget-external-protobuf/).
  Bei Versionswechsel Texte prüfen.
- Manifest: INTERNET und POST_NOTIFICATIONS. Über Bibliotheken kommen dazu: USE_BIOMETRIC/USE_FINGERPRINT (biometric),
  WAKE_LOCK, ACCESS_NETWORK_STATE, RECEIVE_BOOT_COMPLETED, FOREGROUND_SERVICE (WorkManager); im README unter Permissions.
- "action" wird in der ganzen App klein geschrieben (Markenzeichen, wie im App-Namen "SSH actions").
- Alle Texte in strings.xml, keine Texte fest im Code: res/values = Englisch (Standard), res/values-de = Deutsch.
  Neue Texte immer in BEIDEN Dateien (gleiche ID). app_name sowie "Deutsch"/"English" nur in values (translatable="false").
  "action" immer klein. Einzahl/Mehrzahl als <plurals> (actions_count, hosts_count, groups_count; Aufzählung counts_summary).
  Absätze mit \n\n, Text zwischen Backticks (`sudo`) erscheint in Festbreitenschrift. Deutsch „…“, Englisch “…” und ’
  (brauchen kein Schützen). Gemeinsame IDs common_* (save, cancel, delete, ok, yes, no, show, hide), form_label, version.
  Vorlese-Texte für Bedienungshilfen in cd_* (Zurück, Menü, Formularkopf, Plus-Knöpfe, Ausführen/Bearbeiten,
  Auf-/Zuklappen); langes Drücken = Bearbeiten für TalkBack über ui/Accessibility editOnLongPress.
- Englische Begriffe: authentication (statt sign in; im Fließtext auch „log in“), host key, fingerprint, private/public
  key, passphrase, „Add key to host“, laufende action „Stop“/„Stopped“, Häkchen „Runtime >3 min. No time limit.“.
- Bewusst nicht übersetzt: stderr des Hosts in „Exit-Code n: …“, JSch-Text in „Verbindung fehlgeschlagen (…)“,
  Bibliotheks- und Lizenztexte (AboutLibraries), Texte von Android selbst (Entsperrabfrage), Name „Christel-Mett“.
- Sprachauswahl (ui/settings/AppLanguage, AppSettings): Systemsprache / Deutsch / English, gespeichert als "system"/"de"/"en"
  (SharedPreferences "app", Schlüssel "language", auch in der Sicherung). Ab Android 13 über LocaleManager
  (res/xml/locales_config.xml, im Manifest localeConfig; auch in den Android-Einstellungen der App änderbar, beim Start
  von dort gelesen). Bis Android 12 eigene Lösung: AppSettings.wrapLanguage in attachBaseContext von MainActivity, UnlockActivity und
  SshActionsApp (Application, im Manifest), Wechsel per recreate(). Keine AppCompat-Bibliothek
  (androidx.appcompat kommt transitiv über biometric mit, wir nutzen es selbst nicht).
- Systemschrift, keine eigene Schrift. Kein Dunkelmodus. Keine automatischen Android-Systemfarben (Material You);
  eigene, wählbare Farbprofile sind ausdrücklich gewünscht.
- Android-Navigationsleiste unten bleibt hell.
- Rückmeldung im Hintergrund per Toast, keine Benachrichtigungen (einzige Ausnahme: Widget-Ausführung auf
  Android 10/11, siehe Widgets).

## Design
- Farben nie fest im Code, nur über Rollen: AppTheme.colors.background, frame, surface, headerText, accent, saveButton,
  success, textDark, textMuted, error, errorMuted, disabled (ui/theme/ColorProfile.kt). Grundfarben in ui/theme/Color.kt.
  In Canvas/drawBehind die Farbe vorher in eine Variable holen. Die Android-Bausteine bekommen ihre Farben aus dem Profil (Theme.kt).
- Farbprofile (enum ColorProfile, gespeichert wird der Name, daher nie umbenennen); Standard Grau (ColorProfile.DEFAULT):
  Braun: Khaki #B5A987, Braun #867033, Beige #D2C9AE, Pfeile PfeilGruen #00E100, OK ErfolgGruen #2E7D32, Text schwach #4A3F22
  Grün:  Salbei #9FB28B, Olivgruen #5F8039, Lindgruen #C1CFB1, Pfeile/OK Tannengruen #0D5A48, Text schwach #374725
  Blau:  Taubenblau #9DACBA, Stahlblau #4E759D, Eisblau #BFCBD6, Pfeile PfeilGruen, OK ErfolgGruen, Text schwach #2F4154
  Grau:  #AAAAAA, #727272, #CACACA, Pfeile PfeilGruen, OK ErfolgGruen, Text schwach #3F3F3F,
         Speichern-Knopf GrauGruen #617562 (Dunkelgrau + 25 % ErfolgGruen, sonst sähe er abgeschaltet aus)
  saveButton (Fläche des Knopfs „Speichern“ in den Formularen) ist in Braun/Grün/Blau gleich frame.
  In allen Profilen gleich: Überschriften Weiss, Text #1C1B1F, Fehler #B3261E, errorMuted Rotbraun #A0403A, disabled Grau #8C8C8C.
- Neues Profil: gleiche Helligkeit wie die Brauntöne (dann stimmen die Kontraste); accent muss sich im Farbton
  vom Profil abheben (deshalb im Grün-Profil Tannengrün statt Neongrün).
- Seitenköpfe (AppHeader, FormHeader) und die Pfeil-Texte daneben komplett klein, auch Substantive („hosts“, „einstellungen“,
  „neuer host“, „gruppe bearbeiten“); Menü ⋮ (eigene IDs menu_*), Knöpfe, Dialogtitel und Abschnitte normal geschrieben.
- AppHeader: "SSH actions" fett 34sp (headerText), darunter Seitenname gesperrt 28sp, gezeichneter Pfeil (accent),
  Streifen 8dp (frame); Abstände über safeDrawing.
- Karten (LabelCard, ActionCard, GroupCard): Fläche surface, Rahmen 6dp frame, Ecken 14dp, Bezeichnung 24sp.
  LabelCard (nur noch Hosts): Bezeichnung mittig.
  ActionCard: links grüner Knopf (drawable/gruener_button.png, 56dp), rechts Bezeichnung und immer vorhandene Hinweiszeile.
  GroupCard: links drei verkleinerte grüne Knöpfe (30dp) im Dreieck auf 56dp, kein eigenes Bild;
  Hinweiszeile „n actions“ bzw. „leer“; rechts gezeichneter Pfeil in frame (zu ▸, offen ▾, dreht sich).
  Leere Gruppe: ausgegraut (alpha 0,45), ohne Pfeil.
- Aufgeklappte actions: leicht eingerückt (28dp statt 10dp), links Baumlinie in frame (4dp, bei 18dp),
  Abzweigung zur Karte; bei der letzten action endet die Linie. Karte sonst unverändert.
- Überblendung zwischen Seiten 700 ms (fadeIn/fadeOut, in MainActivity eingetragen).
  Ausnahme: Gleit-Seiten (slideRoutes in MainActivity: settings, help, about, licenses) mit SwipeBackPage, 250 ms.
- AddButton ("+ Gruppe", "+ action", "+ Host"): surface, Rand 2dp frame, Plus in frame, Ecken 16dp, feste Breite 150dp, Inhalt linksbündig.
- FormHeader: links X in error (abbrechen), mittig "SSH actions" + Formularname, rechts Haken (disabled = nicht speicherbar,
  accent = speicherbar, Strich 9dp). Speichern/Abbrechen unten bleiben.
- FieldStyle: AppTextField mit Beschriftung über dem Feld, Fläche surface, Rand frame, Ecken 12dp; AppCheckbox.
- Formulare scrollen über die Tastatur (consumeWindowInsets(innerPadding) vor imePadding()); Überblendung, kein Wischen.

## Aufbau der App
- Hauptseite "main": HorizontalPager, links actions (Start), rechts Hosts; Wechsel per Wischen oder Pfeil.
  Die actions-Seite bleibt liegen (Gegenbewegung per graphicsLayer), die Hosts-Seite gleitet darüber.
  Wie SwipeBackPage: 250 ms (Pfeil und Ausgleiten), Schwelle 25 %; beyondViewportPageCount = 1 gegen Ruckeln.
- actions-Seite (Startseite, ActionListScreen), von oben nach unten:
  1. Gruppen mit actions (sortOrder), 2. actions ohne Gruppe (sortOrder), 3. leere Gruppen (ausgegraut).
  Kein „Alle“ mehr, keine eigene Gruppenseite.
- Gruppe antippen klappt sie auf (Inhalt in Gruppenreihenfolge); immer nur eine offen, eine andere schließt die vorherige.
  Leere Gruppen lassen sich nicht aufklappen, nur per langem Drücken bearbeiten/löschen.
- Eine action liegt in keiner, einer oder mehreren Gruppen und erscheint in jeder davon. Ohne Gruppe steht sie direkt auf der Startseite.
  Im action-Formular sind alle Gruppen ankreuzbar, auch leere. „+ action“ hat keine Gruppe vorgewählt.
- Daten der Startseite: ActionViewModel.startPage (Gruppen, actions, Zuordnungen kombiniert), offene Gruppe in expandedGroupId.
- Zustand merken (ui/StartState, SharedPreferences "app", Schlüssel start_*): Seite, offene Gruppe, Scrollposition, Zeitpunkt (elapsedRealtime).
  Gemerkt bei ON_STOP. Zurück innerhalb 1 Minute: alles wie vorher (auch offene Formulare).
  Nach mehr als 1 Minute (auch nach Beenden durch Android): alle Formulare zu, actions-Seite, oben, alle Gruppen zu –
  ohne Animationen (skipTransitions, Liste per resetKey neu aufgebaut). PagerState und LazyListState liegen dafür in MainActivity.
- Gesten: kurz tippen = ausführen/öffnen (Hosts: bearbeiten). Lange drücken (Vibration) und loslassen = bearbeiten,
  lange drücken und ziehen = verschieben. Gilt für actions, Gruppen und Hosts; leere Gruppen nur bearbeiten.
- Reihenfolge per Ziehen (Baustein ui/Reorder: ReorderState, rememberReorderState, reorderItemModifier, dragHandle).
  Die Ziehgeste sitzt in der Karte nach combinedClickable (dragModifier), sonst zählt das Loslassen zusätzlich als Tipp.
  Listen zeigen eine eigene Kopie (remember(Stand aus DB)), beim Ziehen geändert, beim Loslassen gespeichert.
  Mitscrollen am Rand (72 dp), aber nur so weit, dass der Platz der gezogenen Karte sichtbar bleibt.
  Bereiche: Gruppen mit actions untereinander (beim Ziehen klappt die offene Gruppe zu; leere Gruppen werden beim
  Speichern hinten angehängt), actions ohne Gruppe untereinander, actions nur innerhalb ihrer Gruppe
  (eigene Reihenfolge je Gruppe in action_group_members.sortOrder), Hosts untereinander (hosts.sortOrder).
  Neue Einträge kommen ans Ende (auch neue Hosts).
- action auf eine Gruppenkarte ziehen (auch leere): Rahmen der Gruppe in accent, gezogene Karte klein und durchscheinend;
  Loslassen fügt sie der Gruppe hinzu (ans Ende), bleibt in anderen Gruppen. Schon enthalten: kein Ziel, nichts passiert.
  Heraus aus einer Gruppe nur per Häkchen im Formular.
- action-Formular: Bezeichnung, Host, Befehl (mehrzeilig, verschlüsselt), direkt darunter Häkchen
  „Laufzeit >3 min. kein Abbruch nach Überschreitung.“ (actions.longRunning), Verbindungs-Timeout 5–120 s (Standard 15;
  ältere Werte werden beim Öffnen und Ausführen auf den Bereich begrenzt), Schalter "Ausführen nur nach Entsperren",
  Häkchen für Gruppen. Neue action braucht einen Host.
- Gruppen haben keine Sperre (Spalte locked in action_groups bleibt ungenutzt bestehen).
- Menü ⋮ (OverflowMenu, Einträge als Liste MenuEntry) rechts neben "SSH actions", nur auf der actions-Seite.
  Einträge: Einstellungen, Export/Import, Hilfe, Über SSH actions.
- Einstellungsseite (ui/settings/SettingsScreen, Route "settings"): gleitet von rechts herein (SwipeBackPage),
  Wischen nach rechts ab 25 % zurück, ebenso Pfeil und Zurück-Taste. Darunter liegt die actions-Seite mit eigener Kopie
  der Scrollposition; Berührungen gehen nicht nach unten durch. Kopf nur mit Pfeil (ohne "actions"), weil das Wort lang ist.
- Host-Formular (ui/hosts/HostFormScreen): Anmeldeart Passwort/Schlüssel. Bei Schlüssel: „Neuen Schlüssel erzeugen“,
  „Schlüsseldatei importieren“ (Dateidialog, ggf. Passphrase, danach Hinweis zum Löschen der Datei), öffentlicher Schlüssel
  mit „Teilen“ (kein eigenes Kopieren, der Teilen-Dialog kann das), „Schlüssel auf den Host übertragen“ (nur mit Passwort;
  speichert zuerst, Formular bleibt offen; danach Rückfrage „Passwort löschen?“). Rückfrage vor Ersetzen eines Schlüssels
  und vor dem Wechsel Schlüssel → Passwort. Speichern bei "KEY" erst mit Schlüssel.
  HostViewModel.keepFormOpenOnStop: solange das Formular Teilen bzw. den Dateidialog geöffnet hat, schließt host/edit bei
  ON_STOP nicht; MainActivity setzt bei ON_START zurück (beim Teilen zusätzlich nach 1 s, falls abgebrochen).
- Seite „Export/Import“ (ui/backup/BackupScreen, Route "backup", in slideRoutes): vorher Entsperren, SecureScreen,
  Scrollen über der Tastatur. Kein Schließen bei ON_STOP (der Dateidialog ist für die App ein Verlassen), es gilt die
  1-Minuten-Regel. Speichern/Öffnen über den Android-Dateidialog (Download als Vorschlag), keine Speicher-Berechtigung.
  Export: verschlüsselt (vorausgewählt) oder unverschlüsselt, Dateiname sshactions-JJJJ-MM-TT_HHMM.json.
  Import: lesen und prüfen (BackupReader), ggf. Passwort, dann Übersicht. „Vorhandene behalten und hinzufügen“
  (vorausgewählt): keine Doppelten (Regeln in BackupImporter: Host = Name/Adresse/Port/Benutzer, nur Lücken füllen;
  Gruppe = Name; action = gleiche uuid (auch bei anderem Inhalt; vorhandene bleibt), sonst Name/Host/Befehl/Sperre/
  Zeitlimit/Häkchen langer Befehl (vorhandene behält ihre uuid, die aus der Datei wird verworfen)), Reihenfolge und Einstellungen der Sicherung, nur in der App
  Vorhandenes dahinter. „Vorhandene löschen und ersetzen“ mit zweiter Rückfrage. Alles in einer Transaktion,
  Einstellungen danach. Passwortfelder werden nach Export/Import geleert.
  Nur-Import-Modus (Route "backup_import", ebenfalls in slideRoutes; BackupScreen(importOnly = true)): einzige
  Ausnahme von den Sperren. Gilt nur ohne Displaysperre UND ohne Hosts und actions (Gruppen zählen nicht;
  BackupImporter.appIsEmpty). Dann öffnet ⋮ → Export/Import ohne Entsperren: oben Hinweis (backup_import_only_hint),
  kein Export, keine Wahl behalten/ersetzen (immer hinzufügen), Warnung bei unverschlüsselter Sicherung mit Hosts
  (Passwörter/Schlüssel lassen sich ohne Displaysperre nicht nachtragen). Vor dem Import prüft BackupImporter in
  der Transaktion erneut (requireEmpty → NotEmptyException, nichts geändert). Danach kein neuer Import-Knopf,
  die Seite schließt nicht von selbst. Mit Displaysperre immer die normale Seite mit Entsperren.
- Seite „Hilfe“ (ui/help/HelpScreen, Route "help", Kopf "Hilfe"): gleitet wie die Einstellungen über die actions-Seite.
  Dreizehn aufklappbare Karten, darunter „Widgets“ (Pfeil wie bei Gruppen), immer nur eine offen; beim Aufklappen
  wird die Überschrift ins Bild gescrollt.
- Seite „Über“ (ui/about/AboutScreen, Route "about", Kopf "Über"): gleitet wie die Einstellungen über die actions-Seite.
  App-Symbol, Version (aus versionName, nicht fest), Kurzbeschreibung, Autor, Kontakt, Lizenz, Datenschutz, Danksagung,
  Eintrag „Open-Source-Lizenzen“. Adressen nur in ui/about/AppLinks: REPO_URL = https://github.com/Christel-Mett/SSHactions
  (fest), ISSUES_URL daraus gebildet, CONTACT_EMAIL = christel-mett@tutamail.com. Kontakt-Abschnitt: Hinweis „Fehler und Vorschläge bitte als Issue
  auf GitHub oder per E-Mail.“, Links Issues und Repository, E-Mail-Adresse. E-Mail öffnet die Mail-App (ACTION_SENDTO
  mailto:, Betreff „SSH actions <versionName>“, auch als Extras); Links öffnen den Browser (eigene Funktion statt
  LocalUriHandler). Ohne passende App Toast „Keine E-Mail-App gefunden.“ / „Kein Browser gefunden.“. Prüfung nur per
  startActivity und Abfangen von ActivityNotFoundException, nie per resolveActivity/queryIntentActivities (scheitert ab
  Android 11 ohne <queries> an der Paketsichtbarkeit). Links (LinkText) mindestens 48 dp hoch, für TalkBack als Knopf
  mit cd_open_link bzw. cd_write_email.
- Seite „Lizenzen“ (ui/about/LicensesScreen, Route "licenses"): gleitet über die Über-Seite (darunter eine Kopie mit
  gemerkter Scrollposition aboutScrollPosition). Karten alphabetisch, antippen klappt den Lizenztext auf (nur eine offen),
  ohne Text ein Link.
- Einstellungsseite: Abschnitt „Sprache“ (drei Karten) über „Farbprofil“.
- Einstellungen in ui/settings/AppSettings (SharedPreferences "app", Schlüssel "color_profile" und "language"),
  geladen vor setContent, Änderung wirkt sofort.
- Erster Start: NotificationHint, dann Android-Abfrage; gemerkt in SharedPreferences "app", Schlüssel "notification_hint_done".

## SSH-Ausführung
- runAction (MainActivity) prüft Host und Sperre → ActionExecutor.run → SshRunner.run.
- ActionExecutor lebt unabhängig von den Bildschirmen; Zustand in ActionExecutor.status (Running, Success, Failed(reason)).
- Hinweiszeile: "Läuft … mm:ss" (ab 1 Stunde h:mm:ss, wie der Chronometer im Widget) mit Timer (textMuted), "OK" (success), "Fehler: Grund" (error), Hinweis neutral
  (textDark, ActionStatus.Notice); Ergebnis 15 s sichtbar; keine Zeilengrenze, die Karte wächst, solange die Meldung
  zu sehen ist. Sonst "Kein Host" (rot) bzw. "Gesperrt". Antippen während "Läuft" bewirkt nichts.
- Abbrechen: Solange „Läuft …“ zu sehen ist, steht rechts auf der ActionCard ein rotes X (error, 48 dp). Tipp →
  Rückfrage „action abbrechen?“ (Name, Ja/Nein; schließt von selbst, wenn die action fertig ist) →
  ActionExecutor.cancel → CancelHandle schickt über den Kanal das Signal TERM (Variante 1; außerhalb des Hauptthreads).
  Auch vor dem Start angefordert wirkt es (Signal direkt nach dem Start). Endet der Befehl binnen 3 s: neutral
  „Abgebrochen“; sonst Verbindung trennen, neutral „Abbrechen vom Host nicht unterstützt – der Befehl läuft evtl.
  weiter.“ Kein Toast. Mit Häkchen: Kanal "exec sh -s", das Startskript reicht TERM/INT an die ganze Prozessgruppe
  weiter (kill -TERM 0). Funktioniert mit OpenSSH ab 7.9. Variante 2 (PID merken, zweite Verbindung, kill) nur, falls nötig.
- Toast nur, wenn die App nicht sichtbar ist (ActionExecutor.appVisible, gesetzt in onStart/onStop); bei
  Verbindungsabriss nie.
- ActionExecutor.runOnHost: auf einem Host ausführen mit Host-Key-Frage; genutzt von actions und vom Übertragen.
  SshRunner.Auth (HOST = wie beim Host, PASSWORD, KEY). SshResult.Failure enthält ggf. den Exit-Code.
  Schlüssel abgelehnt: „Schlüssel wurde abgelehnt. Ist der öffentliche Schlüssel auf dem Host eingetragen?“
- Schlüssel übertragen (ssh/KeyTransfer): Anmeldung mit Passwort, dann in sh -c: ~/.ssh (700) und authorized_keys (600)
  bei Bedarf anlegen, Schlüssel nur anhängen, wenn sein Base64-Teil fehlt (fehlender Zeilenumbruch am Ende wird ergänzt);
  nur unbedenkliche Zeichen im Befehl. Danach Test-Anmeldung mit Schlüssel. Ohne Unix-Shell (Windows) Abbruch mit Meldung.
- Verbindungs-Timeout der action (timeoutSeconds, 5–120 s) gilt für Verbindung, Anmeldung und Kanal. Danach wartet die
  App bis zum Ende des Befehls, höchstens SshRunner.MAX_WAIT_MINUTES = 3; dann trennt sie und meldet neutral
  „Befehl läuft länger als 3 Minuten.“ (SshResult.LongRunning). Erfolg = Exit-Code 0, sonst „Exit-Code n: letzte
  stderr-Zeile“ (letzte 2 KB behalten, höchstens 120 Zeichen). stdout wird verworfen.
- Häkchen „Laufzeit >3 min“: Startskript über die Eingabe (sh -s, trap '' HUP PIPE), Befehl per "$SHELL" -c mit nohup,
  Ein-/Ausgabe umgeleitet. Die App wartet ohne Zeitgrenze bis zum Ende (Timer läuft weiter), dann Exit-Code und stderr.
  Reißt die Verbindung ab, läuft der Befehl auf dem Host zu Ende. Braucht eine Unix-Shell.
  Programme mit Fenster (zenity) blockieren, bis das Fenster zu ist; mit angehängtem „>/dev/null 2>&1 &“ sofort OK.
- Verbindungsabriss, während der Befehl läuft (z. B. Flugmodus): SshResult.Disconnected, in der Karte rot
  „Verbindung abgebrochen“, aber kein Toast (für alle actions). Fehler vor dem Start bleiben normale Fehler.
- Meldungen beim Verbinden: „Host nicht gefunden“ (Name), „Host nicht erreichbar“ (Antwort: nicht erreichbar),
  „Zeitüberschreitung beim Verbinden“ (keine Antwort).
- Host-Key (hosts.hostKey, Base64; SingleHostKeyRepository, StrictHostKeyChecking = yes):
  Erstes Verbinden ohne gemerkten Schlüssel: SshRunner lehnt ihn ab, JSch bricht vor dem Passwort ab → SshResult.HostKeyUnknown.
  ActionExecutor fragt dann (hostKeyQuestion, Dialog ui/HostKeyDialog in MainActivity: Host, Adresse:Port, Fingerabdruck,
  „Vertrauen“/„Abbrechen“; Zurück = Abbrechen, Tipp daneben schließt nicht). Vertrauen: zweite Verbindung mit
  confirmedHostKey, nur genau dieser Schlüssel gilt, gespeichert nach erfolgreicher Anmeldung. Abbrechen: „Host-Key nicht
  bestätigt“. App nicht sichtbar: nie automatisch vertrauen, Fehler „Neuer Host-Key – action einmal in der App ausführen“.
  Immer nur eine Frage (Mutex); ist der Schlüssel inzwischen gespeichert, keine zweite Frage.
  Geänderter Schlüssel: Abbruch vor dem Passwort ("Host-Key geändert"). Adresse/Port ändern vergisst den Schlüssel.

## Sperren
- Host bearbeiten: Fingerabdruck oder PIN; "+ Host" frei.
- action anlegen und bearbeiten: immer Fingerabdruck oder PIN. action ausführen: nur bei Sperr-Schalter.
- action ausführen und bearbeiten wirken von der Startseite aus genauso wie bisher in der Gruppenseite.
- Gruppen aufklappen/anlegen/umbenennen: keine Sperre. Gruppe löschen mit "actions mitlöschen": Fingerabdruck oder PIN.
- Export/Import öffnen: Fingerabdruck oder PIN (einmal beim Öffnen).
- Gesperrte action im Widget: bei JEDEM Antippen Fingerabdruck oder PIN (UnlockActivity). Abbrechen (rotes X) im
  Widget ohne Entsperren.
- Die Entsperrabfrage nennt im Untertitel den Zweck (requestUnlock mit reason).
- Ohne Displaysperre (security/DeviceAuth isDeviceSecure = KeyguardManager.isDeviceSecure): alle Sperren bleiben,
  Entsperren scheitert mit Toast: allgemein unlock_no_screen_lock, beim Ausführen gesperrter actions (App und Widget)
  unlock_no_screen_lock_run. Geprüft wird frisch beim Antippen; sobald eine Displaysperre eingerichtet ist, geht alles
  ohne Änderung in der App. Einzige Ausnahme: Nur-Import-Modus (siehe Export/Import). Karte und Widget zeigen
  weiter nur „Gesperrt“ (eine eigene Hinweiszeile „Displaysperre fehlt“ wurde bewusst verworfen).
  Der Keystore-Schlüssel (CryptoManager) ist nicht an die Displaysperre gebunden: Aus-/Einschalten verliert keine Daten.
- Screenshot-Schutz (FLAG_SECURE) über ui/SecureScreen auf host/new, host/edit und backup (Export/Import),
  denn nur dort sind Zugangsdaten sichtbar.
- host/edit: bei ON_STOP zurück zur Liste. action/edit: bei ON_STOP Formular schließen, kein FLAG_SECURE.

## Widgets
- Eine action (nie eine Gruppe) als Homescreen-Widget (Paket widget, Glance). Nicht in der Widget-Auswahl
  (widgetFeatures="hide_from_picker"), keine Konfigurations-Activity; res/xml/action_widget_info.xml: 4×1
  (targetCell, minWidth 250dp/minHeight 40dp), nur waagerecht veränderbar (minResizeWidth 180dp), updatePeriodMillis 0.
- Anlegen (WidgetPinning): Knopf „Als Widget auf den Startbildschirm“ im action-Formular, nur bei gespeicherten
  actions. requestPinAppWidget mit PendingIntent (FLAG_MUTABLE, eigene Daten-URI je uuid) → WidgetPinnedReceiver
  speichert die uuid im Glance-Zustand des Widgets (PreferencesGlanceStateDefinition, Schlüssel action_uuid).
  Jeder Tipp = neues Widget. Zähler im Formular (getGlanceIds + gespeicherte uuid), neu bei ON_RESUME und nach dem
  Rückruf. Kann der Launcher nicht anpinnen: Hinweis statt Knopf. ActionViewModel.keepFormOpenOnStop: Formular
  bleibt während der Launcher-Abfrage offen, MainActivity setzt bei ON_RESUME zurück.
- Rückruf ohne Widget-Nummer: Manche Launcher (MIUI/HyperOS, com.miui.home) schicken den Rückruf mit unserer uuid,
  aber ohne EXTRA_APPWIDGET_ID. Daher trägt jeder Tipp die Widget-Nummern von vorher mit (EXTRA_WIDGETS_BEFORE,
  eigener requestCode je Tipp). Ohne Nummer: neue Widgets = jetzt minus vorher; nur bei genau einem neuen Widget
  ohne uuid zuordnen, sonst (keins, mehrere, z. B. verspäteter Rückruf nach einem weiteren Widget) nichts.
  Zuordnungen per Mutex nacheinander. So bekommt ein Widget nie eine falsche action.
  Widget ohne uuid (WidgetData.Unassigned): grau „Widget keiner action zugeordnet“ / „Bitte Widget entfernen und
  neu anlegen.“, Antippen tut nichts. Kurzes Aufblitzen dieses Hinweises beim Anlegen (vor dem Rückruf) akzeptiert.
- Feste Kennung: actions.uuid (TEXT, eindeutiger Index, DB-Version 9), ändert sich nie (Repository übernimmt beim
  Speichern immer die uuid aus der Datenbank), auch nicht beim Import. Widgets speichern nur die uuid, nie die id.
- Aussehen (ActionWidget) wie die ActionCard: Rahmen 6dp und Ecken über eingefärbte Form-Drawables (widget_frame,
  widget_surface; auch vor Android 12 rund), grüner Knopf 40dp, Name 18sp, Hinweiszeile 13sp („Gesperrt“, rot
  „Kein Host“). Farben aus dem Farbprofil. Gelöscht: grau „action wurde gelöscht“, Antippen tut nichts.
  Daten über ActionDao.observeByUuid (Room-Flow). Über das Widget öffnet sich nie ein Formular.
- Sprache (WidgetTexts): Texte immer aus einem Kontext mit der in der App gewählten Sprache; „Systemsprache“
  frisch vom System (ab Android 13 LocaleManager.systemLocales), nie Locale.getDefault().
- Neu zeichnen (WidgetUpdater, gestartet in SshActionsApp): Room-InvalidationTracker auf „actions“ (Bearbeiten,
  Löschen, Gruppe/Host löschen, Import), Farbprofil- und Sprachwechsel, LocaleChangedReceiver
  (LOCALE_CHANGED im Manifest, nicht exportiert). 300 ms gebündelt, nur wenn Widgets vorhanden. Kein Zeitgeber.
- Ausführen: Antippen → WidgetTapReceiver (nicht exportiert, sofort fertig – Android stellt Broadcasts nacheinander
  zu, ein wartender Receiver hielte weitere Tipps auf) → Eilauftrag (WorkManager, setExpedited mit
  DROP_WORK_REQUEST) → RunActionWorker → ActionExecutor.runFromWidget (gleicher Weg wie in der App; Toasts nur bei
  Fehlern, auch bei Verbindungsabriss). Der Worker hält die App wach, bis das Ergebnis wieder ausgeblendet ist.
  Je action höchstens ein Auftrag (WidgetRun.active), weitere Tipps werden verworfen; verschiedene actions laufen
  gleichzeitig. Ohne Host: kein Antippen.
- Nie verspätet ausführen (Licht, Türschloss): Auftrag trägt elapsedRealtime des Antippens und
  Settings.Global.BOOT_COUNT. Startet er später als 10 s (WidgetRun.START_DEADLINE_MS) oder nach einem Neustart:
  nicht ausführen, Toast „Konnte nicht gestartet werden …“. runAttemptCount > 0: nie wiederholen. Einfacher Wächter
  (10,5 s) als Zusatz; nur einer meldet (claimStart/giveUp). Android beendet den Auftrag (~10 min): Widget neutral
  zurück in den Normalzustand (WidgetStatus.stopFollowing), kein Rot.
- Akku: ActivityManager.isBackgroundRestricted oder Standby-Gruppe ≥ RARE → nicht starten, Toast „Akku-Einstellung
  blockiert das Widget …“ (bei gesperrten vor der Abfrage). In der App WidgetBatteryHint (unter dem Kopf der
  Startseite und oben in den Einstellungen, nur mit Widgets) mit Knopf zur App-Info. Kein
  REQUEST_IGNORE_BATTERY_OPTIMIZATIONS. Apps mit Widget stehen laut AOSP mindestens in der Standby-Gruppe ACTIVE.
- Android 10/11: Eilaufträge laufen dort als Vordergrunddienst mit kurzer Benachrichtigung (Kanal widget_run).
- Status (WidgetStatus): spiegelt ActionExecutor.status, auch bei Start in der App; Ergebnis 3 s (App-Karte 15 s).
  „Läuft … mm:ss“ als Chronometer (res/layout/widget_chronometer.xml über AndroidRemoteViews, Basis = startedAt);
  volle Breite (match_parent, Textspalte defaultWeight), sonst wird die Zeit abgeschnitten.
- Gesperrt: UnlockActivity (durchsichtig, taskAffinity "", excludeFromRecents, configChanges) mit requestUnlock;
  Abbruch = nichts. Erfolg → WidgetRun.startUnlocked (Auftrag mit KEY_UNLOCKED; der Worker führt gesperrte actions
  nur damit aus). Die App kommt dabei nicht nach vorn.
- Abbrechen: rotes X rechts nur während „Läuft …“ (widget_cancel.xml, error), WidgetCancelReceiver →
  ActionExecutor.cancel, ohne Rückfrage, startet nie etwas. Während das Ergebnis 3 s steht, bleibt die X-Fläche
  ohne Wirkung (Schutz vor Doppeltipp).
- Neuer Host-Key: aus dem Widget nie bestätigt (App nicht sichtbar) → Fehler, action einmal in der App ausführen.
- Debug- und Release-Version haben eigene Paketkennungen und damit eigene Widgets und Datenbanken.

## Löschen
- Gruppe löschen: Rückfrage bei vorhandenen actions, Voreinstellung "Behalten" (actions ohne andere Gruppe landen direkt
  auf der Startseite); "Mitlöschen" (Entsperren nötig) löscht nur actions ohne andere Gruppe.
- Host löschen: Rückfrage, Voreinstellung "Behalten"; behaltene actions zeigen "Kein Host"; "Mitlöschen" löscht die actions des Hosts.
