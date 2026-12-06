# Mijn Artikel Scanner (Android)

Persoonlijke Android-app om EAN-barcodes te scannen en artikelgegevens uit een Excel-bestand te vinden.

## Excel-indeling
Eerste werkblad, met deze kolommen in exact deze volgorde:
- A: EAN-nummer
- B: Eigen artikelnummer
- C: Locatie
- D: Omschrijving

Gebruik een `.xlsx`-bestand. EAN-codes moeten bij voorkeur als **tekst** zijn opgeslagen in Excel, zodat voorloopnullen behouden blijven. De app leest het eerste werkblad. Bij opnieuw importeren worden de eerder opgeslagen artikelgegevens vervangen.

## Offlinegebruik
De barcodeherkenning gebeurt lokaal op het toestel. Na import worden de artikelregels lokaal op de telefoon bewaard. Internet is niet nodig tijdens het scannen of opzoeken.

## Bouwen
1. Installeer Android Studio op een computer.
2. Open deze map als project.
3. Laat Gradle synchroniseren.
4. Kies **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
5. Installeer de gemaakte APK op je Android-telefoon.
6. Geef cameratoestemming en laad je Excel-bestand in.

## Opmerkingen
- Dit is een Android Studio-project; de APK moet nog met Android Studio worden gebouwd.
- De import ondersteunt gangbare `.xlsx`-bestanden met het eerste werkblad als artikeloverzicht.
- Controleer de eerste import met een kleine kopie van je echte Excel-bestand voordat je de volledige lijst gebruikt.
