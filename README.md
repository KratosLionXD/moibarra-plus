# MoiBarra+

**Live Update per le notifiche Android, ottimizzate per la Now Bar di Samsung One UI.**

MoiBarra+ è un servizio di inoltro delle notifiche: intercetta quelle delle applicazioni abilitate, le classifica secondo regole configurabili e pubblica le più rilevanti come Live Update di Android 16, visibili nella barra di stato, nella Now Bar e sulla schermata di blocco.

L'obiettivo è la precisione: ogni applicazione ha una configurazione indipendente e ogni decisione è tracciata in un registro consultabile, così da individuare e correggere i falsi positivi.

## Funzionalità
| Area | Dettaglio |
|---|---|
| Classificazione | Avanzamento, codici OTP, consegne e trasporti, meteo, navigazione, notifiche persistenti e standard |
| Personalizzazione | Colore, icona di origine, campi titolo e testo, durata della card |
| Interazione | Azioni della notifica originale, copia dei codici OTP, rimozione facoltativa dell'originale |
| Privacy | Contenuto nascosto a schermo bloccato; vengono elaborate solo le app abilitate |
| Filtri | Parole bloccate o richieste, esclusione per canale di notifica |
| Manutenzione | Aggiornamento integrato, esportazione e importazione della configurazione, registro eventi |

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
