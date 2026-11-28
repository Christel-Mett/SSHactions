package de.mymadworld.sshactions.ui.theme

import androidx.compose.ui.graphics.Color

// Grundfarben. Bausteine verwenden sie nicht direkt, sondern über die Rollen in ColorProfile.kt.

// Profil "Braun"
val Khaki = Color(0xFFB5A987)        // Hintergrund
val Braun = Color(0xFF867033)        // Trennstreifen, Rahmen
val Beige = Color(0xFFD2C9AE)        // Karten- und Knopfflächen
val PfeilGruen = Color(0xFF00E100)   // Pfeile, Haken
val Rotbraun = Color(0xFFA0403A)     // Rückmeldung, Fehler
val ErfolgGruen = Color(0xFF2E7D32)  // Erfolgsmeldung (dunkler als PfeilGruen, damit lesbar)
val FehlerRot = Color(0xFFB3261E)    // Fehlermeldung, "Kein Host"
val Weiss = Color(0xFFFFFFFF)        // Überschriften
val TextDunkel = Color(0xFF1C1B1F)   // normaler Text auf Karten und Formularen
val TextBraun = Color(0xFF4A3F22)    // schwächerer Text (Hinweise, Beschriftungen)
val Grau = Color(0xFF8C8C8C)         // ausgegraut (Haken, solange nicht speicherbar)

// Profil "Grün": erdige Grüntöne, gleich hell wie die Brauntöne darüber
val Salbei = Color(0xFF9FB28B)       // Hintergrund (wie Khaki)
val Olivgruen = Color(0xFF5F8039)    // Trennstreifen, Rahmen (wie Braun)
val Lindgruen = Color(0xFFC1CFB1)    // Karten- und Knopfflächen (wie Beige), blass und erdig
val Tannengruen = Color(0xFF0D5A48)  // Pfeile, Haken, "OK": bläulich-dunkel, hebt sich von den Gelbgrüns ab
val TextOliv = Color(0xFF374725)     // schwächerer Text (wie TextBraun)

// Profil "Blau": gedecktes Taubenblau, gleich hell wie die Brauntöne
val Taubenblau = Color(0xFF9DACBA)   // Hintergrund (wie Khaki)
val Stahlblau = Color(0xFF4E759D)    // Trennstreifen, Rahmen (wie Braun)
val Eisblau = Color(0xFFBFCBD6)      // Karten- und Knopfflächen (wie Beige)
val TextBlau = Color(0xFF2F4154)     // schwächerer Text (wie TextBraun)

// Profil "Grau": neutrale Grautöne, gleich hell wie die Brauntöne
val Mittelgrau = Color(0xFFAAAAAA)   // Hintergrund (wie Khaki)
val Dunkelgrau = Color(0xFF727272)   // Trennstreifen, Rahmen (wie Braun)
val Hellgrau = Color(0xFFCACACA)     // Karten- und Knopfflächen (wie Beige)
val TextGrau = Color(0xFF3F3F3F)     // schwächerer Text (wie TextBraun)
val GrauGruen = Color(0xFF617562)    // Speichern-Knopf: Dunkelgrau mit blassem Grün darüber (25 % ErfolgGruen)
