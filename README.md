# MoiBarra+

App Android che inoltra le notifiche delle app selezionate alla **Now Bar** e alla barra di stato come Live Update di Android 16. Pensata per i Samsung Galaxy con One UI, con regole configurabili app per app per ridurre i falsi positivi.

## Funzionalità
- **Selezione per app:** nessuna notifica viene elaborata finché l'app non è abilitata.
- **Tipi di contenuto:** barre di avanzamento, codici OTP (con copia automatica), consegne, meteo, navigazione, notifiche persistenti e standard.
- **Aspetto:** colore per app, icona di origine, scelta dei campi titolo e testo, durata della card.
- **Comportamento:** tasti della notifica originale, rimozione facoltativa dell'originale, contenuto nascosto a schermo bloccato.
- **Filtri:** parole bloccate o richieste, canali di notifica, registro eventi con il motivo di ogni decisione.
- **Manutenzione:** aggiornamento dall'app, esportazione e importazione della configurazione.

## Requisiti
Android 16 o superiore.

## Installazione
Scarica l'APK dall'[ultima release](https://github.com/KratosLionXD/moibarra-plus/releases/latest):

| APK | Destinazione | Pacchetto |
|---|---|---|
| `-samsung.apk` | Galaxy con Now Bar | `com.kakao.taxi` (nella lista consentita di Samsung: non convive con Kakao T) |
| `-standard.apk` | Altri telefoni | `dev.moibarra` |

## Permessi
| Permesso | Uso | |
|---|---|---|
| Accesso alle notifiche | Lettura delle notifiche delle app abilitate | necessario |
| Notifiche e Live Update | Pubblicazione nella Now Bar | necessario |
| Batteria senza restrizioni | Evita l'interruzione del servizio | facoltativo |
| `RECEIVE_SENSITIVE_NOTIFICATIONS` | Lettura dei codici OTP, che Android nasconde | facoltativo, via ADB |
| Tutti i pacchetti | Elenco delle app installate | dichiarato nel manifest |
| Internet e installazione APK | Controllo e installazione degli aggiornamenti | dichiarato nel manifest |

Il comando per i codici OTP (senza PC si esegue con Shizuku; la guida è nell'app):

```powershell
adb shell cmd appops set com.kakao.taxi RECEIVE_SENSITIVE_NOTIFICATIONS allow
```

Per la versione standard sostituisci `com.kakao.taxi` con `dev.moibarra`.

## Se la Now Bar non mostra nulla
1. In Home non devono esserci impostazioni necessarie mancanti.
2. La Now Bar deve essere attiva in Impostazioni → Schermata di blocco.
3. Su alcune versioni di One UI 8 serve attivare "Live notifications for all apps" nelle Opzioni sviluppatore.

## Compilazione
JDK 17 e Android SDK 36.

```powershell
.\gradlew.bat assembleRelease
```

Gli APK sono in `app\build\outputs\apk\`. La build di release è firmata con il keystore di debug locale: gli aggiornamenti si installano solo se la firma non cambia.

## Struttura
Sorgenti in `app/src/main/kotlin/dev/moibarra/`.

| File | Contenuto |
|---|---|
| `Rules.kt` | Cosa viene mostrato o scartato |
| `BarListenerService.kt` | Lettura delle notifiche |
| `LiveUpdate.kt` | Aspetto della card e della Now Bar |
| `MainActivity.kt` | Interfaccia |
