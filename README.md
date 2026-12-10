# Livella Muratore (Android)

App nativa Android in Kotlin per trasformare lo smartphone in una livella a bolla da cantiere.

## Funzionalità
- **Modalità AUTO / LINEARE / PIANA (2D)** con cambio automatico tramite isteresi
- **Letture in gradi (`°`), percentuale (`%` = `cm/m`) e `mm/m`**
- **Rotazione automatica sul Canvas** su tutti e 4 i lati (0°, ±90°, 180°) con supporto stabile ai **45°**
- **Tara / Calibrazione persistente** (tocco breve per azzerare, pressione prolungata per ripristinare lo zero di fabbrica)
- **HOLD** per bloccare la lettura
- **Feedback acustico (beep) e tattile** al raggiungimento della bolla (`≤ 0,2°`)

## Compilazione automatica APK su GitHub
1. Carica tutti i file di questo archivio nella root di una nuova repository GitHub (assicurandoti che sia inclusa la cartella `.github/workflows/build-apk.yml`).
2. Vai nella scheda **Actions** della repository.
3. Attendi il completamento del workflow **Build Livella APK** (o avvialo manualmente con *Run workflow*).
4. Scarica l'artifact **LivellaMuratore-APK** contenente `app-debug.apk`.
