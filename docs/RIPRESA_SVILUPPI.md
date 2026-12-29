# Ripresa sviluppi — stato al 28/12/2026

Punto di ripartenza: branch `main`, commit `0b8e984`, backend online su Vercel
(`https://android-rfid-murex.vercel.app`, si aggiorna da solo a ogni push su `main`).

| APK | Stato |
|---|---|
| `android-app/app/build/outputs/apk/release/RFID-Reader-v3.0.0-20261227-1813-release.apk` | installata sul telefono di prova il 28/12/2026 |
| `RFID-Reader-v3.0.0-20261228-1250-release.apk` (stessa cartella) | Dashboard compatta e funzioni per utente |
| `RFID-Reader-v3.0.0-20261228-1558-release.apk` (stessa cartella) | come la 1250, più avvio lettura con nuovi tentativi |
| `RFID-Reader-v3.0.0-20261228-1835-release.apk` (stessa cartella) | aggiunge Encoding BarCode/BarCode; installata il 28/12/2026 |
| `RFID-Reader-v3.0.0-20261229-1225-release.apk` (stessa cartella) | aggiunge Shipping, barcode dal lettore in Locate, Settings propri di Letture (richiede il backend aggiornato) |

## Da fare subito

- [x] Installare la build 1813 (fatto il 28/12/2026).
- [ ] Uscire e rifare il login: la zona di default viene letta solo al login.
- [ ] **Prove con il lettore RFD40+** (iniziate il 28/12/2026):
  - [x] connessione, barcode del prodotto con il grilletto, blocco con più tag in campo;
  - [ ] barcode con l'icona, registrazione di un tag in Encoding Scan;
  - [x] ritorno del grilletto alla lettura RFID dopo aver trovato il prodotto;
  - [ ] Encoding Write su **un solo tag di prova, non ancora registrato** (sostituisce l'EPC del tag),
        con un prodotto il cui codice inizi con `SGTIN_AZIENDA` (oggi `20000018`; `8054123000012` viene rifiutato).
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

### 28/12/2026 — Dashboard e funzioni per utente
- Dashboard a 3 colonne con riquadri più piccoli e scritte più grandi; pulsanti definiti in `model/DashboardFunction.kt`.
- Il login restituisce `mobile_functions` (funzioni `mobile` abilitate in `users_functions`): `null` = nessuna configurata,
  l'app mostra tutto; `[]` = tutte disabilitate, l'app non mostra pulsanti. L'elenco si aggiorna solo al login.
- Un nuovo pulsante va aggiunto anche a `MOBILE_FUNCTIONS` in `Desktop_RFID/src/lib/menuFunctions.ts`.

### 28/12/2026 — Avvio della lettura RFID
- Con il grilletto premuto in rapida successione il reader poteva rifiutare l'avvio (`Operation In Progress`) senza avviso.
  Ora `RFIDManager.startInventory` ferma l'operazione rimasta attiva e riprova (4 tentativi, `rfid/InventoryStarter.kt`);
  se non parte mostra un avviso e la schermata torna su START. Vale per tutte le schermate di lettura.
- Il riavvio periodico durante la lettura non può più sovrapporsi allo stop.
- [ ] Da provare con il lettore: grilletto premuto più volte di seguito.

### 28/12/2026 — Encoding BarCode/BarCode
- Prima lettura: barcode del prodotto. Seconda: datamatrix, registrato subito in `items` (`item_id` = contenuto del
  datamatrix) con prodotto, luogo e zona predefiniti dell'utente. Nessuna conferma, nessuna lettura RFID.
- Il prodotto resta attivo per altri datamatrix; CLEAR azzera e torna al barcode (non cancella item dal database).
- Accettati solo Data Matrix e GS1 DataMatrix (tipi SDK 27 e 193): un barcode EAN alla seconda lettura è rifiutato.
  I caratteri di controllo (separatori GS1) sono rimossi; massimo 100 caratteri. Un item esistente non viene modificato.
- File: `EncodingBarcodeActivity.kt`, `viewmodel/EncodingBarcodeViewModel.kt`, `encoding/DatamatrixEncoder.kt`.
- Funzione aggiunta a `MOBILE_FUNCTIONS` di Desktop_RFID: la sincronizzazione la abilita solo agli admin,
  per gli altri utenti va abilitata da Gestione Funzioni → Mobile; poi serve rifare il login nell'app.
- [ ] Da provare con il lettore: lettura di un datamatrix (simbologia abilitata sullo scanner, tipo restituito).

### 29/12/2026 — Shipping, Locate, Letture
- **Shipping** (`ShippingActivity.kt`, poi `LettureSessionActivity` con extra `SHIPPING`): codice checklist digitato, da
  fotocamera o dallo scanner del lettore, oppure No Checklist; luogo e zona di destinazione (default quelli dell'utente).
  - Controllo per EPC se la checklist contiene EPC, altrimenti per SKU. I tag non presenti in `items` sono ignorati.
  - Le quantità per SKU sono contate sulla sola sessione: `checklist_products` non viene né letta come contatore né modificata.
  - Dettagli: `work_orders_raws.wor_attr1` del work order con `wo_number` = codice checklist, per SKU, un colore per valore
    (più valori sullo stesso SKU: "BLU / ROSSO").
  - Conferma: solo expected oppure tutti; movimento con `mov_ref` = codice checklist, `mov_notes` = "Shipping".
  - Nuovo endpoint `GET /api/letture/shipping-checklist?code=`; parametri `shipping` (batch-scan) e `woNumber` (items).
- **Locate**: barcode anche dallo scanner del lettore (`rfid/ReaderBarcodeInput.kt`, usato anche da Shipping):
  a campo vuoto il grilletto legge il barcode, altrimenti i tag.
- **Letture**: Settings con la sola potenza, valida per questa funzione. Il commit ora è in transazione e prima invia i tag
  ancora in attesa (prima gli ultimi letti potevano andare persi).
- Funzione `Shipping` aggiunta a `MOBILE_FUNCTIONS` di Desktop_RFID.
- [ ] Da provare con il lettore: tutto quanto sopra.
- [ ] Da correggere: uscendo da una schermata mentre il lettore non risponde, l'app resta bloccata 6-9 secondi.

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
| Dashboard | `DashboardActivity.kt`, `model/DashboardFunction.kt`, `adapters/DashboardAdapter.kt` |
| Test (33) | `android-app/app/src/test/java/com/rfid/reader/` |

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
