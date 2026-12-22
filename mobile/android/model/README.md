# MobileNet V1 e classificatore di oggetti per la guida locale

Il [modello di Google](https://www.kaggle.com/models/google/mobilenet-v1) usa immagini RGB 160 × 160 e moltiplicatore di profondità 0,5. I [pesi inclusi](../app/src/main/assets/mobilenet.weights) hanno licenza [Apache 2.0](../app/src/main/assets/MOBILENET_LICENSE.txt). Il codice Java esegue le convoluzioni di questo preciso modello su CPU. Nessun servizio, libreria nativa di inferenza o download alla prima esecuzione. Il menu Avvisi open source include la licenza del modello.

L’app analizza il ritaglio quadrato mostrato sullo schermo ed esclude inquadrature uniformi o prive di dettaglio. Un oggetto riconosciuto da ImageNet può suggerire un termine solo se il nome è nella lista ammessa e il punteggio raggiunge 0,80. Se viene riconosciuto un animale con un punteggio di almeno 0,55 la ricerca si ferma. Negli altri casi il classificatore specializzato usa le 512 attivazioni di MobileNet per distinguere bottiglie, barattoli, lattine, cartone, carta, vaschette e oggetti sconosciuti. Per questi ultimi, o se il punteggio è sotto la soglia calibrata, l'app propone una nuova inquadratura o la ricerca manuale.

I punteggi non indicano la probabilità che la destinazione sia corretta. La persona deve scegliere la voce e verificare materiale, pulizia e condizioni prima di ricevere indicazioni. La fotocamera non salva immagini e non invia dati.

## Riproduzione dei pesi

Questa preparazione manuale è facoltativa. Il build utilizza i pesi inclusi. Nella cartella di questo file eseguire con Python 3 e la sola libreria standard.

```sh
curl -fLSs https://storage.googleapis.com/download.tensorflow.org/models/mobilenet_v1_2018_02_22/mobilenet_v1_0.5_160.tgz -o /tmp/mobilenet_v1_0.5_160.tgz
python3 prepare.py /tmp/mobilenet_v1_0.5_160.tgz
```

Lo script controlla l’archivio e il FlatBuffer TensorFlow con SHA-256. Estrae i tensori dei pesi e delle polarizzazioni nell’ordine dei 28 strati convoluzionali. Produce 5.306.532 byte in formato float32 little-endian senza codice eseguibile. L’impronta SHA-256 attesa è `747398037cd4478398b52d88201a3120f5467d8d1a7f3466406797fb6edea9b3`. La numerazione di [ImageNetLabels.txt](https://storage.googleapis.com/download.tensorflow.org/data/ImageNetLabels.txt) parte dalla classe 0 di sfondo.

## Addestramento del classificatore specializzato

Il classificatore usa le [annotazioni per oggetto](../../../docs/vision/objects.csv) su un sottoinsieme di [TrashNet](https://github.com/garythung/trashnet) di Gary Thung e Mindy Yang con [licenza MIT](../../../docs/vision/TrashNet-LICENSE.txt). Nessuna immagine di addestramento entra nell'app o nel repository. Per riprodurre i pesi con JDK 17 e Python 3, scaricare [dataset-resized.zip](https://raw.githubusercontent.com/garythung/trashnet/master/data/dataset-resized.zip) in `output/waste-qa/trashnet.zip`. Dalla radice del progetto eseguire in una cartella di lavoro pulita.

```sh
set -e
work=$(mktemp -d)
labels=docs/vision/objects.csv
assets=mobile/android/app/src/main/assets
src=mobile/android/app/src/main/java/io/iteralabs/ecocalendario
python3 docs/vision/check.py output/waste-qa/trashnet.zip
unzip -q output/waste-qa/trashnet.zip 'dataset-resized/*/*.jpg' -d "$work"
javac -d "$work" "$src/MobileNet.java" "$src/WasteHead.java" mobile/android/model/Embed.java mobile/android/model/Train.java
java -Djava.awt.headless=true -cp "$work" io.iteralabs.ecocalendario.Embed "$assets/mobilenet.weights" "$work/dataset-resized" "$labels" "$work/features"
java -cp "$work" io.iteralabs.ecocalendario.Train "$labels" "$work/features" "$work/waste-head.weights"
cmp "$work/waste-head.weights" "$assets/waste-head.weights"
```

`Embed` ritaglia il quadrato centrale, ridimensiona con interpolazione bilineare e calcola le 512 caratteristiche sulla CPU. `Train` sottrae la media delle sole 587 immagini di addestramento, normalizza i vettori e stima una regressione logistica multinomiale regolarizzata. Usa 90 epoche e seme 2008. Su 149 immagini di validazione sceglie la soglia che massimizza le risposte corrette con precisione fra le proposte almeno dell'85% e rifiuto degli sconosciuti almeno del 90%. La soglia selezionata è 0,55.

I [pesi inclusi](../app/src/main/assets/waste-head.weights) occupano 16.471 byte. L'impronta SHA-256 ottenuta con Corretto 17 su macOS ARM è `76fe80f0a55b82182df71d7a1730adfe6f09e653dd7214b72bf1f5d16397b704`. Decoder JPEG e interpolazione su piattaforme diverse potrebbero produrre piccole differenze.

Sul campione di test riservato di 150 immagini, il classificatore ha proposto un oggetto in 102 casi, di cui 94 corretti. Ha scartato 28 dei 31 sconosciuti. Lo sfondo spesso uniforme e la possibile presenza dello stesso oggetto ripreso da più angoli limitano il valore predittivo di questa prova in una casa reale. La conferma dell'utente è sempre necessaria.
