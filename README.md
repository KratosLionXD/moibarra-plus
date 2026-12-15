# MoiBarra+

Copia le notifiche delle app che scegli in una Live Update di Android 16 (Now Bar).

## Due versioni
- **samsung**: per la Now Bar del Galaxy. Usa il pacchetto `com.kakao.taxi` (nella lista bianca Samsung), quindi non può convivere con Kakao T o con altre app che usano quel nome.
- **standard**: pacchetto `dev.moibarra`, per altri telefoni.

## Compilare
```powershell
.\gradlew.bat testStandardDebugUnitTest assembleRelease
```
APK in `app\build\outputs\apk\samsung\release\` e `...\standard\release\`

## Installare via USB (debug USB attivo sul telefono)
```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r app\build\outputs\apk\samsung\release\app-samsung-release.apk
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

## Pubblicare un aggiornamento
Alza `versionCode` e `versionName`, compila, poi crea una release `vX.Y` con i due APK (nomi che finiscono in `-samsung.apk` e `-standard.apk`). L'app la trova da sola.
La firma è `%USERPROFILE%\.android\debug.keystore`: fanne una copia, senza quella gli aggiornamenti non si installano.
