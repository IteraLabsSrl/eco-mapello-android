# MobileNet V1 and the local sorting guide’s object classifier

[Google’s MobileNet V1](https://www.kaggle.com/models/google/mobilenet-v1) uses 160 × 160 RGB images and a depth multiplier of 0.5. The [bundled weights](../app/src/main/assets/mobilenet.weights) are licensed under [Apache 2.0](../app/src/main/assets/MOBILENET_LICENSE.txt). Java code runs the model’s convolutions on the CPU. Inference requires no remote service, native inference library or first-run download. The app includes the model license in its open source notices.

## How a frame becomes a suggestion

1. The app analyzes the square crop shown on screen. It skips uniform frames and those with too little detail.
2. An ImageNet match can suggest a search term only if the class is on the approved list and its score reaches 0.80. An animal match with a score of at least 0.55 stops the search.
3. Otherwise, a specialized classifier uses 512 MobileNet features to distinguish bottles, jars, cans, cardboard, paper, trays and unknown objects. For unknown items or scores below the calibrated threshold, the app prompts the user to reframe the object or search manually.

A score measures the model’s match to an object class. It cannot tell you whether a disposal method is correct. The user must confirm the item and check its material, cleanliness and condition. The app neither saves the frames nor sends them anywhere.

## Reproduce the MobileNet weights

This step is optional because the build uses the bundled weights. Run these commands from the directory containing this README. The script uses Python 3 and its standard library.

```sh
curl -fLSs https://storage.googleapis.com/download.tensorflow.org/models/mobilenet_v1_2018_02_22/mobilenet_v1_0.5_160.tgz -o /tmp/mobilenet_v1_0.5_160.tgz
python3 prepare.py /tmp/mobilenet_v1_0.5_160.tgz
```

The script checks SHA-256 digests for the archive and TensorFlow FlatBuffer. It extracts weight and bias tensors in the order of the 28 convolutional layers. The output contains 5,306,532 bytes of little-endian float32 data and no executable code. Its expected SHA-256 digest is `747398037cd4478398b52d88201a3120f5467d8d1a7f3466406797fb6edea9b3`. Class 0 in [ImageNetLabels.txt](https://storage.googleapis.com/download.tensorflow.org/data/ImageNetLabels.txt) represents the background.

## Train the specialized classifier

The classifier uses [object annotations](../../../docs/vision/objects.csv) for a subset of [TrashNet](https://github.com/garythung/trashnet) by Gary Thung and Mindy Yang, distributed under the [MIT License](../../../docs/vision/TrashNet-LICENSE.txt). Training images are excluded from the app and repository.

To reproduce the classifier weights, install JDK 17 and Python 3. Download [dataset-resized.zip](https://raw.githubusercontent.com/garythung/trashnet/master/data/dataset-resized.zip) to `output/waste-qa/trashnet.zip`. Run the following commands from the root of a clean checkout.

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

`Embed` takes a center square crop, resizes it with bilinear interpolation and computes 512 features on the CPU. `Train` subtracts the mean calculated from the 587 training images alone, normalizes the vectors and fits a regularized multinomial logistic regression model. Training runs for 90 epochs with random seed 2008.

On 149 validation images, the code selects the threshold that maximizes correct suggestions while meeting two constraints. At least 85% of suggestions must be correct, and the classifier must reject at least 90% of unknown objects. The selected threshold was 0.55.

The [bundled classifier weights](../app/src/main/assets/waste-head.weights) occupy 16,471 bytes. Corretto 17 on macOS ARM produced SHA-256 digest `76fe80f0a55b82182df71d7a1730adfe6f09e653dd7214b72bf1f5d16397b704`. Differences in JPEG decoding and interpolation across platforms may produce small variations.

## Test results

On the [150 held-out images](../../../docs/vision/README.md), the classifier suggested an object in 102 cases and got 94 right. It rejected 28 of 31 unknown objects. The plain backgrounds and possible overlap between views of the same object limit how well this test predicts performance in a home. Users must always confirm the result.
