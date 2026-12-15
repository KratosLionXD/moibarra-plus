# MoiBarra+

Copia le notifiche delle app che scegli in una Live Update di Android 16 (Now Bar).

## Compilare
```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```
APK: `app\build\outputs\apk\debug\app-debug.apk`

## Installare via USB (debug USB attivo sul telefono)
```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r app\build\outputs\apk\debug\app-debug.apk
```

## Dove modificare
| Cosa | File |
|---|---|
| Cosa viene mostrato o scartato | `Rules.kt` |
| Aspetto della notifica | `LiveUpdate.kt` |
| Lettura delle notifiche | `BarListenerService.kt` |
| Schermata | `MainActivity.kt` |

(tutti in `app\src\main\kotlin\dev\moibarra\`)

Per un falso positivo: guarda il "Registro decisioni", aggiungi il caso in `RulesTest.kt`, correggi `Rules.kt`.

## Se la Now Bar non mostra niente
1. Nell'app tutti e tre i segni devono essere ✅.
2. Su alcune versioni di One UI 8 serve: Opzioni sviluppatore → "Live notifications for all apps".
3. Impostazioni → Schermata di blocco → Now Bar attiva.
