# Riconoscimento offline degli oggetti

Il modello associa un’immagine a un termine di ricerca. La persona conferma il termine e sceglie materiale e condizioni fra le voci della guida di Mapello. La classificazione non stabilisce il contenitore. Per esempio, una bottiglia può essere di plastica oppure di vetro.

## Dati e riproducibilità

Le annotazioni in [objects.csv](objects.csv) sono specifiche per Eco Mapello. Le classi originali di [TrashNet](https://github.com/garythung/trashnet) riguardano il materiale. Abbiamo esaminato le miniature di oltre 1.300 immagini e selezionato 886 esempi. La [licenza MIT del progetto](TrashNet-LICENSE.txt) è inclusa anche nelle app. Le immagini di addestramento restano fuori dal repository e dalle app.

Dalla radice del progetto, scaricare [dataset-resized.zip](https://raw.githubusercontent.com/garythung/trashnet/master/data/dataset-resized.zip) in output/waste-qa/trashnet.zip. Controllare l'archivio prima di estrarlo.

```sh
python3 docs/vision/check.py output/waste-qa/trashnet.zip
unzip -n output/waste-qa/trashnet.zip 'dataset-resized/*/*.jpg' -d output/waste-qa/
```

I percorsi delle immagini nel CSV sono relativi a dataset-resized. La suddivisione segue blocchi di numeri consecutivi per cartella, con 80 file candidati per addestramento, 20 per validazione e 20 per test ogni 120 immagini nella prima selezione. Per le vaschette già presenti fra gli sconosciuti abbiamo conservato le stesse partizioni. Per le nuove vaschette di plastica dal numero 241 in poi usiamo come confini 349 per la fine dell’addestramento e 406 per la fine della validazione. Le altre vaschette metalliche aggiunte in questa fase vanno nell’addestramento. Le foto ambigue sono in parte escluse. Il controllo esclude duplicati byte per byte. Lo stesso oggetto potrebbe ricomparire da una diversa angolazione in più blocchi.

| Classe | Addestramento | Validazione | Test |
|---|---:|---:|---:|
| Bottiglia o flacone | 154 | 37 | 43 |
| Vasetto o barattolo | 36 | 7 | 6 |
| Lattina o scatola metallica | 57 | 16 | 11 |
| Cartone | 72 | 17 | 18 |
| Carta | 76 | 19 | 16 |
| Vaschetta | 61 | 23 | 25 |
| Altro o sconosciuto | 131 | 30 | 31 |
| **Totale** | **587** | **149** | **150** |

## Interpretazione dei risultati

I due classificatori usano rappresentazioni diverse, fornite da Apple Vision e MobileNet. La versione iOS consulta prima il modello specializzato. Android accetta prima eventuali risposte del modello generico con punteggio alto e filtra i fotogrammi con pochi dettagli. Se manca un risultato attendibile, rimane la ricerca per nome. La fotocamera e i modelli funzionano senza rete. Le immagini degli utenti non vengono conservate, trasmesse o usate per l'addestramento.

Le foto del test raffigurano soprattutto oggetti singoli su sfondo uniforme. Sono pochi i vasetti e gli esempi con disordine, riflessi o luci difficili. Le misure riguardano le proposte del modello specializzato sulle immagini selezionate e non stimano l'affidabilità della raccolta differenziata nelle case. La foto PET esterna e la banana di controllo sono escluse dal CSV.

## Misure sui 150 esempi riservati

| Modello | Proposte corrette | Proposte errate | Astensioni | Vaschette corrette su 25 | Bottiglie corrette su 43 |
|---|---:|---:|---:|---:|---:|
| Apple Vision | 87 | 2 | 61 | 21 | 35 |
| [Android MobileNet](../../mobile/android/model/README.md) | 94 | 8 | 48 | 19 | 38 |

Il test deriva da un ampliamento di quello delle prime beta, con nuove annotazioni per le vaschette. Non è un confronto indipendente con le versioni precedenti. I numeri non misurano il riconoscimento del testo sulle etichette.
