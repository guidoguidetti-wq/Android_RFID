# Ripresa sviluppi — stato al 28/12/2026

Punto di ripartenza: branch `main`, commit `0b8e984`, backend online su Vercel
(`https://android-rfid-murex.vercel.app`, si aggiorna da solo a ogni push su `main`).

| APK | Stato |
|---|---|
| `android-app/app/build/outputs/apk/release/RFID-Reader-v3.0.0-20261227-1813-release.apk` | ultima generata, **installata** sul telefono di prova il 28/12/2026 |

## Da fare subito

- [x] Installare la build 1813 (fatto il 28/12/2026).
- [ ] Uscire e rifare il login: la zona di default viene letta solo al login.
- [ ] **Provare con il lettore RFD40+ acceso** (mai provato dal vivo, il lettore non era raggiungibile):
  - [ ] barcode del prodotto con il grilletto e con l'icona barcode;
  - [ ] ritorno del grilletto alla lettura RFID dopo aver trovato il prodotto;
  - [ ] Encoding Write su **un solo tag di prova, non ancora registrato** (sostituisce l'EPC del tag).
- [ ] Provare Tag Info → Settings (potenza), Encoding in modalità manuale, creazione checklist da scansione
      e salvataggio dei log errori sul DB reale.

## Modifiche fatte (27/12/2026)

### `d894aff` — Encoding Scan, potenza per funzione, correzioni backend
- **Tag Info**: Settings propri con la sola potenza del lettore (10–300), memorizzata per funzione.
- **Encoding Scan**: associa gli EPC letti a un prodotto, senza scrivere sul tag. Auto-Encode (default attivo,
  un solo tag in campo) o modalità manuale START/STOP/CLEAR/CONFIRM. Segnala gli EPC già registrati.
  Luogo e zona sono `usr_def_place` / `usr_def_zone` dell'utente.
- Backend: login restituisce `usr_def_zone`; checklist da scansione in transazione.

### `12165cd` — Creazione item
- Rimossa la colonna inesistente `nfc_uid` (la conferma dava errore 500).

### `9e7344e` — Encoding Write SGTIN-96 e scanner barcode Zebra
- **Barcode** con lo scanner del lettore, in Encoding Scan e Write: senza prodotto il grilletto legge il barcode,
  trovato il prodotto torna alla lettura RFID. Icona visibile solo se il lettore ha lo scanner.
- **Encoding Write**: legge il TID, scrive l'EPC SGTIN-96, rilegge il tag per conferma e registra l'item con il TID.
- Nuovo endpoint `GET /api/encoding/sgtin?username=` (prefisso da `configurations`, chiave `SGTIN_AZIENDA`).

### `0b8e984` — Uniformazione DB e log
- Query con nomi tabelle minuscoli, indipendenti dalle viste di compatibilità
  (vedi `C:\_RFID\DATA_BASE\DB_UNIFORMAZIONE.md`).
- I log errori ora si salvano: `log_id` è generato dal database.

## Regole di Encoding Write

- Filtro 1, partizione dalla lunghezza di `SGTIN_AZIENDA` (6–12 cifre), seriale = ultimi 38 bit del TID:
  lo stesso tag sullo stesso prodotto ottiene sempre lo stesso EPC.
- Il codice prodotto deve essere un GTIN/EAN con cifra di controllo valida e iniziare con il prefisso azienda.
- Non scrive se il nuovo EPC esiste già in `items`. I tag già registrati sono segnalati, non riscritti.
- Se la registrazione fallisce dopo la scrittura, ripetere l'operazione registra senza riscrivere il tag.
- `SGTIN_AZIENDA` è configurato solo per gli utenti `Guido` e `admin`.

## File principali

| Area | File (`android-app/app/src/main/java/com/rfid/reader/`) |
|---|---|
| Schermata Scan/Write | `EncodingScanActivity.kt`, `viewmodel/EncodingScanViewModel.kt` (extra `WRITE_MODE`) |
| Codifica e scrittura | `encoding/Sgtin96.kt`, `encoding/TagWriter.kt`, `encoding/EncodingService.kt` |
| Lettore e scanner | `rfid/RFIDManager.kt`, `rfid/BarcodeScannerManager.kt` |
| Impostazioni per funzione | `FunctionSettingsActivity.kt`, `utils/SettingsManager.kt` |
| Test (15) | `android-app/app/src/test/java/com/rfid/reader/encoding/` |

## Problemi noti

- `GET /api/rfid/movements/unexpected` dà errore 500: la colonna `mov_unexpected` non esiste in `movements`.
- Gli endpoint di gestione utenti (`/api/auth/users`, `/api/auth/register`) non funzionano: usano una tabella
  inesistente. Non basta correggere il nome: vanno riprogettati. Il login funziona.
- Il backend non ha test nel repository (`npm test` non trova nulla).
- Le viste di compatibilità si eliminano solo dopo aver aggiornato anche RFID_TOOLS, NFC_Encoder e le postazioni
  RFID_MANAGER.

## Comandi

```bash
export JAVA_HOME="C:/Program Files/Eclipse Adoptium/jdk-17.0.17.10-hotspot"
cd android-app && ./gradlew testReleaseUnitTest assembleRelease
```

Ogni build cancella gli altri APK dalla cartella `release`: copiare altrove quelli da conservare.
