# Offline object recognition

The model suggests a term to look up in Mapello’s sorting guide. The user confirms the item and checks its material and condition before choosing a disposal method. For example, a bottle could be glass or plastic. Its shape alone cannot tell you which bin to use.

## Dataset and reproducibility

The original [TrashNet](https://github.com/garythung/trashnet) classes describe materials. We reviewed thumbnails of more than 1,300 images and selected 886 examples to [annotate by object](objects.csv) for Eco Mapello. The apps include [TrashNet’s MIT license](TrashNet-LICENSE.txt). Training images stay out of both the repository and the apps.

Download [dataset-resized.zip](https://raw.githubusercontent.com/garythung/trashnet/master/data/dataset-resized.zip) to `output/waste-qa/trashnet.zip`. Run these commands from the repository root to verify the archive before extraction.

```sh
python3 docs/vision/check.py output/waste-qa/trashnet.zip
unzip -n output/waste-qa/trashnet.zip 'dataset-resized/*/*.jpg' -d output/waste-qa/
```

The CSV paths are relative to `dataset-resized`. We split the images as follows.

- In the initial selection, each block of 120 consecutive file numbers within a folder contributed 80 training candidates, 20 validation candidates and 20 test candidates.
- Trays previously labeled as unknown kept their original split. For newly added plastic trays numbered 241 and above, training ends at 349 and validation ends at 406. The remaining plastic trays go into the test set. Additional metal trays went into the training set.
- We excluded some ambiguous images. The verification script checks for byte-for-byte duplicates. Different views of the same object may still occur in multiple splits.

| Object class | Training | Validation | Test |
|---|---:|---:|---:|
| Bottle or dispenser | 154 | 37 | 43 |
| Jar or tub | 36 | 7 | 6 |
| Can or tin | 57 | 16 | 11 |
| Cardboard | 72 | 17 | 18 |
| Paper | 76 | 19 | 16 |
| Tray | 61 | 23 | 25 |
| Other or unknown | 131 | 30 | 31 |
| **Total** | **587** | **149** | **150** |

## How to interpret the results

The two classifiers use different image features from Apple Vision and MobileNet. The iOS app checks its specialized model first. Android filters out frames with little detail and gives priority to high-scoring matches from the general model. Users can always search by name when the camera cannot make a reliable suggestion. Recognition runs offline. The apps never store, upload or train on users’ photos.

Most test photos show a single object against a plain background. Few examples show jars, clutter, reflections or difficult lighting. These results measure the specialized classifiers on the selected images. They cannot predict how reliably households will sort waste. The external PET bottle photo and the banana control image are excluded from the CSV.

## Results on 150 held-out images

| Model | Correct suggestions | Incorrect suggestions | No suggestion | Trays identified out of 25 | Bottles identified out of 43 |
|---|---:|---:|---:|---:|---:|
| Apple Vision | 87 | 2 | 61 | 21 | 35 |
| [Android MobileNet](../../mobile/android/model/README.md) | 94 | 8 | 48 | 19 | 38 |

This test expands the early beta dataset with new tray annotations. The overlap prevents an independent comparison with earlier releases. These figures do not measure text recognition on packaging labels.
